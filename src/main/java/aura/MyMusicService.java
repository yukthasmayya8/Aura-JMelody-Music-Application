package aura;

import aura.model.Song;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Item 6 — My Music service: the user's own imported audio files, held by
 * stable id (no duplicates) and persisted to {@code data/mymusic.json} through
 * the shared {@link LocalLibraryStore}.
 *
 * <p>Removing a song from My Music removes only the entry — the file on disk
 * is never touched (the import path never writes into the user's folders
 * either). A save failure rolls the in-memory list back exactly like
 * {@link LibraryService} does for favourites, so the UI can never show a song
 * that is not actually stored.
 */
public final class MyMusicService {

    private final LocalLibraryStore store;
    private final List<Song> songs = new ArrayList<>();
    private final Set<String> ids = new LinkedHashSet<>();

    public MyMusicService(LocalLibraryStore store) {
        this.store = Objects.requireNonNull(store, "store");
        reload();
    }

    public synchronized void reload() {
        songs.clear();
        ids.clear();
        for (Song s : store.loadImports()) {
            if (s == null || s.getId() == null || s.getId().isBlank()) continue;
            if (ids.add(s.getId())) songs.add(s);
        }
    }

    public synchronized List<Song> getSongs() { return Collections.unmodifiableList(new ArrayList<>(songs)); }
    public synchronized Set<String> getIds() { return Collections.unmodifiableSet(new LinkedHashSet<>(ids)); }
    public synchronized boolean contains(String songId) { return songId != null && ids.contains(songId); }

    /**
     * Add imported songs (already probed and built by the caller); duplicates
     * by id are ignored. Returns how many were actually new; on a save failure
     * everything added here is rolled back and false is returned.
     */
    public synchronized boolean add(List<Song> toAdd) {
        if (toAdd == null || toAdd.isEmpty()) return true;
        List<Song> added = new ArrayList<>();
        for (Song s : toAdd) {
            if (s == null || s.getId() == null || s.getId().isBlank()) continue;
            if (ids.add(s.getId())) { songs.add(s); added.add(s); }
        }
        if (added.isEmpty()) return true;
        boolean saved = store.saveImports(songs);
        if (!saved) {
            for (Song s : added) { songs.remove(s); ids.remove(s.getId()); }
            return false;
        }
        return true;
    }

    /** Remove the entry only — the audio file itself stays on the device. */
    public synchronized boolean remove(String songId) {
        if (songId == null || songId.isBlank()) return true;
        int index = -1;
        for (int i = 0; i < songs.size(); i++) {
            if (songId.equals(songs.get(i).getId())) { index = i; break; }
        }
        if (index < 0) return true;
        Song removed = songs.remove(index);
        ids.remove(songId);
        boolean saved = store.saveImports(songs);
        if (!saved) { songs.add(index, removed); ids.add(songId); return false; }
        return true;
    }

    public synchronized String getStorageWarning() { return store.getImportsWarning(); }
}
