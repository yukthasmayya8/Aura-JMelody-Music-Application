package aura.store;

import aura.model.Song;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * User playlists persisted to {@code data/playlists.json} (Phase 1).
 * Pure file I/O + JSON: no JavaFX. Every mutation is written through
 * immediately so a crash never loses a playlist, and a corrupt file is kept
 * on disk for recovery while exposing a user-readable warning.
 *
 * <p>JSON shape: {@code [ { "name": "...", "songs": [ song, ... ] }, ... ]}.
 */
public final class PlaylistStore {

    private final Path dataDir;
    private final Path file;
    private String warning;

    public PlaylistStore(Path dataDir) {
        this.dataDir = dataDir;
        this.file = dataDir.resolve("playlists.json");
    }

    public PlaylistStore() { this(Path.of("data")); }

    public Path getFile() { return file; }

    public synchronized String getWarning() { return warning; }

    // ------------------------------------------------------------- queries

    /** Playlist names in file order. */
    public synchronized List<String> names() {
        List<String> out = new ArrayList<>();
        for (Map<String, Object> p : loadRaw()) out.add(String.valueOf(p.get("name")));
        return out;
    }

    /** True when a playlist with this (case-sensitive) name exists. */
    public synchronized boolean exists(String name) {
        return names().contains(name);
    }

    /** Songs of a playlist (empty list when it does not exist). */
    public synchronized List<Song> songs(String name) {
        for (Map<String, Object> p : loadRaw()) {
            if (name != null && name.equals(p.get("name"))) {
                List<Song> out = new ArrayList<>();
                if (p.get("songs") instanceof List<?> list) {
                    for (Object o : list) {
                        Song s = SongJson.fromJson(o);
                        if (s != null) out.add(s);
                    }
                }
                return out;
            }
        }
        return new ArrayList<>();
    }

    // ------------------------------------------------------------- changes

    /** Create an empty playlist. Fails on blank/duplicate names. */
    public synchronized boolean create(String name) {
        String n = name == null ? "" : name.strip();
        if (n.isEmpty()) { warning = "Playlist name cannot be empty."; return false; }
        List<Map<String, Object>> raw = loadRaw();
        for (Map<String, Object> p : raw) {
            if (n.equals(p.get("name"))) { warning = "A playlist named “" + n + "” already exists."; return false; }
        }
        Map<String, Object> pl = new LinkedHashMap<>();
        pl.put("name", n);
        pl.put("songs", new ArrayList<>());
        raw.add(pl);
        return saveRaw(raw);
    }

    public synchronized boolean rename(String oldName, String newName) {
        String n = newName == null ? "" : newName.strip();
        if (n.isEmpty()) { warning = "Playlist name cannot be empty."; return false; }
        List<Map<String, Object>> raw = loadRaw();
        boolean found = false;
        for (Map<String, Object> p : raw) {
            if (oldName != null && oldName.equals(p.get("name"))) {
                if (!n.equals(oldName)) {
                    for (Map<String, Object> q : raw) {
                        if (n.equals(q.get("name"))) { warning = "A playlist named “" + n + "” already exists."; return false; }
                    }
                }
                p.put("name", n);
                found = true;
                break;
            }
        }
        if (!found) { warning = "Playlist “" + oldName + "” was not found."; return false; }
        return saveRaw(raw);
    }

    public synchronized boolean delete(String name) {
        List<Map<String, Object>> raw = loadRaw();
        boolean removed = raw.removeIf(p -> name != null && name.equals(p.get("name")));
        if (!removed) { warning = "Playlist “" + name + "” was not found."; return false; }
        return saveRaw(raw);
    }

    /** Append a song (no duplicate ids). Fails when the playlist is missing. */
    public synchronized boolean addSong(String playlistName, Song song) {
        if (song == null || song.getId() == null || song.getId().isBlank()) {
            warning = "Cannot add a track without an id.";
            return false;
        }
        List<Map<String, Object>> raw = loadRaw();
        Map<String, Object> pl = find(raw, playlistName);
        if (pl == null) { warning = "Playlist “" + playlistName + "” was not found."; return false; }
        List<Object> songs = pl.get("songs") instanceof List<?> l ? new ArrayList<>(l) : new ArrayList<>();
        for (Object o : songs) {
            Song existing = SongJson.fromJson(o);
            if (existing != null && existing.getId().equals(song.getId())) {
                warning = "“" + song.getTitle() + "” is already in this playlist.";
                return false;
            }
        }
        songs.add(SongJson.toJson(song));
        pl.put("songs", songs);
        return saveRaw(raw);
    }

    /** Remove a song by id from a playlist. */
    public synchronized boolean removeSong(String playlistName, String songId) {
        List<Map<String, Object>> raw = loadRaw();
        Map<String, Object> pl = find(raw, playlistName);
        if (pl == null) { warning = "Playlist “" + playlistName + "” was not found."; return false; }
        List<Object> songs = pl.get("songs") instanceof List<?> l ? new ArrayList<>(l) : new ArrayList<>();
        boolean removed = songs.removeIf(o -> {
            Song s = SongJson.fromJson(o);
            return s != null && s.getId() != null && s.getId().equals(songId);
        });
        if (!removed) { warning = "That track is not in the playlist."; return false; }
        pl.put("songs", songs);
        return saveRaw(raw);
    }

    // ------------------------------------------------------------- storage

    private static Map<String, Object> find(List<Map<String, Object>> raw, String name) {
        for (Map<String, Object> p : raw) if (name != null && name.equals(p.get("name"))) return p;
        return null;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> loadRaw() {
        warning = null;
        try {
            if (!Files.exists(file)) return new ArrayList<>();
            String text = Files.readString(file, StandardCharsets.UTF_8);
            if (text.isBlank()) return new ArrayList<>();
            Object parsed = JsonMini.parse(text);
            if (!(parsed instanceof List<?> list)) throw new IllegalArgumentException("not an array");
            List<Map<String, Object>> out = new ArrayList<>();
            for (Object o : list) {
                if (o instanceof Map<?, ?> m) out.add((Map<String, Object>) m);
            }
            return out;
        } catch (Exception e) {
            warning = "Playlists could not be read (" + file.getFileName() + "). The original file was kept for recovery.";
            return new ArrayList<>();
        }
    }

    private boolean saveRaw(List<Map<String, Object>> raw) {
        try {
            if (dataDir != null) Files.createDirectories(dataDir);
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, JsonMini.stringify(raw), StandardCharsets.UTF_8);
            try { Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
            catch (IOException e) { Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING); }
            warning = null;
            return true;
        } catch (Exception e) {
            warning = "Could not save playlists: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            return false;
        }
    }
}
