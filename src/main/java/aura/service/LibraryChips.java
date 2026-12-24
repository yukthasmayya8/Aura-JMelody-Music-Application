package aura.service;

import aura.model.Song;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;

/**
 * Item 6 — filter chips for My Library: pure set logic over a song's
 * browsing metadata (language, occasion, artist), unit-tested without JavaFX.
 *
 * <p>Rules: an empty selection in a group means "no filter" for that group;
 * with values selected, a song must match <b>at least one</b> value in the
 * group (OR inside a group); different groups must <b>all</b> match (AND
 * across groups). A song whose value is unknown (null/blank) never matches a
 * filtered group — unknown is only reachable when nothing is selected, so
 * "no selection" always shows everything.
 */
public final class LibraryChips {

    private LibraryChips() {}

    /** Distinct non-blank values across the songs, trimmed, sorted A→Z, case-insensitively unique. */
    public static List<String> distinctValues(List<Song> songs, Function<Song, String> value) {
        Set<String> out = new LinkedHashSet<>();
        if (songs != null && value != null) {
            for (Song s : songs) {
                if (s == null) continue;
                String v = value.apply(s);
                if (v != null && !v.isBlank()) out.add(v.trim());
            }
        }
        List<String> list = new ArrayList<>(out);
        list.sort(String.CASE_INSENSITIVE_ORDER);
        return list;
    }

    /** Case-insensitive membership test; {@code selected} empty → passes. */
    public static boolean groupMatches(String songValue, Set<String> selected) {
        if (selected == null || selected.isEmpty()) return true;
        if (songValue == null || songValue.isBlank()) return false;
        String v = songValue.strip().toLowerCase(Locale.ROOT);
        for (String s : selected) {
            if (s != null && v.equals(s.strip().toLowerCase(Locale.ROOT))) return true;
        }
        return false;
    }

    /** True when the song passes every chip group (AND across groups). */
    public static boolean matches(Song song, Set<String> languages, Set<String> occasions, Set<String> artists) {
        if (song == null) return false;
        return groupMatches(song.getLanguage(), languages)
                && groupMatches(song.getOccasion(), occasions)
                && groupMatches(song.getArtist(), artists);
    }

    /** The subset of {@code songs} passing all three chip groups, order preserved. */
    public static List<Song> filter(List<Song> songs, Set<String> languages, Set<String> occasions, Set<String> artists) {
        List<Song> out = new ArrayList<>();
        if (songs == null) return out;
        for (Song s : songs) {
            if (matches(s, languages, occasions, artists)) out.add(s);
        }
        return out;
    }
}
