package aura;

import aura.model.Song;
import aura.service.PlaybackService;
import aura.service.PlaybackService.AudioCacheService;
import aura.service.PlaybackService.FileAudioCacheService;
import aura.service.PlaybackService.HistoryService;
import aura.service.PlaybackService.PlaybackState;
import aura.store.SettingsStore;
import aura.theme.ThemeService;
import javafx.concurrent.Task;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Item 5 — Settings: persistence, the Kids/Travel mode policy, the Travel
 * offline gate on the one cache service, the track-policy gate on the one
 * PlaybackService, and the pinned-theme contract. All pure logic: no UI.
 */
class SettingsTests {

    // ------------------------------------------------------------ persistence

    @Test void defaultsAreHonest(@TempDir Path dir) {
        SettingsStore s = new SettingsStore(dir);
        assertEquals(SettingsStore.THEME_AUTO, s.getThemeKey());
        assertEquals(SettingsStore.MODE_NORMAL, s.getMode());
        assertEquals(1.0, s.getFontScale(), 0.0001);
        assertFalse(s.isReduceMotion());
        assertFalse(s.isPhonePreview());
        assertNull(s.getWarning());
    }

    @Test void saveAndReloadRoundTrip(@TempDir Path dir) {
        SettingsStore s = new SettingsStore(dir);
        s.setThemeKey("classical");
        s.setMode(SettingsStore.MODE_KIDS);
        s.setFontScale(1.35);
        s.setReduceMotion(true);
        s.setPhonePreview(true);

        SettingsStore re = new SettingsStore(dir);
        assertEquals("classical", re.getThemeKey());
        assertEquals(SettingsStore.MODE_KIDS, re.getMode());
        assertEquals(1.35, re.getFontScale(), 0.0001);
        assertTrue(re.isReduceMotion());
        assertTrue(re.isPhonePreview());
        assertTrue(Files.exists(dir.resolve("settings.json")));
    }

    @Test void corruptFileKeepsOriginalAndStartsClean(@TempDir Path dir) throws IOException {
        Files.writeString(dir.resolve("settings.json"), "{ this is not json");
        SettingsStore s = new SettingsStore(dir);
        assertEquals(SettingsStore.THEME_AUTO, s.getThemeKey());
        assertEquals(SettingsStore.MODE_NORMAL, s.getMode());
        assertNotNull(s.getWarning());
        assertTrue(Files.exists(dir.resolve("settings.invalid")),
                "the corrupt original must be kept for recovery");
    }

    @Test void fontScaleIsClampedToTheDocumentedRange(@TempDir Path dir) {
        SettingsStore s = new SettingsStore(dir);
        s.setFontScale(2.5);
        assertEquals(SettingsStore.FONT_MAX, s.getFontScale(), 0.0001);
        s.setFontScale(0.1);
        assertEquals(SettingsStore.FONT_MIN, s.getFontScale(), 0.0001);
        s.setFontScale(Double.NaN);
        assertEquals(1.0, s.getFontScale(), 0.0001);
    }

    @Test void unknownThemeAndModeFallBack(@TempDir Path dir) {
        SettingsStore s = new SettingsStore(dir);
        s.setThemeKey("neon-zebra");
        assertEquals(SettingsStore.THEME_AUTO, s.getThemeKey());
        s.setMode("warp-speed");
        assertEquals(SettingsStore.MODE_NORMAL, s.getMode());
        s.setMode(null);
        assertEquals(SettingsStore.MODE_NORMAL, s.getMode());
    }

    @Test void easyModeFloorsTheEffectiveFontScale(@TempDir Path dir) {
        SettingsStore s = new SettingsStore(dir);
        s.setFontScale(0.9);
        assertEquals(0.9, s.effectiveFontScale(), 0.0001);

        s.setMode(SettingsStore.MODE_EASY);
        assertEquals(SettingsStore.EASY_FONT_FLOOR, s.effectiveFontScale(), 0.0001,
                "Easy Mode must never let text shrink below its floor");

        s.setFontScale(1.4);
        assertEquals(1.4, s.effectiveFontScale(), 0.0001, "above the floor the slider wins");
    }

    // ------------------------------------------------------------- mode policy

