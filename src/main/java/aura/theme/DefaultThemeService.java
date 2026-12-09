package aura.theme;

import aura.shared.Song;
import javafx.scene.paint.Color;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Deterministic theme mapping (the explainable core of AURA's novelty).
 *
 * <p>Priority: 1) Song.themeKey 2) Song.genre 3) first Song.moods entry that maps
 * 4) Default. Matching is case/whitespace-insensitive. Every result carries a
 * reason string naming the exact field/value that decided it, e.g.
 * {@code themeKey='calm' on “Midnight Calm”}.
 *
 * <p>Recognised keys: calm, classical, focus, happy, energetic, pop, default
 * (+ documented aliases chill→calm, study→focus, upbeat→happy, workout→energetic).
 * Values a Song does not contain are never invented.
 */
public class DefaultThemeService implements ThemeService {

    private final Map<String, Theme> byKey = new LinkedHashMap<>();

    public DefaultThemeService() {
        put(new Theme("calm", "Calm",
                Color.web("#081a3d"), Color.web("#0a2a5e"), Color.web("#123b7a"), Color.web("#7dd3fc"), ""));
        put(new Theme("classical", "Classical",
                Color.web("#0a0f24"), Color.web("#101a3d"), Color.web("#1d2951"), Color.web("#f5c97b"), ""));
        put(new Theme("focus", "Focus",
                Color.web("#04191d"), Color.web("#062a2e"), Color.web("#0f3d3e"), Color.web("#2dd4bf"), ""));
        put(new Theme("happy", "Happy",
                Color.web("#170a33"), Color.web("#2b1055"), Color.web("#1d4ed8"), Color.web("#f0abfc"), ""));
        put(new Theme("energetic", "Energetic",
                Color.web("#12082e"), Color.web("#1e1b4b"), Color.web("#4c1d95"), Color.web("#a78bfa"), ""));
        put(new Theme("pop", "Pop",
                Color.web("#071224"), Color.web("#0f172a"), Color.web("#155e75"), Color.web("#22d3ee"), ""));
        put(new Theme("default", "Default",
                Color.web("#070b18"), Color.web("#0b1026"), Color.web("#111827"), Color.web("#22d3ee"), ""));
        // Aliases point at the same Theme objects (identical colours).
        byKey.put("chill", byKey.get("calm"));
        byKey.put("study", byKey.get("focus"));
        byKey.put("upbeat", byKey.get("happy"));
        byKey.put("workout", byKey.get("energetic"));
    }

    private void put(Theme t) { byKey.put(t.getKey(), t); }

    @Override
    public Theme defaultTheme() {
        return byKey.get("default").withReason("Default atmosphere (balanced dark navy)");
    }

    @Override
    public Theme resolve(Song song) {
        if (song == null) return defaultTheme();

        Theme t = lookup(song.getThemeKey());
        if (t != null) return t.withReason("themeKey='" + song.getThemeKey().strip() + "' on “" + label(song) + "”");

        t = lookup(song.getGenre());
        if (t != null) return t.withReason("genre='" + song.getGenre().strip() + "' on “" + label(song) + "”");

        if (song.getMoods() != null) {
            for (String mood : song.getMoods()) {
                t = lookup(mood);
                if (t != null) return t.withReason("mood='" + mood.strip() + "' on “" + label(song) + "”");
            }
        }
        return defaultTheme().withReason("No themeKey/genre/mood match for “" + label(song) + "” — Default atmosphere");
    }

    private Theme lookup(String value) {
        if (value == null) return null;
        String key = value.strip().toLowerCase(Locale.ROOT);
        return key.isEmpty() ? null : byKey.get(key);
    }

    private static String label(Song s) {
        return s.getTitle() == null || s.getTitle().isBlank() ? "(untitled)" : s.getTitle();
    }
}
