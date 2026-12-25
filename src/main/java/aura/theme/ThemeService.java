package aura.theme;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.stage.Stage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Collections;
import java.util.Objects;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.concurrent.Task;
import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;
import javafx.util.Duration;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Optional;
import java.util.LinkedHashMap;
import java.util.Map;
import javafx.beans.value.ChangeListener;
import javafx.animation.FadeTransition;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;
import javafx.stage.FileChooser;
import aura.model.Song;
import aura.service.PlaybackService;
import aura.service.PlaybackService.PlaybackState;

/**
 * Shared theme contract. Implementations must be deterministic and explainable:
 * for a given Song the same Theme (and reason) must always be produced.
 * The priority order themeKey → genre → moods → Default is fixed
 * (see {@link DefaultThemeService}).
 */
public interface ThemeService {

    /** Theme for a song using priority themeKey → genre → first matching mood → Default. */
    Theme resolve(Song song);

    /** The balanced dark-navy fallback atmosphere. */
    Theme defaultTheme();

/**
 * One visual atmosphere: gradient stops + accent, a display name, and the
 * human-readable reason this theme was chosen for a song (used in the UI/viva
 * so the mapping is always explainable: "why this colour for this song?").
 */
final class Theme {

    private final String key;
    private final String displayName;
    private final Color topColor;
    private final Color midColor;
    private final Color bottomColor;
    private final Color accentColor;
    private final String reason;

    public Theme(String key, String displayName, Color top, Color mid, Color bottom, Color accent, String reason) {
        this.key = key;
        this.displayName = displayName;
        this.topColor = top;
        this.midColor = mid;
        this.bottomColor = bottom;
        this.accentColor = accent;
        this.reason = reason == null ? "" : reason;
    }

    /** Same colours/name, new explanation (per-song reason string). */
    public Theme withReason(String newReason) {
        return new Theme(key, displayName, topColor, midColor, bottomColor, accentColor, newReason);
    }

    public String getKey() { return key; }
    public String getDisplayName() { return displayName; }
    public Color getTopColor() { return topColor; }
    public Color getMidColor() { return midColor; }
    public Color getBottomColor() { return bottomColor; }
    public Color getAccentColor() { return accentColor; }
    public String getReason() { return reason; }

    @Override public String toString() { return displayName; }
}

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
class DefaultThemeService implements ThemeService {

    private final Map<String, Theme> byKey = new LinkedHashMap<>();

    public DefaultThemeService() {
        put(new Theme("calm", "Calm",
                Color.web("#0a1f4d"), Color.web("#1256a8"), Color.web("#1f83d8"), Color.web("#7dd3fc"), ""));
        put(new Theme("classical", "Classical",
                Color.web("#17102e"), Color.web("#2c1c5c"), Color.web("#4c2a85"), Color.web("#f5c97b"), ""));
        put(new Theme("focus", "Focus",
                Color.web("#03251f"), Color.web("#065f52"), Color.web("#0d9488"), Color.web("#5eead4"), ""));
        put(new Theme("happy", "Happy",
                Color.web("#3b0764"), Color.web("#7c3aed"), Color.web("#2563eb"), Color.web("#f0abfc"), ""));
        put(new Theme("energetic", "Energetic",
                Color.web("#2e1065"), Color.web("#6d28d9"), Color.web("#c026d3"), Color.web("#e879f9"), ""));
        put(new Theme("pop", "Pop",
                Color.web("#1a1035"), Color.web("#6d28d9"), Color.web("#8b5cf6"), Color.web("#c4b5fd"), ""));
        put(new Theme("default", "Midnight Purple",
                Color.web("#0b0816"), Color.web("#1a1035"), Color.web("#2a1a52"), Color.web("#a78bfa"), ""));
        put(new Theme("light", "Lavender",
                Color.web("#2d2450"), Color.web("#4b3f78"), Color.web("#8b7cc8"), Color.web("#ede9fe"), ""));
        put(new Theme("sunset", "Warm Sunset",
                Color.web("#2a1020"), Color.web("#7c2d3e"), Color.web("#f59e6c"), Color.web("#ffd6a5"), ""));
        put(new Theme("ocean", "Ocean Blue",
                Color.web("#051a2d"), Color.web("#0b4f7a"), Color.web("#38bdf8"), Color.web("#bae6fd"), ""));
        put(new Theme("rose", "Rose",
                Color.web("#2a1022"), Color.web("#7a2e5a"), Color.web("#f472b6"), Color.web("#fbcfe8"), ""));
        put(new Theme("forest", "Forest Calm",
                Color.web("#081a14"), Color.web("#14532d"), Color.web("#34d399"), Color.web("#bbf7d0"), ""));
        // Aliases point at the same Theme objects (identical colours).
        byKey.put("chill", byKey.get("calm"));
        byKey.put("study", byKey.get("focus"));
        byKey.put("upbeat", byKey.get("happy"));
        byKey.put("workout", byKey.get("energetic"));
    }

