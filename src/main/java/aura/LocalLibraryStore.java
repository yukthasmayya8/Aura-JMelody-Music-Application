package aura;

import aura.model.Song;
import aura.model.Song.CacheStatus;
import aura.store.JsonMini;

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
 * Local JSON persistence for My Library (favourites + recently played).
 * File I/O and JSON parsing live here (not in JavaFX controllers).
 */
public final class LocalLibraryStore {

    public static final class HistoryRecord {
        private final Song song;
        private final long playedAtEpochMillis;

        public HistoryRecord(Song song, long playedAtEpochMillis) {
            this.song = song;
            this.playedAtEpochMillis = playedAtEpochMillis;
        }

        public Song getSong() { return song; }
        public long getPlayedAtEpochMillis() { return playedAtEpochMillis; }
    }

    private final Path dataDir;
    private final Path favouritesFile;
    private final Path historyFile;
    private final Path importsFile;

    private String favouritesWarning;
    private String historyWarning;
    private String importsWarning;
    private boolean favouritesCorrupt;
    private boolean historyCorrupt;
    private boolean importsCorrupt;

    public LocalLibraryStore() { this(Path.of("data")); }

    public LocalLibraryStore(Path dataDir) {
        this.dataDir = dataDir;
        this.favouritesFile = dataDir.resolve("favourites.json");
        this.historyFile = dataDir.resolve("history.json");
        this.importsFile = dataDir.resolve("mymusic.json");
    }

    public synchronized String getStorageWarning() {
        String a = favouritesWarning, b = historyWarning, c = importsWarning;
        String out = null;
        if (a != null) out = a;
        if (b != null) out = out == null ? b : out + " " + b;
        if (c != null) out = out == null ? c : out + " " + c;
        return out;
    }
    public synchronized String getFavouritesWarning() { return favouritesWarning; }
    public synchronized String getHistoryWarning() { return historyWarning; }
    public synchronized String getImportsWarning() { return importsWarning; }

    public synchronized List<Song> loadFavourites() {
        favouritesWarning = null; favouritesCorrupt = false;
        List<Object> arr = readArrayFile(favouritesFile);
        if (arr == null) return new ArrayList<>();
        if (arr == CORRUPT) {
            favouritesCorrupt = true;
            favouritesWarning = "Favourites data could not be read (" + favouritesFile.getFileName() + "). The original file was kept for recovery.";
            return new ArrayList<>();
        }
        List<Song> out = new ArrayList<>();
        for (Object o : arr) {
            Song s = songFromJson(o);
            if (s != null && s.getId() != null && !s.getId().isBlank()) out.add(s);
        }
        return out;
    }

    public synchronized boolean saveFavourites(List<Song> favourites) {
        if (favouritesCorrupt) {
            favouritesWarning = "Favourites were not saved because the existing data file is unreadable. The original file was preserved for recovery: " + favouritesFile.getFileName();
            return false;
        }
        try {
            ensureDataDir();
            List<Object> arr = new ArrayList<>();
            for (Song s : favourites) arr.add(songToJson(s));
            writeJsonAtomically(favouritesFile, arr);
            favouritesWarning = null;
            return true;
        } catch (Exception e) {
            favouritesWarning = "Could not save favourites: " + safeMessage(e);
            return false;
        }
    }

    public synchronized List<HistoryRecord> loadHistory() {
        historyWarning = null; historyCorrupt = false;
        List<Object> arr = readArrayFile(historyFile);
        if (arr == null) return new ArrayList<>();
        if (arr == CORRUPT) {
            historyCorrupt = true;
            historyWarning = "Recently played data could not be read (" + historyFile.getFileName() + "). The original file was kept for recovery.";
            return new ArrayList<>();
        }
        List<HistoryRecord> out = new ArrayList<>();
        for (Object o : arr) {
            HistoryRecord r = historyFromJson(o);
            if (r != null && r.getSong() != null && r.getSong().getId() != null && !r.getSong().getId().isBlank()) out.add(r);
        }
        return out;
    }

    public synchronized boolean saveHistory(List<HistoryRecord> history) {
        if (historyCorrupt) {
            historyWarning = "Recently played history was not saved because the existing data file is unreadable. The original file was preserved for recovery: " + historyFile.getFileName();
            return false;
        }
        try {
            ensureDataDir();
            List<Object> arr = new ArrayList<>();
            for (HistoryRecord r : history) arr.add(historyToJson(r));
            writeJsonAtomically(historyFile, arr);
            historyWarning = null;
            return true;
        } catch (Exception e) {
            historyWarning = "Could not save recently played history: " + safeMessage(e);
            return false;
        }
    }

