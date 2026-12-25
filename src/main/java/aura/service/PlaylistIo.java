package aura.service;

import aura.model.Song;
import aura.store.JsonMini;
import aura.store.PlaylistStore;
import aura.store.SongJson;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Item 7 — playlist sharing: export a playlist as an AURA JSON file
 * ({@code .aura-playlist.json}) or as plain {@code .m3u}, and import either
 * back. Sharing is <b>metadata, never audio</b>: the JSON carries the same
 * song records the local stores use ({@link SongJson}), and each M3U entry
 * points at the path/URL the song already has — no file is copied, no
 * network request is made, nothing is invented. Unrecognised M3U entries are
 * counted and reported, never silently dropped or faked into songs.
 */
public final class PlaylistIo {

    public static final String FORMAT = "aura-playlist";
    public static final int VERSION = 1;

    /** Outcome of an import: honest counts the UI shows verbatim. */
    public record ImportResult(String playlistName, int added, int skipped) {
        public String summary() {
            StringBuilder sb = new StringBuilder("Imported playlist “").append(playlistName)
                    .append("”: ").append(added).append(" track").append(added == 1 ? "" : "s");
            if (skipped > 0) {
                sb.append(", ").append(skipped).append(" entr").append(skipped == 1 ? "y" : "ies")
                        .append(" skipped (not recognised as songs AURA knows)");
            }
            return sb.toString();
        }
    }

    private PlaylistIo() {}

    // --------------------------------------------------------------- export

