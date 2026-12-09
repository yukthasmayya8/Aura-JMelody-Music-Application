package aura.theme;

import aura.shared.Song;
import aura.playback.PlaybackService;
import aura.playback.PlaybackState;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ChangeListener;

import java.util.Optional;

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
public class ThemeController {

    private final ThemeService themeService;
    private final ObjectProperty<Theme> currentTheme = new SimpleObjectProperty<>();
    private final ChangeListener<PlaybackState> stateListener = (obs, o, n) -> evaluate();
    private final ChangeListener<Song> songListener = (obs, o, n) -> evaluate();
    private PlaybackService service;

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

    private void evaluate() {
        if (service == null) return;
        decide(service.getState(), service.getCurrentSong(), themeService)
                .ifPresent(t -> {
                    Theme cur = currentTheme.get();
                    if (cur == null || !cur.getKey().equals(t.getKey()) || !cur.getReason().equals(t.getReason())) {
                        currentTheme.set(t);
                    }
                });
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
