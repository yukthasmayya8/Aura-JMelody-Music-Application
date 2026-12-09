package aura.library;

import aura.shared.CacheStatus;
import aura.shared.Song;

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
 *
 * <p>Safety rules (per spec):
 * - Missing file: create an initial empty data file and return an empty list.
 * - Malformed/unreadable file: set a storage warning and PRESERVE the original
 *   file for recovery; never silently overwrite it with an empty list.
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

    private String favouritesWarning;
    private String historyWarning;
    private boolean favouritesCorrupt;
    private boolean historyCorrupt;

    public LocalLibraryStore() {
        this(Path.of("data"));
    }

    public LocalLibraryStore(Path dataDir) {
        this.dataDir = dataDir;
        this.favouritesFile = dataDir.resolve("favourites.json");
        this.historyFile = dataDir.resolve("history.json");
    }

    public synchronized String getStorageWarning() {
        if (favouritesWarning != null && historyWarning != null) {
            return favouritesWarning + " " + historyWarning;
        }
        return favouritesWarning != null ? favouritesWarning : historyWarning;
    }

    public synchronized String getFavouritesWarning() { return favouritesWarning; }
    public synchronized String getHistoryWarning() { return historyWarning; }

    public synchronized List<Song> loadFavourites() {
        favouritesWarning = null;
        favouritesCorrupt = false;
        List<Object> arr = readArrayFile(favouritesFile, "favourites");
        if (arr == null) { // missing => created empty
            return new ArrayList<>();
        }
        if (arr == CORRUPT) {
            favouritesCorrupt = true;
            favouritesWarning = "Favourites data could not be read (" + favouritesFile.getFileName()
                    + "). The original file was kept for recovery.";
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
            favouritesWarning = "Favourites were not saved because the existing data file is unreadable. "
                    + "The original file was preserved for recovery: " + favouritesFile.getFileName();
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
        historyWarning = null;
        historyCorrupt = false;
        List<Object> arr = readArrayFile(historyFile, "history");
        if (arr == null) {
            return new ArrayList<>();
        }
        if (arr == CORRUPT) {
            historyCorrupt = true;
            historyWarning = "Recently played data could not be read (" + historyFile.getFileName()
                    + "). The original file was kept for recovery.";
            return new ArrayList<>();
        }
        List<HistoryRecord> out = new ArrayList<>();
        for (Object o : arr) {
            HistoryRecord r = historyFromJson(o);
            if (r != null && r.getSong() != null && r.getSong().getId() != null
                    && !r.getSong().getId().isBlank()) {
                out.add(r);
            }
        }
        return out;
    }

    public synchronized boolean saveHistory(List<HistoryRecord> history) {
        if (historyCorrupt) {
            historyWarning = "Recently played history was not saved because the existing data file is unreadable. "
                    + "The original file was preserved for recovery: " + historyFile.getFileName();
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

    // ------------------------------------------------------------------ I/O

    private static final List<Object> CORRUPT = new ArrayList<>(0);

    /**
     * @return parsed array, {@code null} if file was missing (an empty file was created),
     *         or {@code CORRUPT} sentinel if the file exists but is malformed/unreadable.
     */
    private List<Object> readArrayFile(Path file, String label) {
        try {
            ensureDataDir();
            if (!Files.exists(file)) {
                writeJsonAtomically(file, new ArrayList<>());
                return null;
            }
            String text = Files.readString(file, StandardCharsets.UTF_8);
            if (text.isBlank()) {
                // Treat a truly empty file as an empty list and normalize it.
                writeJsonAtomically(file, new ArrayList<>());
                return new ArrayList<>();
            }
            Object parsed = JsonMini.parse(text);
            if (!(parsed instanceof List<?> list)) return CORRUPT;
            return new ArrayList<>(list);
        } catch (Exception e) {
            // Malformed or unreadable: preserve original file.
            return CORRUPT;
        }
    }

    private void ensureDataDir() throws IOException {
        if (!Files.exists(dataDir)) Files.createDirectories(dataDir);
    }

    private static void writeJsonAtomically(Path file, Object value) throws IOException {
        Path parent = file.getParent();
        if (parent != null && !Files.exists(parent)) Files.createDirectories(parent);
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(tmp, JsonMini.stringify(value), StandardCharsets.UTF_8);
        try {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static String safeMessage(Exception e) {
        String m = e.getMessage();
        return (m == null || m.isBlank()) ? e.getClass().getSimpleName() : m;
    }

    // --------------------------------------------------------- JSON mapping

    private static Map<String, Object> songToJson(Song s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", s.getId());
        m.put("title", s.getTitle());
        m.put("artist", s.getArtist());
        m.put("albumOrCollection", s.getAlbumOrCollection());
        m.put("genre", s.getGenre());
        m.put("moods", new ArrayList<>(s.getMoods() == null ? List.of() : s.getMoods()));
        m.put("sourceItemId", s.getSourceItemId());
        m.put("sourceFileName", s.getSourceFileName());
        m.put("sourceUrl", s.getSourceUrl());
        m.put("localCachePath", s.getLocalCachePath());
        m.put("licenseAttribution", s.getLicenseAttribution());
        m.put("themeKey", s.getThemeKey());
        m.put("artworkPath", s.getArtworkPath());
        m.put("downloadPermitted", s.isDownloadPermitted());
        m.put("cacheStatus", s.getCacheStatus() == null ? CacheStatus.UNKNOWN.name() : s.getCacheStatus().name());
        return m;
    }

    @SuppressWarnings("unchecked")
    private static Song songFromJson(Object o) {
        if (!(o instanceof Map<?, ?> raw)) return null;
        Map<String, Object> m = (Map<String, Object>) raw;
        String id = str(m.get("id"));
        String title = str(m.get("title"));
        if (id == null || id.isBlank()) return null;
        Song.Builder b = Song.builder(id, title == null ? "(untitled)" : title)
                .artist(str(m.get("artist")))
                .albumOrCollection(str(m.get("albumOrCollection")))
                .genre(str(m.get("genre")))
                .sourceItemId(str(m.get("sourceItemId")))
                .sourceFileName(str(m.get("sourceFileName")))
                .sourceUrl(str(m.get("sourceUrl")))
                .localCachePath(str(m.get("localCachePath")))
                .licenseAttribution(str(m.get("licenseAttribution")))
                .themeKey(str(m.get("themeKey")))
                .artworkPath(str(m.get("artworkPath")))
                .downloadPermitted(bool(m.get("downloadPermitted")))
                .cacheStatus(cacheStatus(str(m.get("cacheStatus"))));
        Object moods = m.get("moods");
        if (moods instanceof List<?> list) {
            for (Object mv : list) {
                String ms = str(mv);
                if (ms != null && !ms.isBlank()) b.mood(ms);
            }
        }
        return b.build();
    }

    private static Map<String, Object> historyToJson(HistoryRecord r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("songId", r.getSong().getId());
        m.put("playedAtEpochMillis", r.getPlayedAtEpochMillis());
        m.put("song", songToJson(r.getSong()));
        return m;
    }

    @SuppressWarnings("unchecked")
    private static HistoryRecord historyFromJson(Object o) {
        if (!(o instanceof Map<?, ?> raw)) return null;
        Map<String, Object> m = (Map<String, Object>) raw;
        Song song = songFromJson(m.get("song"));
        if (song == null) {
            // Backward/partial record: keep it only if we can at least identify it.
            String songId = str(m.get("songId"));
            if (songId == null || songId.isBlank()) return null;
            song = Song.builder(songId, "(unknown track)").build();
        }
        long ts = num(m.get("playedAtEpochMillis"));
        return new HistoryRecord(song, ts);
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private static boolean bool(Object o) {
        if (o instanceof Boolean b) return b;
        if (o instanceof String s) return Boolean.parseBoolean(s);
        return false;
    }

    private static long num(Object o) {
        if (o instanceof Number n) return n.longValue();
        if (o instanceof String s) {
            try { return Long.parseLong(s.trim()); } catch (NumberFormatException ignored) { return 0L; }
        }
        return 0L;
    }

    private static CacheStatus cacheStatus(String s) {
        if (s == null || s.isBlank()) return CacheStatus.UNKNOWN;
        try { return CacheStatus.valueOf(s); } catch (IllegalArgumentException e) { return CacheStatus.UNKNOWN; }
    }

    // --------------------------------------------------------- tiny JSON

    /**
     * Minimal JSON parser/stringifier (objects, arrays, strings, numbers,
     * booleans, null) so this module has no external dependency.
     */
    static final class JsonMini {
        private final String src;
        private int i;

        private JsonMini(String src) { this.src = src; }

        static Object parse(String json) {
            JsonMini p = new JsonMini(json);
            Object v = p.readValue();
            p.skipWs();
            if (!p.eof()) throw new IllegalArgumentException("Unexpected trailing content");
            return v;
        }

        static String stringify(Object value) {
            StringBuilder sb = new StringBuilder();
            write(value, sb, 0);
            sb.append('\n');
            return sb.toString();
        }

        private Object readValue() {
            skipWs();
            if (eof()) throw new IllegalArgumentException("Unexpected end of JSON");
            char c = src.charAt(i);
            if (c == '{') return readObject();
            if (c == '[') return readArray();
            if (c == '"') return readString();
            if (c == 't') return readLiteral("true", Boolean.TRUE);
            if (c == 'f') return readLiteral("false", Boolean.FALSE);
            if (c == 'n') return readLiteral("null", null);
            if (c == '-' || (c >= '0' && c <= '9')) return readNumber();
            throw new IllegalArgumentException("Unexpected character '" + c + "' at " + i);
        }

        private Map<String, Object> readObject() {
            Map<String, Object> map = new LinkedHashMap<>();
            expect('{');
            skipWs();
            if (peek('}')) { i++; return map; }
            while (true) {
                skipWs();
                String key = readString();
                skipWs();
                expect(':');
                Object val = readValue();
                map.put(key, val);
                skipWs();
                if (peek('}')) { i++; break; }
                expect(',');
            }
            return map;
        }

        private List<Object> readArray() {
            List<Object> list = new ArrayList<>();
            expect('[');
            skipWs();
            if (peek(']')) { i++; return list; }
            while (true) {
                Object v = readValue();
                list.add(v);
                skipWs();
                if (peek(']')) { i++; break; }
                expect(',');
            }
            return list;
        }

        private String readString() {
            expect('"');
            StringBuilder sb = new StringBuilder();
            while (!eof()) {
                char c = src.charAt(i++);
                if (c == '"') return sb.toString();
                if (c == '\\') {
                    if (eof()) throw new IllegalArgumentException("Unterminated escape");
                    char e = src.charAt(i++);
                    switch (e) {
                        case '"': sb.append('"'); break;
                        case '\\': sb.append('\\'); break;
                        case '/': sb.append('/'); break;
                        case 'b': sb.append('\b'); break;
                        case 'f': sb.append('\f'); break;
                        case 'n': sb.append('\n'); break;
                        case 'r': sb.append('\r'); break;
                        case 't': sb.append('\t'); break;
                        case 'u':
                            if (i + 4 > src.length()) throw new IllegalArgumentException("Bad unicode escape");
                            int cp = Integer.parseInt(src.substring(i, i + 4), 16);
                            sb.append((char) cp);
                            i += 4;
                            break;
                        default: throw new IllegalArgumentException("Bad escape: \\" + e);
                    }
                } else if (c < 0x20) {
                    throw new IllegalArgumentException("Control char in string");
                } else {
                    sb.append(c);
                }
            }
            throw new IllegalArgumentException("Unterminated string");
        }

        private Number readNumber() {
            int start = i;
            if (peek('-')) i++;
            if (peek('0')) { i++; }
            else { while (!eof() && Character.isDigit(src.charAt(i))) i++; }
            boolean isDouble = false;
            if (peek('.')) { isDouble = true; i++; while (!eof() && Character.isDigit(src.charAt(i))) i++; }
            if (!eof() && (src.charAt(i) == 'e' || src.charAt(i) == 'E')) {
                isDouble = true; i++;
                if (!eof() && (src.charAt(i) == '+' || src.charAt(i) == '-')) i++;
                while (!eof() && Character.isDigit(src.charAt(i))) i++;
            }
            String n = src.substring(start, i);
            try {
                if (isDouble) return Double.parseDouble(n);
                long v = Long.parseLong(n);
                if (v >= Integer.MIN_VALUE && v <= Integer.MAX_VALUE) return (int) v;
                return v;
            } catch (NumberFormatException e) {
                return Double.parseDouble(n);
            }
        }

        private Object readLiteral(String lit, Object value) {
            if (src.regionMatches(i, lit, 0, lit.length())) { i += lit.length(); return value; }
            throw new IllegalArgumentException("Expected " + lit + " at " + i);
        }

        private void skipWs() { while (!eof() && Character.isWhitespace(src.charAt(i))) i++; }
        private boolean eof() { return i >= src.length(); }
        private boolean peek(char c) { return !eof() && src.charAt(i) == c; }
        private void expect(char c) {
            if (eof() || src.charAt(i) != c) throw new IllegalArgumentException("Expected '" + c + "' at " + i);
            i++;
        }

        @SuppressWarnings("unchecked")
        private static void write(Object value, StringBuilder sb, int indent) {
            if (value == null) { sb.append("null"); return; }
            if (value instanceof String s) { writeString(s, sb); return; }
            if (value instanceof Number || value instanceof Boolean) { sb.append(value.toString()); return; }
            if (value instanceof Map<?, ?> map) {
                sb.append('{');
                boolean first = true;
                for (Map.Entry<?, ?> e : ((Map<?, ?>) map).entrySet()) {
                    if (!first) sb.append(',');
                    sb.append('\n');
                    indent(sb, indent + 2);
                    writeString(String.valueOf(e.getKey()), sb);
                    sb.append(": ");
                    write(e.getValue(), sb, indent + 2);
                    first = false;
                }
                if (!first) { sb.append('\n'); indent(sb, indent); }
                sb.append('}');
                return;
            }
            if (value instanceof List<?> list) {
                sb.append('[');
                boolean first = true;
                for (Object item : list) {
                    if (!first) sb.append(',');
                    sb.append('\n');
                    indent(sb, indent + 2);
                    write(item, sb, indent + 2);
                    first = false;
                }
                if (!first) { sb.append('\n'); indent(sb, indent); }
                sb.append(']');
                return;
            }
            writeString(String.valueOf(value), sb);
        }

        private static void indent(StringBuilder sb, int n) { for (int k = 0; k < n; k++) sb.append(' '); }

        private static void writeString(String s, StringBuilder sb) {
            sb.append('"');
            for (int k = 0; k < s.length(); k++) {
                char c = s.charAt(k);
                switch (c) {
                    case '"': sb.append("\\\""); break;
                    case '\\': sb.append("\\\\"); break;
                    case '\b': sb.append("\\b"); break;
                    case '\f': sb.append("\\f"); break;
                    case '\n': sb.append("\\n"); break;
                    case '\r': sb.append("\\r"); break;
                    case '\t': sb.append("\\t"); break;
                    default:
                        if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                        else sb.append(c);
                }
            }
            sb.append('"');
        }
    }
}
