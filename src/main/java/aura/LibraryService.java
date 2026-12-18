package aura;

import aura.model.Song;
import aura.model.Song.CacheStatus;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Member 3: Favourites service (stable Song ID, no duplicates) with local JSON persistence.
 */
public final class LibraryService {

    private final LocalLibraryStore store;
    private final List<Song> favourites = new ArrayList<>();
    private final Set<String> favouriteIds = new LinkedHashSet<>();

    public LibraryService() { this(new LocalLibraryStore()); }

    public LibraryService(LocalLibraryStore store) {
        this.store = Objects.requireNonNull(store, "store");
        reload();
    }

    public synchronized void reload() {
        favourites.clear();
        favouriteIds.clear();
        List<Song> loaded = store.loadFavourites();
        for (Song s : loaded) {
            if (s == null || s.getId() == null || s.getId().isBlank()) continue;
            if (favouriteIds.add(s.getId())) favourites.add(s);
        }
    }

    public synchronized List<Song> getFavourites() { return Collections.unmodifiableList(new ArrayList<>(favourites)); }
    public synchronized boolean isFavourite(String songId) { return songId != null && favouriteIds.contains(songId); }
    public synchronized boolean isFavourite(Song song) { return song != null && isFavourite(song.getId()); }

    public synchronized boolean addFavourite(Song song) {
        if (song == null || song.getId() == null || song.getId().isBlank()) return false;
        if (favouriteIds.contains(song.getId())) return true;
        favourites.add(song);
        favouriteIds.add(song.getId());
        boolean saved = store.saveFavourites(favourites);
        if (!saved) { favourites.remove(favourites.size() - 1); favouriteIds.remove(song.getId()); return false; }
        return true;
    }

    public synchronized boolean removeFavourite(String songId) {
        if (songId == null || songId.isBlank()) return true;
        int index = indexOf(songId);
        if (index < 0) return true;
        Song removed = favourites.remove(index);
        favouriteIds.remove(songId);
        boolean saved = store.saveFavourites(favourites);
        if (!saved) { favourites.add(index, removed); favouriteIds.add(songId); return false; }
        return true;
    }

    public synchronized String getStorageWarning() { return store.getFavouritesWarning(); }
    public LocalLibraryStore getStore() { return store; }

    private int indexOf(String songId) {
        for (int i = 0; i < favourites.size(); i++) {
            Song s = favourites.get(i);
            if (s != null && songId.equals(s.getId())) return i;
        }
        return -1;
    }
}