    private static final List<Object> CORRUPT = new ArrayList<>(0);

    // ------------------------------------------------------------------
    // Item 6 — My Music (the user's own imported files). Same contract as
    // favourites: plain array of song objects, atomic write, a corrupt file
    // is never overwritten (save refuses while the corrupt flag is set).
    // ------------------------------------------------------------------

    public synchronized List<Song> loadImports() {
        importsWarning = null; importsCorrupt = false;
        List<Object> arr = readArrayFile(importsFile);
        if (arr == null) return new ArrayList<>();
        if (arr == CORRUPT) {
            importsCorrupt = true;
            importsWarning = "My Music data could not be read (" + importsFile.getFileName() + "). The original file was kept for recovery.";
            return new ArrayList<>();
        }
        List<Song> out = new ArrayList<>();
        for (Object o : arr) {
            Song s = songFromJson(o);
            if (s != null && s.getId() != null && !s.getId().isBlank()) out.add(s);
        }
        return out;
    }

    public synchronized boolean saveImports(List<Song> imports) {
        if (importsCorrupt) {
            importsWarning = "My Music was not saved because the existing data file is unreadable. The original file was preserved for recovery: " + importsFile.getFileName();
            return false;
        }
        try {
            ensureDataDir();
            List<Object> arr = new ArrayList<>();
            for (Song s : imports) arr.add(songToJson(s));
            writeJsonAtomically(importsFile, arr);
            importsWarning = null;
            return true;
        } catch (Exception e) {
            importsWarning = "Could not save My Music: " + safeMessage(e);
            return false;
        }
    }

    private List<Object> readArrayFile(Path file) {
        try {
            ensureDataDir();
            if (!Files.exists(file)) { writeJsonAtomically(file, new ArrayList<>()); return null; }
            String text = Files.readString(file, StandardCharsets.UTF_8);
            if (text.isBlank()) { writeJsonAtomically(file, new ArrayList<>()); return new ArrayList<>(); }
            Object parsed = JsonMini.parse(text);
            if (!(parsed instanceof List<?> list)) return CORRUPT;
            return new ArrayList<>(list);
        } catch (Exception e) { return CORRUPT; }
    }

    private void ensureDataDir() throws IOException { if (!Files.exists(dataDir)) Files.createDirectories(dataDir); }

    private static void writeJsonAtomically(Path file, Object value) throws IOException {
        Path parent = file.getParent();
        if (parent != null && !Files.exists(parent)) Files.createDirectories(parent);
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(tmp, JsonMini.stringify(value), StandardCharsets.UTF_8);
        try { Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
        catch (IOException e) { Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING); }
    }

    private static String safeMessage(Exception e) { String m = e.getMessage(); return (m == null || m.isBlank()) ? e.getClass().getSimpleName() : m; }

    private static Map<String, Object> songToJson(Song s) {
        return aura.store.SongJson.toJson(s);
    }

    private static Song songFromJson(Object o) {
        return aura.store.SongJson.fromJson(o);
    }

    private static Map<String, Object> historyToJson(HistoryRecord r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("songId", r.getSong().getId()); m.put("playedAtEpochMillis", r.getPlayedAtEpochMillis()); m.put("song", songToJson(r.getSong()));
        return m;
    }
    @SuppressWarnings("unchecked")
    private static HistoryRecord historyFromJson(Object o) {
        if (!(o instanceof Map<?, ?> raw)) return null;
        Map<String, Object> m = (Map<String, Object>) raw;
        Song song = songFromJson(m.get("song"));
        if (song == null) {
            String songId = str(m.get("songId"));
            if (songId == null || songId.isBlank()) return null;
            song = Song.builder(songId, "(unknown track)").build();
        }
        return new HistoryRecord(song, num(m.get("playedAtEpochMillis")));
    }

    private static String str(Object o) { return o == null ? null : String.valueOf(o); }
    private static boolean bool(Object o) { if (o instanceof Boolean b) return b; if (o instanceof String s) return Boolean.parseBoolean(s); return false; }
    private static long num(Object o) { if (o instanceof Number n) return n.longValue(); if (o instanceof String s) { try { return Long.parseLong(s.trim()); } catch (NumberFormatException ignored) { return 0L; } } return 0L; }
    private static Song.CacheStatus cacheStatus(String s) { if (s == null || s.isBlank()) return Song.CacheStatus.UNKNOWN; try { return Song.CacheStatus.valueOf(s); } catch (IllegalArgumentException e) { return Song.CacheStatus.UNKNOWN; } }

}
