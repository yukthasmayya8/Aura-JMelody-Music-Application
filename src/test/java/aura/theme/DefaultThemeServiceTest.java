package aura.theme;

import aura.shared.Song;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DefaultThemeServiceTest {

    private final DefaultThemeService themes = new DefaultThemeService();

    private Song song(String themeKey, String genre, String... moods) {
        return Song.builder("t1", "Test Song").themeKey(themeKey).genre(genre).moods(java.util.List.of(moods)).build();
    }

    @Test void themeKeyWinsOverGenreAndMood() {
        Theme t = themes.resolve(song("focus", "Pop", "Happy"));
        assertEquals("focus", t.getKey());
        assertTrue(t.getReason().contains("themeKey"), t.getReason());
    }

    @Test void genreWinsOverMoodWhenNoThemeKey() {
        Theme t = themes.resolve(song("", "Classical", "Happy"));
        assertEquals("classical", t.getKey());
        assertTrue(t.getReason().contains("genre"), t.getReason());
    }

    @Test void firstMatchingMoodWinsWhenNoThemeKeyOrGenre() {
        Theme t = themes.resolve(song(null, "UnknownGenre", "Jazz", "Calm", "Happy"));
        assertEquals("calm", t.getKey());
        assertTrue(t.getReason().contains("mood='Calm'"), t.getReason());
    }

    @Test void unknownMetadataUsesDefault() {
        Theme t = themes.resolve(song("zzz", "qqq", "nope"));
        assertEquals("default", t.getKey());
        assertTrue(t.getReason().contains("Default"), t.getReason());
    }

    @Test void nullSongUsesDefault() {
        assertEquals("default", themes.resolve(null).getKey());
        assertEquals("default", themes.defaultTheme().getKey());
    }

    @Test void matchingIsCaseAndSpaceInsensitive() {
        assertEquals("energetic", themes.resolve(song("  ENERGETIC ", null)).getKey());
        assertEquals("happy", themes.resolve(song(null, " Happy ")).getKey());
    }

    @Test void popMapsToPopTheme() {
        assertEquals("pop", themes.resolve(song(null, "Pop")).getKey());
    }
}