    /** Write the playlist as an AURA JSON document (same records as data/). */
    public static void exportJson(PlaylistStore store, String name, Path target) throws IOException {
        if (store == null || !store.exists(name)) {
            throw new IOException("No playlist named “" + name + "” exists.");
        }
        List<Song> songs = store.songs(name);
        List<Object> records = new ArrayList<>(songs.size());
        for (Song s : songs) records.add(SongJson.toJson(s));
        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("format", FORMAT);
        doc.put("version", VERSION);
        doc.put("name", name);
        doc.put("exportedAt", Instant.now().toString());
        doc.put("songs", records);
        try {
            Files.writeString(target, JsonMini.stringify(doc), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IOException("Could not write the playlist file: " + e.getMessage(), e);
        }
    }

    /**
     * Write the playlist as {@code #EXTM3U}. Every entry points at the
     * location the song already has (local cache path, else its source URL);
     * songs with no location at all are left out — and if that leaves
     * nothing, the export fails honestly instead of writing an empty file.
     */
    public static void exportM3U(List<Song> songs, String name, Path target) throws IOException {
        StringBuilder sb = new StringBuilder("#EXTM3U\n");
        sb.append("# Exported from AURA — ").append(flat(name)).append('\n');
        int written = 0;
        for (Song s : songs == null ? List.<Song>of() : songs) {
            if (s == null) continue;
            String location = location(s);
            if (location == null) continue;
            long secs = s.getDurationMillis() > 0 ? s.getDurationMillis() / 1000 : -1;
            String title = flat(s.getTitle() == null ? "" : s.getTitle());
            String artist = flat(s.getArtist() == null ? "" : s.getArtist());
            sb.append("#EXTINF:").append(secs).append(',').append(title);
            if (!artist.isEmpty()) sb.append(" - ").append(artist);
            sb.append('\n').append(location).append('\n');
            written++;
        }
        if (written == 0) {
            throw new IOException("None of the songs in this playlist has a local file or source"
                    + " URL recorded — there is nothing for an .m3u to point at.");
        }
        Files.writeString(target, sb.toString(), StandardCharsets.UTF_8);
    }

    // --------------------------------------------------------------- import

    /**
     * Import a playlist file (AURA JSON or any .m3u) into {@code store}.
     * The playlist name comes from the file (or its stem); a name collision
     * gets an honest “ (imported …)” suffix rather than an overwrite.
     *
     * @param knownSongs songs the app currently knows (catalogue, My Music,
     *                   favourites, history) used to match M3U entries by
     *                   the exact location they point at
     * @throws IOException with a user-readable reason; nothing is written
     *                     to the store when the file cannot be imported
     */
    public static ImportResult importFile(Path source, PlaylistStore store, List<Song> knownSongs)
            throws IOException {
        if (source == null || !Files.isRegularFile(source)) {
            throw new IOException("That file does not exist: " + source);
        }
        String text;
        try {
            text = Files.readString(source, StandardCharsets.UTF_8);
        } catch (CharacterCodingException e) {
            throw new IOException("“" + source.getFileName() + "” is not UTF-8 text — AURA can only"
                    + " import playlist text files.", e);
        }
        if (text.isBlank()) throw new IOException("“" + source.getFileName() + "” is empty — nothing to import.");
        return text.stripLeading().startsWith("{")
                ? importJson(text, source, store, knownSongs)
                : importM3U(text, source, store, knownSongs);
    }

    private static ImportResult importJson(String text, Path source, PlaylistStore store,
                                           List<Song> knownSongs) throws IOException {
        Object parsed;
        try {
            parsed = JsonMini.parse(text);
        } catch (RuntimeException e) {
            throw new IOException("“" + source.getFileName() + "” is not a readable AURA playlist"
                    + " export (" + (e.getMessage() == null ? "invalid JSON" : e.getMessage()) + ").", e);
        }
        if (!(parsed instanceof Map<?, ?> doc)) {
            throw new IOException("“" + source.getFileName() + "” is not an AURA playlist export"
                    + " (expected a JSON object).");
        }
        if (!FORMAT.equals(doc.get("format"))) {
            throw new IOException("“" + source.getFileName() + "” is not an AURA playlist export"
                    + " (expected “format”: “" + FORMAT + "”).");
        }
        Object version = doc.get("version");
        if (version instanceof Number n && n.intValue() > VERSION) {
            throw new IOException("“" + source.getFileName() + "” was written by a newer AURA"
                    + " (format version " + n.intValue() + ").");
        }
        String name = doc.get("name") instanceof String s && !s.isBlank() ? s.strip() : stem(source);
        if (!(doc.get("songs") instanceof List<?> records)) {
            throw new IOException("“" + source.getFileName() + "” has no “songs” array —"
                    + " nothing was imported.");
        }
        List<Song> resolved = new ArrayList<>();
        int skipped = 0;
        java.util.LinkedHashSet<String> seen = new java.util.LinkedHashSet<>();
        for (Object record : records) {
            Song s = SongJson.fromJson(record);
            if (s == null || !seen.add(s.getId())) { skipped++; continue; }
            resolved.add(known(knownSongs, s));
        }
        if (resolved.isEmpty() && skipped > 0) {
            throw new IOException("None of the " + skipped + " entries in “" + source.getFileName()
                    + "” is a song AURA can read — nothing was imported.");
        }
        String target = freeName(store, name);
        if (!store.create(target)) {
            throw new IOException(store.getWarning() == null ? "The playlist could not be created."
                    : store.getWarning());
        }
        for (Song s : resolved) {
            if (!store.addSong(target, s)) {
                throw new IOException((store.getWarning() == null ? "A track could not be added."
                        : store.getWarning()) + " Playlist “" + target + "” was created with "
                        + resolved.size() + " track(s) before the failure.");
            }
        }
        return new ImportResult(target, resolved.size(), skipped);
    }

    private static ImportResult importM3U(String text, Path source, PlaylistStore store,
                                          List<Song> knownSongs) throws IOException {
        List<String> entries = new ArrayList<>();
        for (String raw : text.split("\r?\n")) {
            String line = raw.strip();
            if (line.isEmpty() || line.startsWith("#")) continue;
            entries.add(line);
        }
        if (entries.isEmpty()) {
            throw new IOException("No track entries found in “" + source.getFileName()
                    + "” — an .m3u needs at least one file line.");
        }
        List<Song> matched = new ArrayList<>();
        java.util.LinkedHashSet<String> seen = new java.util.LinkedHashSet<>();
        for (String entry : entries) {
            Song hit = null;
            for (Song known : knownSongs == null ? List.<Song>of() : knownSongs) {
                if (known != null && entry.equals(location(known))) { hit = known; break; }
            }
            if (hit != null && seen.add(hit.getId())) matched.add(hit);
        }
        int skipped = entries.size() - matched.size();
        if (matched.isEmpty()) {
            throw new IOException("None of the " + entries.size() + " entries in “"
                    + source.getFileName() + "” matches a song AURA knows (catalogue, My Music,"
                    + " favourites, history) — nothing was imported.");
        }
        String name = stem(source);
        String target = freeName(store, name);
        if (!store.create(target)) {
            throw new IOException(store.getWarning() == null ? "The playlist could not be created."
                    : store.getWarning());
        }
        for (Song s : matched) {
            if (!store.addSong(target, s)) {
                throw new IOException((store.getWarning() == null ? "A track could not be added."
                        : store.getWarning()) + " Playlist “" + target + "” was created with "
                        + matched.size() + " track(s) before the failure.");
            }
        }
        return new ImportResult(target, matched.size(), skipped);
    }

    // ------------------------------------------------------------- helpers

    /** The location an M3U entry (or export) points at: cache path first. */
    static String location(Song s) {
        String path = s.getLocalCachePath();
        if (path != null && !path.isBlank()) return path.strip();
        String url = s.getSourceUrl();
        return url == null || url.isBlank() ? null : url.strip();
    }

    /** Prefer the app's live instance of a known song over the parsed copy. */
    private static Song known(List<Song> knownSongs, Song parsed) {
        if (knownSongs != null) {
            for (Song k : knownSongs) {
                if (k != null && parsed.getId() != null && parsed.getId().equals(k.getId())) return k;
            }
        }
        return parsed;
    }

    /** A playlist name that does not collide with an existing one. */
    private static String freeName(PlaylistStore store, String base) {
        String candidate = base;
        if (store.exists(candidate)) candidate = base + " (imported)";
        int n = 2;
        while (store.exists(candidate)) candidate = base + " (imported " + (n++) + ")";
        return candidate;
    }

    /** File name without its playlist extension ("x.aura-playlist.json" → "x"). */
    private static String stem(Path source) {
        String name = source.getFileName() == null ? "" : source.getFileName().toString();
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        if (lower.endsWith(".aura-playlist.json")) name = name.substring(0, name.length() - ".aura-playlist.json".length());
        else if (lower.endsWith(".m3u8") || lower.endsWith(".m3u") || lower.endsWith(".json")) {
            name = name.substring(0, name.lastIndexOf('.'));
        }
        name = name.strip();
        return name.isEmpty() ? "Imported playlist" : name;
    }

    /** One-line-safe label (M3U comments and JSON strings must not break). */
    private static String flat(String s) {
        return s.replace('\n', ' ').replace('\r', ' ').strip();
    }
}
