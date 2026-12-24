package aura.service;

import aura.LocalLibraryStore;
import aura.model.Song;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Item 6 — one startup pass that lets pre-Item-6 data files benefit from the
 * catalogue's own browsing metadata (language/occasion) without anyone
 * hand-editing JSON.
 *
 * <p>Old favourites/history entries were written before {@code Song} had
 * these fields, so they load as null and language/occasion chips would see
 * nothing. For every stored song whose id matches a catalogue song, the
 * missing values are copied <em>from that catalogue record</em> — AURA's own
 * verified metadata for the identical track, never invented here. Values
 * already present are never overwritten (a future user edit always wins), the
 * pass is idempotent (a second run changes nothing), and a corrupt data file
 * is left byte-for-byte alone because the store refuses to save over it.
 */
public final class LibraryMigration {

    private LibraryMigration() {}

    /**
     * Fill missing language/occasion on favourites and history entries by
     * joining {@code catalogue} on song id. Rewrites a data file only when
     * something actually changed.
     *
     * @return how many song entries gained new metadata (0 = nothing to do)
     */
    public static int fillMissingMetadata(LocalLibraryStore store, List<Song> catalogue) {
        if (store == null || catalogue == null || catalogue.isEmpty()) return 0;
        Map<String, Song> byId = new HashMap<>();
        for (Song c : catalogue) {
            if (c != null && c.getId() != null) byId.put(c.getId(), c);
        }
        if (byId.isEmpty()) return 0;
        int changed = 0;

        List<Song> favourites = store.loadFavourites();
        boolean favTouched = false;
        List<Song> filledFavs = new ArrayList<>(favourites.size());
        for (Song s : favourites) {
            Song filled = fill(s, byId);
            if (filled != s) { favTouched = true; changed++; }
            filledFavs.add(filled);
        }
        if (favTouched) store.saveFavourites(filledFavs);

        List<LocalLibraryStore.HistoryRecord> history = store.loadHistory();
        boolean histTouched = false;
        List<LocalLibraryStore.HistoryRecord> filledHist = new ArrayList<>(history.size());
        for (LocalLibraryStore.HistoryRecord r : history) {
            Song filled = fill(r.getSong(), byId);
            if (filled != r.getSong()) {
                histTouched = true; changed++;
                filledHist.add(new LocalLibraryStore.HistoryRecord(filled, r.getPlayedAtEpochMillis()));
            } else {
                filledHist.add(r);
            }
        }
        if (histTouched) store.saveHistory(filledHist);

        return changed;
    }

    private static Song fill(Song s, Map<String, Song> byId) {
        if (s == null || s.getId() == null) return s;
        Song catalogueSong = byId.get(s.getId());
        if (catalogueSong == null) return s;
        // Only fill what is missing; never overwrite a value already stored.
        String language = s.getLanguage() != null ? s.getLanguage() : catalogueSong.getLanguage();
        String occasion = s.getOccasion() != null ? s.getOccasion() : catalogueSong.getOccasion();
        if (language == null && occasion == null) return s;
        return s.withMetadata(language, occasion);
    }
}
