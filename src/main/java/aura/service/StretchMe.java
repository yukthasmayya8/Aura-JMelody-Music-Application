package aura.service;

import aura.model.Song;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * "Stretch Me" — the Familiar ↔ Surprise recommender (pure logic, no JavaFX).
 *
 * <p>Repetitive recommendations happen because players keep resurfacing what
 * you already play. This ranks the catalogue by how familiar it is to you
 * (your own play counts, plus how often you play its moods and genres) and
 * lets the slider choose where on that spectrum to sit: 0 keeps your
 * favourites, 1 surfaces the moods and genres you have barely touched, and
 * the middle deliberately interleaves familiar and unfamiliar picks so the
 * list never collapses into one or the other. Every pick carries a one-line
 * reason built from the same real counts — nothing is invented.
 */
public final class StretchMe {

    /** One recommendation with the honest reason behind it. */
    public record Recommendation(Song song, String reason) {}

    private StretchMe() {}

    /**
     * @param catalogue  songs to choose from
     * @param playCounts song id → times played (null/absent = never played)
     * @param slider     0.0 = Familiar, 1.0 = Surprise (clamped)
     * @param limit      maximum recommendations (≤ 0 → empty)
     */
    public static List<Recommendation> select(List<Song> catalogue,
                                              Map<String, Integer> playCounts,
                                              double slider, int limit) {
        if (catalogue == null || catalogue.isEmpty() || limit <= 0) return List.of();
        if (Double.isNaN(slider)) slider = 0;
        slider = Math.max(0, Math.min(1, slider));
        final double s = slider; // lambda-friendly copy of the clamped slider

        Map<String, Integer> moodFam = new HashMap<>();
        Map<String, Integer> genreFam = new HashMap<>();
        for (Song song : catalogue) {
            int plays = playsOf(playCounts, song);
            if (song.getMoods() != null) {
                for (String mood : song.getMoods()) {
                    if (mood != null && !mood.isBlank()) {
                        moodFam.merge(mood.strip().toLowerCase(Locale.ROOT), plays, Integer::sum);
                    }
                }
            }
            if (song.getGenre() != null && !song.getGenre().isBlank()) {
                genreFam.merge(song.getGenre().strip().toLowerCase(Locale.ROOT), plays, Integer::sum);
            }
        }

        // Familiarity order: most familiar first (ties stay alphabetical so the
        // ranking is deterministic for tests and repeat runs).
        List<Entry> entries = new ArrayList<>();
        for (Song song : catalogue) {
            entries.add(new Entry(song, familiarity(song, playCounts, moodFam, genreFam)));
        }
        for (Entry e : entries) e.total = entries.size();
        entries.sort(Comparator.comparingDouble((Entry e) -> e.familiarity).reversed()
                .thenComparing(e -> titleOf(e.song))
                .thenComparing(e -> e.song.getId() == null ? "" : e.song.getId()));
        for (int i = 0; i < entries.size(); i++) entries.get(i).posFam = i;

        final int n = entries.size();
        // Rank blend: slider 0 = familiar order, 1 = exactly reversed, and the
        // midpoint ties on purpose — ties then alternate ends (0, n-1, 1, …)
        // so a half-way slider really mixes both worlds.
        entries.sort(Comparator.<Entry>comparingDouble(
                        e -> (1 - s) * e.posFam + s * (n - 1 - e.posFam))
                .thenComparingInt(StretchMe::interleaveIndex)
                .thenComparing(e -> titleOf(e.song)));

        List<Recommendation> out = new ArrayList<>();
        for (int i = 0; i < Math.min(limit, entries.size()); i++) {
            Entry e = entries.get(i);
            out.add(new Recommendation(e.song, reason(e.song, playCounts, moodFam, genreFam, slider)));
        }
        return List.copyOf(out);
    }

    /**
     * Familiarity of one song in [0, 1): mostly its own play count, plus how
     * often its moods and genres show up in your history.
     */
    public static double familiarity(Song song, Map<String, Integer> playCounts,
                                     Map<String, Integer> moodFam, Map<String, Integer> genreFam) {
        if (song == null) return 0;
        double own = bounded(playsOf(playCounts, song));
        double mood = 0;
        if (song.getMoods() != null && !song.getMoods().isEmpty()) {
            for (String m : song.getMoods()) {
                if (m == null || m.isBlank()) continue;
                mood = Math.max(mood, bounded(moodFam.getOrDefault(m.strip().toLowerCase(Locale.ROOT), 0)));
            }
        }
        double genre = bounded(song.getGenre() == null || song.getGenre().isBlank() ? 0
                : genreFam.getOrDefault(song.getGenre().strip().toLowerCase(Locale.ROOT), 0));
        return 0.5 * own + 0.3 * mood + 0.2 * genre;
    }

    /** Alternating tie-break: 0, n-1, 1, n-2, … (a genuine mix at the middle). */
    private static int interleaveIndex(Entry e) {
        int n = e.total;
        int p = e.posFam;
        int fromEnd = Math.min(p, n - 1 - p);
        return fromEnd * 2 + (p < n - 1 - p ? 0 : 1);
    }

    private static double bounded(int count) {
        return count <= 0 ? 0 : count / (double) (count + 1);
    }

    private static String reason(Song song, Map<String, Integer> playCounts,
                                 Map<String, Integer> moodFam, Map<String, Integer> genreFam,
                                 double slider) {
        int plays = playsOf(playCounts, song);
        String mood = firstMood(song);
        String genre = song.getGenre() == null || song.getGenre().isBlank() ? null : song.getGenre().strip();

        if (slider <= 0.33) {
            if (plays > 0) return "Familiar — you've played it " + plural(plays);
            return "Familiar ground — your usual " + (mood != null ? mood.toLowerCase(Locale.ROOT) : "sound");
        }
        if (slider >= 0.67) {
            if (plays == 0) {
                return "Surprise — you haven't played this"
                        + (mood != null ? " — a fresh " + mood.toLowerCase(Locale.ROOT) + " pick" : " yet");
            }
            String extra = "";
            if (mood != null && moodFam.getOrDefault(mood.toLowerCase(Locale.ROOT), 0) <= 1) {
                extra = "; " + mood.toLowerCase(Locale.ROOT) + " is rare in your history";
            } else if (genre != null && genreFam.getOrDefault(genre.toLowerCase(Locale.ROOT), 0) <= 1) {
                extra = "; you rarely play " + genre;
            }
            return "Surprise — one of your least-played tracks (" + plural(plays) + ")" + extra;
        }
        if (plays == 0) return "A gentle stretch — new to you"
                + (mood != null ? ", still " + mood.toLowerCase(Locale.ROOT) : "");
        return "A gentle stretch — you've played it " + plural(plays)
                + (genre != null ? " · " + genre : "");
    }

    private static int playsOf(Map<String, Integer> playCounts, Song song) {
        if (playCounts == null || song == null || song.getId() == null) return 0;
        return Math.max(0, playCounts.getOrDefault(song.getId(), 0));
    }

    private static String firstMood(Song song) {
        if (song == null || song.getMoods() == null) return null;
        for (String m : song.getMoods()) {
            if (m != null && !m.isBlank()) return m.strip();
        }
        return null;
    }

    private static String titleOf(Song song) {
        return song.getTitle() == null ? "" : song.getTitle().toLowerCase(Locale.ROOT);
    }

    private static String plural(int n) {
        return n == 1 ? "once" : n + " times";
    }

    private static final class Entry {
        final Song song;
        final double familiarity;
        int posFam;
        int total;

        Entry(Song song, double familiarity) {
            this.song = song;
            this.familiarity = familiarity;
        }
    }
}
