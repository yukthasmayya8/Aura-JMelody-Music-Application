package aura;

import aura.model.Song;
import aura.model.Song.CacheStatus;

import aura.service.PlaybackService.HistoryService;
import javafx.util.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Member 3: Recently Played service.
 * Records are written only when PlaybackService confirms actual playback start.
 */
public final class RecentlyPlayedService implements HistoryService {

    public static final int DEFAULT_LIMIT = 20;

    public static final class Entry {
        private final Song song;
        private final long playedAtEpochMillis;
        public Entry(Song song, long playedAtEpochMillis) { this.song = song; this.playedAtEpochMillis = playedAtEpochMillis; }
        public Song getSong() { return song; }
        public long getPlayedAtEpochMillis() { return playedAtEpochMillis; }
    }

    private final LocalLibraryStore store;
    private final int limit;
    private final List<Entry> entries = new ArrayList<>();

    public RecentlyPlayedService() { this(new LocalLibraryStore(), DEFAULT_LIMIT); }
    public RecentlyPlayedService(LocalLibraryStore store) { this(store, DEFAULT_LIMIT); }
    public RecentlyPlayedService(LocalLibraryStore store, int limit) {
        this.store = Objects.requireNonNull(store, "store");
        this.limit = Math.max(1, limit);
        reload();
    }

    public synchronized void reload() {
        entries.clear();
        List<LocalLibraryStore.HistoryRecord> loaded = store.loadHistory();
        for (LocalLibraryStore.HistoryRecord r : loaded) {
            if (r == null || r.getSong() == null || r.getSong().getId() == null || r.getSong().getId().isBlank()) continue;
            entries.add(new Entry(r.getSong(), r.getPlayedAtEpochMillis()));
        }
        sortNewestFirstAndTrim();
    }

    @Override
    public synchronized void recordStartedPlayback(Song song, Duration position) {
        if (song == null || song.getId() == null || song.getId().isBlank()) return;
        long now = System.currentTimeMillis();
        if (!entries.isEmpty()) {
            Entry last = entries.get(0);
            if (last.getSong() != null && song.getId().equals(last.getSong().getId()) && Math.abs(now - last.getPlayedAtEpochMillis()) < 1500) {
                return;
            }
        }
        entries.add(0, new Entry(song, now));
        sortNewestFirstAndTrim();
        List<LocalLibraryStore.HistoryRecord> toSave = new ArrayList<>();
        for (Entry e : entries) toSave.add(new LocalLibraryStore.HistoryRecord(e.getSong(), e.getPlayedAtEpochMillis()));
        boolean saved = store.saveHistory(toSave);
        if (!saved) {
            if (!entries.isEmpty() && entries.get(0).getSong() != null && song.getId().equals(entries.get(0).getSong().getId())) {
                entries.remove(0);
            }
        }
    }

    public synchronized List<Entry> getEntries() { return Collections.unmodifiableList(new ArrayList<>(entries)); }
    public synchronized String getStorageWarning() { return store.getHistoryWarning(); }
    public LocalLibraryStore getStore() { return store; }

    private void sortNewestFirstAndTrim() {
        entries.sort((a, b) -> Long.compare(b.getPlayedAtEpochMillis(), a.getPlayedAtEpochMillis()));
        while (entries.size() > limit) entries.remove(entries.size() - 1);
    }
}