    private void put(Theme t) { byKey.put(t.getKey(), t); }

    /** Settings (Item 5): look a theme up by key for pinning; empty = unknown. */
    public Optional<Theme> byKey(String key) {
        if (key == null) return Optional.empty();
        return Optional.ofNullable(byKey.get(key.trim().toLowerCase(java.util.Locale.ROOT)));
    }

    /** Every selectable theme key in declaration order (the Settings swatches). */
    public List<String> keys() {
        List<String> out = new ArrayList<>();
        for (String k : byKey.keySet()) {
            if (!out.contains(k) && byKey.get(k).getKey().equals(k)) out.add(k);
        }
        return out;
    }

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

/**
 * Binds the visual theme to ACTUAL playback — the heart of the novelty
 * "Playback-Synchronised Adaptive Soundspace".
 *
 * <p>State table (exact agreed behaviour):
 * <pre>
 * PLAYING                  → apply resolve(currentSong)   (selection alone never reaches here)
 * PAUSED                   → retain current theme
 * PREPARING / READY        → retain current theme (no flash while the next track loads)
 * STOPPED / COMPLETED /
 * ERROR / EMPTY            → Default theme
 * </pre>
 * The decision is isolated in {@link #decide} so it is unit-testable without a UI.
 * The PlayerView only renders whatever {@link #currentThemeProperty()} publishes.
 */
class ThemeController {

    private final ThemeService themeService;
    private final ObjectProperty<Theme> currentTheme = new SimpleObjectProperty<>();
    private final ChangeListener<PlaybackState> stateListener = (obs, o, n) -> evaluate();
    private final ChangeListener<Song> songListener = (obs, o, n) -> evaluate();
    private PlaybackService service;
    private Theme pinned;

    public ThemeController(ThemeService themeService) {
        this.themeService = themeService;
        this.currentTheme.set(themeService.defaultTheme());
    }

    /** Convenience: controller already listening to a PlaybackService. */
    public ThemeController(ThemeService themeService, PlaybackService service) {
        this(themeService);
        attach(service);
    }

    public void attach(PlaybackService newService) {
        detach();
        this.service = newService;
        if (newService != null) {
            newService.stateProperty().addListener(stateListener);
            newService.currentSongProperty().addListener(songListener);
            evaluate();
        }
    }

    public void detach() {
        if (service != null) {
            service.stateProperty().removeListener(stateListener);
            service.currentSongProperty().removeListener(songListener);
            service = null;
        }
    }

    public ObjectProperty<Theme> currentThemeProperty() { return currentTheme; }
    public Theme getCurrentTheme() { return currentTheme.get(); }

    /**
     * Settings (Item 5): pin the visual theme so it no longer follows the
     * song. {@code null} unpins and normal song-based decisions resume on the
     * next state/song change (or immediately, if idle).
     */
    public void setPinnedTheme(Theme theme) {
        this.pinned = theme;
        if (theme != null) {
            publish(theme.withReason("pinned in Settings"));
        } else if (service != null) {
            evaluate();
        } else {
            currentTheme.set(themeService.defaultTheme());
        }
    }

    /** The pinned theme, or null when the theme follows the song. */
    public Theme getPinnedTheme() { return pinned; }

    private void evaluate() {
        if (service == null) return;
        if (pinned != null) {
            publish(pinned);
            return;
        }
        decide(service.getState(), service.getCurrentSong(), themeService).ifPresent(this::publish);
    }

    private void publish(Theme t) {
        Theme cur = currentTheme.get();
        if (cur == null || !cur.getKey().equals(t.getKey()) || !cur.getReason().equals(t.getReason())) {
            currentTheme.set(t);
        }
    }

    /**
     * Pure decision: empty = retain current theme; present = apply this theme.
     */
    public static Optional<Theme> decide(PlaybackState state, Song song, ThemeService themes) {
        if (state == null) return Optional.empty();
        return switch (state) {
            case PLAYING -> Optional.of(themes.resolve(song));
            case PAUSED, PREPARING, READY -> Optional.empty();
            case STOPPED, COMPLETED, ERROR, EMPTY -> Optional.of(themes.defaultTheme());
        };
    }
}



}


