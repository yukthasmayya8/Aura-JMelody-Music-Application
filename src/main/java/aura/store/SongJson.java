package aura.store;

import aura.model.Song;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Song ↔ JSON conversion shared by all local stores (favourites, history,
 * playlists). One place defines which fields persist, so every data file
 * round-trips identically.
 */
public final class SongJson {

    private SongJson() {}

    public static Map<String, Object> toJson(Song s) {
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
        // Item 6 browsing metadata: always written (null when unknown) so a
        // round trip is stable; older files simply lack these keys.
        m.put("language", s.getLanguage());
        m.put("occasion", s.getOccasion());
        m.put("durationMillis", s.getDurationMillis());
        m.put("cacheStatus", s.getCacheStatus() == null ? Song.CacheStatus.UNKNOWN.name() : s.getCacheStatus().name());
        return m;
    }

    /** Returns null when the value is not a usable song object (missing id). */
    @SuppressWarnings("unchecked")
    public static Song fromJson(Object o) {
        if (!(o instanceof Map<?, ?> raw)) return null;
        Map<String, Object> m = (Map<String, Object>) raw;
        String id = str(m.get("id"));
        String title = str(m.get("title"));
        if (id == null || id.isBlank()) return null;
        Song.Builder b = Song.builder(id, title == null || title.isBlank() ? "(untitled)" : title)
                .artist(str(m.get("artist"))).albumOrCollection(str(m.get("albumOrCollection"))).genre(str(m.get("genre")))
                .sourceItemId(str(m.get("sourceItemId"))).sourceFileName(str(m.get("sourceFileName")))
                .sourceUrl(str(m.get("sourceUrl"))).localCachePath(str(m.get("localCachePath")))
                .licenseAttribution(str(m.get("licenseAttribution"))).themeKey(str(m.get("themeKey")))
                .artworkPath(str(m.get("artworkPath"))).downloadPermitted(bool(m.get("downloadPermitted")))
                // Item 6: keys absent from pre-Item-6 files read as null / 0 — old files load unchanged.
                .language(str(m.get("language"))).occasion(str(m.get("occasion")))
                .durationMillis(num(m.get("durationMillis")))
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

    private static String str(Object o) { return o == null ? null : String.valueOf(o); }

    private static long num(Object o) {
        if (o instanceof Number n) return n.longValue();
        if (o instanceof String s) { try { return Long.parseLong(s.trim()); } catch (NumberFormatException ignored) { return 0L; } }
        return 0L;
    }

    private static boolean bool(Object o) {
        if (o instanceof Boolean b) return b;
        if (o instanceof String s) return Boolean.parseBoolean(s);
        return false;
    }

    private static Song.CacheStatus cacheStatus(String s) {
        if (s == null || s.isBlank()) return Song.CacheStatus.UNKNOWN;
        try { return Song.CacheStatus.valueOf(s); }
        catch (IllegalArgumentException e) { return Song.CacheStatus.UNKNOWN; }
    }
}