    private static Song song(String id, String licence) {
        Song.Builder b = Song.builder(id, "Track " + id);
        if (licence != null) b.licenseAttribution(licence);
        return b.build();
    }

    @Test void kidsModeAcceptsOnlyVerifiedPublicDomain() {
        assertTrue(SettingsStore.isKidFriendly(
                song("pd", "U.S. Library of Congress — Public Domain (CC0 mark)")));
        assertTrue(SettingsStore.isKidFriendly(
                song("pdm", "Bombay Sisters — Public Domain Mark 1.0 via Internet Archive")));
        assertTrue(SettingsStore.isKidFriendly(song("cc0", "CC0 1.0 Universal")));
        assertFalse(SettingsStore.isKidFriendly(song("ncnd", "CC BY-NC-ND 3.0 via Internet Archive")));
        assertFalse(SettingsStore.isKidFriendly(song("nc", "Brad Sucks — CC BY-NC 4.0")));
        assertFalse(SettingsStore.isKidFriendly(song("by", "Kevin MacLeod — CC BY 3.0")),
                "attribution-only licences are not the PD subset");
        assertFalse(SettingsStore.isKidFriendly(song("none", null)));
        assertFalse(SettingsStore.isKidFriendly(null));
    }

    @Test void filterForListsWhatTheModeAllows() {
        Song pd = song("pd", "Public Domain");
        Song nc = song("nc", "CC BY-NC 4.0");
        List<Song> all = List.of(pd, nc);

        assertEquals(2, SettingsStore.filterFor(SettingsStore.MODE_NORMAL, all, s -> false).size());
        assertEquals(2, SettingsStore.filterFor(SettingsStore.MODE_EASY, all, s -> false).size());
        assertEquals(1, SettingsStore.filterFor(SettingsStore.MODE_KIDS, all, s -> false).size());
        assertEquals("pd",
                SettingsStore.filterFor(SettingsStore.MODE_KIDS, all, s -> false).get(0).getId(),
                "Kids Mode keeps the verified PD track and drops the NC one");
        // Travel: only what the live "already downloaded" predicate admits.
        assertEquals(1, SettingsStore.filterFor(SettingsStore.MODE_TRAVEL, all, s -> s == pd).size());
        assertEquals(0, SettingsStore.filterFor(SettingsStore.MODE_TRAVEL, all, null).size(),
                "no downloaded predicate means nothing is downloadable");
        assertEquals(0, SettingsStore.filterFor(SettingsStore.MODE_KIDS, null, null).size());
    }

    @Test void trackPolicyAndMessageMatchTheMode() {
        assertNull(SettingsStore.trackPolicy(SettingsStore.MODE_NORMAL, s -> false),
                "normal mode must not gate playback");
        assertNull(SettingsStore.trackPolicy(SettingsStore.MODE_EASY, s -> false));
        assertNull(SettingsStore.policyMessage(SettingsStore.MODE_NORMAL));

        var kids = SettingsStore.trackPolicy(SettingsStore.MODE_KIDS, s -> false);
        assertNotNull(kids);
        assertTrue(kids.test(song("pd", "Public Domain Mark 1.0")));
        assertFalse(kids.test(song("nc", "CC BY-NC-ND 3.0")));
        assertTrue(SettingsStore.policyMessage(SettingsStore.MODE_KIDS).contains("Kids Mode"));

        Song downloaded = song("d", "CC BY-NC 4.0");
        var travel = SettingsStore.trackPolicy(SettingsStore.MODE_TRAVEL, s -> s == downloaded);
        assertNotNull(travel);
        assertTrue(travel.test(downloaded));
        assertFalse(travel.test(song("u", "CC BY-NC 4.0")));
        assertTrue(SettingsStore.policyMessage(SettingsStore.MODE_TRAVEL).contains("Travel Mode"));
    }

    @Test void countForMatchesTheFilter() {
        List<Song> all = List.of(song("pd", "Public Domain"), song("nc", "CC BY-NC 4.0"));
        assertEquals(2, SettingsStore.countFor(SettingsStore.MODE_NORMAL, all, s -> false));
        assertEquals(1, SettingsStore.countFor(SettingsStore.MODE_KIDS, all, s -> false));
        assertEquals(1, SettingsStore.countFor(SettingsStore.MODE_TRAVEL, all, s -> s == all.get(0)));
    }

