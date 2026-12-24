package aura.service;

import aura.model.Song;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Instant search over songs (pure logic): case-insensitive, every whitespace
 * separated token must match somewhere in title/artist/album/genre/moods/theme.
 */
public final class SongSearch {

    private SongSearch() {}

    /** Filtered copy of {@code songs} for {@code query}; blank query returns everything. */
    public static List<Song> filter(List<Song> songs, String query) {
        List<Song> out = new ArrayList<>();
        if (songs == null) return out;
        String q = normalize(query);
        for (Song s : songs) {
            if (q.isEmpty() || matches(s, q)) out.add(s);
        }
        return out;
    }

    /** True when the song matches the query (already normalized or raw — normalized here). */
    public static boolean matches(Song song, String query) {
        if (song == null) return false;
        String q = normalize(query);
        if (q.isEmpty()) return true;
        String hay = haystack(song);
        for (String token : q.split("\\s+")) {
            if (!hay.contains(token)) return false;
        }
        return true;
    }

    private static String normalize(String query) {
        return query == null ? "" : query.strip().toLowerCase(Locale.ROOT);
    }

    private static String haystack(Song s) {
        StringBuilder sb = new StringBuilder();
        append(sb, s.getTitle());
        append(sb, s.getArtist());
        append(sb, s.getAlbumOrCollection());
        append(sb, s.getGenre());
        append(sb, s.getThemeKey());
        // Item 6: browsing metadata is searchable too (master prompt: search
        // by title, artist, album, genre, language, mood).
        append(sb, s.getLanguage());
        append(sb, s.getOccasion());
        if (s.getMoods() != null) {
            for (String m : s.getMoods()) append(sb, m);
        }
        return sb.toString().toLowerCase(Locale.ROOT);
    }

    private static void append(StringBuilder sb, String part) {
        if (part == null || part.isBlank()) return;
        if (sb.length() > 0) sb.append(' ');
        sb.append(part.strip().toLowerCase(Locale.ROOT));
    }
}
