package aura.theme;

import aura.playback.PlaybackState;
import aura.shared.Song;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class ThemeControllerTest {

    private final DefaultThemeService themes = new DefaultThemeService();
    private final Song calm = Song.builder("1", "Calm Song").themeKey("calm").build();
    private final Song energetic = Song.builder("2", "Energy Song").themeKey("energetic").build();

    @Test void playingAppliesSongTheme() {
        Optional<Theme> t = ThemeController.decide(PlaybackState.PLAYING, calm, themes);
        assertTrue(t.isPresent());
        assertEquals("calm", t.get().getKey());
    }

    @Test void pauseRetainsTheme() {
        assertTrue(ThemeController.decide(PlaybackState.PAUSED, calm, themes).isEmpty());
    }

    @Test void preparingAndReadyRetainTheme() {
        assertTrue(ThemeController.decide(PlaybackState.PREPARING, energetic, themes).isEmpty());
        assertTrue(ThemeController.decide(PlaybackState.READY, energetic, themes).isEmpty());
    }

    @Test void stopCompleteErrorEmptyResetToDefault() {
        for (PlaybackState s : new PlaybackState[]{PlaybackState.STOPPED, PlaybackState.COMPLETED, PlaybackState.ERROR, PlaybackState.EMPTY}) {
            Optional<Theme> t = ThemeController.decide(s, calm, themes);
            assertTrue(t.isPresent(), s.toString());
            assertEquals("default", t.get().getKey(), s.toString());
        }
    }

    @Test void playingWithNullSongUsesDefaultNotCrash() {
        Optional<Theme> t = ThemeController.decide(PlaybackState.PLAYING, null, themes);
        assertTrue(t.isPresent());
        assertEquals("default", t.get().getKey());
    }
}