    // ------------------------------------------------------------ Travel gate

    @Test void travelModeRefusesNetworkButKeepsLocalFiles(@TempDir Path dir) throws IOException {
        FileAudioCacheService cache = new FileAudioCacheService(dir.resolve("cache"));
        cache.setOfflineMode(true);

        Song remote = Song.builder("r", "Streaming track")
                .sourceUrl("https://example.invalid/track.mp3")
                .downloadPermitted(true)
                .build();
        IOException ex = assertThrows(IOException.class, () -> cache.resolve(remote));
        assertTrue(ex.getMessage().contains("Travel Mode"),
                "the user must be told why: " + ex.getMessage());

        Path local = dir.resolve("local.mp3");
        Files.write(local, new byte[]{1, 2, 3, 4});
        Song mine = Song.builder("l", "My file").localCachePath(local.toString()).build();
        File resolved = cache.resolve(mine);
        assertTrue(resolved.isFile(), "local files keep working in Travel Mode");

        // Switching back re-enables resolution (no restart needed).
        cache.setOfflineMode(false);
        assertFalse(cache.isOfflineMode());
    }

    // ------------------------------------------------------- track policy gate

    @Test void kidsPolicyBlocksStartWithoutTouchingState() {
        AudioCacheService never = new AudioCacheService() {
            @Override public Optional<File> getCachedFile(Song song) { return Optional.empty(); }
            @Override public Task<File> resolveTask(Song song) {
                throw new AssertionError("a blocked track must never be resolved");
            }
        };
        HistoryService noHistory = (song, position) -> { };
        PlaybackService service = new PlaybackService(never, noHistory);
        service.setTrackPolicy(SettingsStore::isKidFriendly,
                SettingsStore.policyMessage(SettingsStore.MODE_KIDS));

        Song nc = song("nc", "CC BY-NC-ND 3.0 via Internet Archive");
        service.play(nc);

        assertEquals(PlaybackState.EMPTY, service.getState(),
                "a blocked track must not change playback state");
        assertNotNull(service.errorMessageProperty().get());
        assertTrue(service.errorMessageProperty().get().contains("Kids Mode"));

        // An allowed track passes the same gate (resolution is faked to fail
        // loudly after the gate, proving the policy let it through).
        Song pd = song("pd", "Public Domain");
        try {
            service.play(pd);
        } catch (AssertionError expected) {
            assertEquals("a blocked track must never be resolved", expected.getMessage());
            return;
        }
        throw new AssertionError("the PD track should have reached resolution");
    }

    // ------------------------------------------------------------ theme pinning

    @Test void pinnedThemeOverridesSongAndUnpinRestoresDefault() {
        ThemeService.DefaultThemeService themes = new ThemeService.DefaultThemeService();
        ThemeService.ThemeController controller = new ThemeService.ThemeController(themes);

        controller.setPinnedTheme(themes.byKey("classical").orElseThrow());
        assertEquals("classical", controller.getCurrentTheme().getKey());
        assertTrue(controller.getCurrentTheme().getReason().contains("pinned"));

        controller.setPinnedTheme(null);
        assertNull(controller.getPinnedTheme());
        assertEquals("default", controller.getCurrentTheme().getKey(),
                "unpinning returns to the Default atmosphere until the song decides again");
    }

    @Test void themeLookupIsStableAndExplainable() {
        ThemeService.DefaultThemeService themes = new ThemeService.DefaultThemeService();
        assertTrue(themes.byKey("calm").isPresent());
        assertTrue(themes.byKey(" CLASSICAL ").isPresent(), "lookup trims and ignores case");
        assertTrue(themes.byKey("neon-zebra").isEmpty());
        assertTrue(themes.byKey(null).isEmpty());
        // Every non-auto theme key the Settings page offers must resolve.
        for (String key : List.of("default", "calm", "classical", "focus", "happy", "energetic", "pop")) {
            assertTrue(themes.byKey(key).isPresent(), "missing theme: " + key);
            assertTrue(SettingsStore.THEME_KEYS.contains(key));
        }
        assertEquals(8, SettingsStore.THEME_KEYS.size(), "Auto + seven themes = eight swatches");
    }
}
