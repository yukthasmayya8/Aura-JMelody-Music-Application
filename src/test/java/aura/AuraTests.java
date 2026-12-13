package aura;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.util.Optional;
import org.junit.jupiter.api.io.TempDir;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javafx.util.Duration;
import java.util.ArrayList;
import java.util.List;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import org.junit.jupiter.api.*;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import aura.Song.CacheStatus;
import aura.PlaybackService.PlaybackState;
import aura.PlaybackService.FileAudioCacheService;
import aura.PlaybackService.HistoryService;
import aura.ThemeService.Theme;
import aura.ThemeService.DefaultThemeService;
import aura.ThemeService.ThemeController;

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

class FileAudioCacheServiceTest {

    @Test void localCachedFileIsUsedDirectly(@TempDir Path tmp) throws Exception {
        Path f = tmp.resolve("song.wav");
        Files.write(f, new byte[]{1, 2, 3, 4});
        FileAudioCacheService svc = new FileAudioCacheService(tmp.resolve("cache"));
        Song s = Song.builder("a", "Local").localCachePath(f.toString()).build();
        assertEquals(f.toFile(), svc.resolve(s));
        assertEquals(CacheStatus.CACHED, s.getCacheStatus());
        assertTrue(svc.getCachedFile(s).isPresent());
    }

    @Test void remoteWithoutPermissionIsRefused(@TempDir Path tmp) {
        FileAudioCacheService svc = new FileAudioCacheService(tmp.resolve("cache"));
        Song s = Song.builder("b", "Remote")
                .sourceUrl("https://example.invalid/track.mp3")
                .downloadPermitted(false).build();
        IOException ex = assertThrows(IOException.class, () -> svc.resolve(s));
        assertTrue(ex.getMessage().contains("cannot be downloaded"), ex.getMessage());
        assertEquals(CacheStatus.NOT_PERMITTED, s.getCacheStatus());
    }

    @Test void missingFileWithNoSourceFailsWithReadableMessage(@TempDir Path tmp) {
        FileAudioCacheService svc = new FileAudioCacheService(tmp.resolve("cache"));
        Song s = Song.builder("c", "Missing").localCachePath(tmp.resolve("nope.wav").toString()).build();
        IOException ex = assertThrows(IOException.class, () -> svc.resolve(s));
        assertTrue(ex.getMessage().toLowerCase().contains("not found"), ex.getMessage());
    }

    @Test void nullSongFails(@TempDir Path tmp) {
        FileAudioCacheService svc = new FileAudioCacheService(tmp);
        assertThrows(IOException.class, () -> svc.resolve(null));
    }
}

class PlaybackServiceClampTest {

    @Test void volumeClampedToUnitRange() {
        assertEquals(0.0, PlaybackService.clampVolume(-0.5));
        assertEquals(1.0, PlaybackService.clampVolume(1.7));
        assertEquals(0.4, PlaybackService.clampVolume(0.4));
        assertEquals(0.0, PlaybackService.clampVolume(Double.NaN));
    }

    @Test void seekClampedToDuration() {
        Duration total = Duration.seconds(60);
        assertEquals(Duration.ZERO, PlaybackService.clampSeek(Duration.seconds(-5), total));
        assertEquals(Duration.seconds(30), PlaybackService.clampSeek(Duration.seconds(30), total));
        assertEquals(total, PlaybackService.clampSeek(Duration.seconds(999), total));
        assertEquals(Duration.ZERO, PlaybackService.clampSeek(null, total));
        assertEquals(Duration.ZERO, PlaybackService.clampSeek(Duration.seconds(5), Duration.ZERO));
        assertEquals(Duration.ZERO, PlaybackService.clampSeek(Duration.seconds(5), Duration.UNKNOWN));
    }
}

class SongAndDemoTest {

    @Test void moodsAreDefensivelyCopiedAndNeverNull() {
        List<String> moods = new ArrayList<>(List.of("Calm"));
        Song s = Song.builder("1", "T").moods(moods).build();
        moods.add("Happy");
        assertEquals(List.of("Calm"), s.getMoods());
        assertThrows(UnsupportedOperationException.class, () -> s.getMoods().add("X"));
        assertEquals(List.of(), Song.builder("2", "U").build().getMoods());
        assertEquals(List.of(), Song.builder("3", "V").moods(null).build().getMoods());
    }

    @Test void equalityById() {
        assertEquals(Song.builder("same", "A").build(), Song.builder("same", "B").build());
        assertNotEquals(Song.builder("a", "A").build(), Song.builder("b", "A").build());
    }

    @Test void demoWavsAreGeneratedAndNonTrivial(@TempDir Path tmp) throws Exception {
        Path dir = tmp.resolve("demo");
        List<Path> files = PlayerView.DemoAudioGenerator.generateAll(dir);
        assertEquals(9, files.size());
        for (Path f : files) {
            assertTrue(Files.isRegularFile(f), f.toString());
            // 22050 Hz * 2 bytes/sample * ~8s minimum -> comfortably above header-only
            assertTrue(Files.size(f) > 200_000, f + " size=" + Files.size(f));
            byte[] head = Files.readAllBytes(f);
            assertEquals('R', (char) head[0]);
            assertEquals('W', (char) head[8]);
        }
        // Idempotent: second call reuses the same files.
        assertEquals(files, PlayerView.DemoAudioGenerator.generateAll(dir));
    }

    @Test void demoCatalogCoversThemesAndPointsAtFiles(@TempDir Path tmp) throws Exception {
        PlayerView.DemoAudioGenerator.generateAll(tmp);
        List<Song> songs = PlayerView.DemoCatalog.songs(tmp);
        assertEquals(9, songs.size());
        assertEquals("calm", songs.get(0).getThemeKey());
        assertEquals("energetic", songs.get(1).getThemeKey());
        assertEquals("focus", songs.get(2).getThemeKey());
        assertEquals("happy", songs.get(3).getThemeKey());
        assertEquals("calm", songs.get(4).getThemeKey());
        assertEquals("classical", songs.get(5).getThemeKey());
        assertEquals("focus", songs.get(6).getThemeKey());
        assertEquals("happy", songs.get(7).getThemeKey());
        assertEquals("energetic", songs.get(8).getThemeKey());
        for (Song s : songs) assertTrue(Files.isRegularFile(Path.of(s.getLocalCachePath())), s.getTitle());
    }
}

/**
 * Real-MediaPlayer lifecycle test (desktop display required — its absence aborts,
 * never silently passes). Drives the actual engine: play → pause → resume → seek →
 * stop, asserting published state, real duration, single history record, and that
 * the theme follows PLAYING / retains on PAUSE / resets to Default on STOP.
 */
class PlaybackIntegrationTest {

    @BeforeAll
    static void startToolkit() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException alreadyStarted) {
            latch.countDown();
        }
        boolean ok = latch.await(10, TimeUnit.SECONDS);
        Assumptions.assumeTrue(ok, "JavaFX toolkit unavailable in this environment");
    }

    @AfterAll
    static void stopToolkit() {
        // Intentionally not exiting the platform: surefire reuses the JVM per module;
        // the forked test VM terminates after the suite anyway.
    }

    private void onFx(Runnable r) throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        Platform.runLater(() -> { try { r.run(); } finally { done.countDown(); } });
        assertTrue(done.await(5, TimeUnit.SECONDS), "FX action timed out");
    }

    private void awaitState(PlaybackService svc, PlaybackState target, long timeoutSec) throws Exception {
        if (svc.getState() == target) return;
        CountDownLatch latch = new CountDownLatch(1);
        ChangeListener<PlaybackState> listener = (obs, o, n) -> { if (n == target) latch.countDown(); };
        svc.stateProperty().addListener(listener);
        try {
            boolean ok = latch.await(timeoutSec, TimeUnit.SECONDS);
            assertTrue(ok, "Timed out waiting for " + target + " (actual: " + svc.getState()
                    + ", error: " + svc.errorMessageProperty().get() + ")");
        } finally {
            svc.stateProperty().removeListener(listener);
        }
    }

    @Test
    void realPlaybackLifecycleAndTheme() throws Exception {
        // NOT @TempDir: JavaFX MediaPlayer holds a native lock on the WAV on Windows
        // briefly after dispose(), so JUnit's auto-delete fails spuriously (verified).
        // The OS temp cleaner reclaims this directory later.
        Path tmp = Files.createTempDirectory("aura-it-");
        PlayerView.DemoAudioGenerator.generateAll(tmp.resolve("audio"));
        Song song = PlayerView.DemoCatalog.songs(tmp.resolve("audio")).get(0); // Midnight Calm, themeKey=calm, 16s

        List<String> started = Collections.synchronizedList(new ArrayList<>());
        HistoryService history = (s, position) -> started.add(s.getId() + "@" + position);
        PlaybackService svc = new PlaybackService(new FileAudioCacheService(tmp.resolve("cache")), history);
        ThemeController themes = new ThemeController(new DefaultThemeService(), svc);
        assertEquals("default", themes.getCurrentTheme().getKey(), "launch theme must be Default");

        try {
            onFx(() -> svc.play(song));
            awaitState(svc, PlaybackState.PLAYING, 15);

            Duration d = svc.durationProperty().get();
            assertTrue(d.toSeconds() > 15 && d.toSeconds() < 17, "real duration expected ~16s, got " + d);
            assertEquals(1, started.size(), "history recorded exactly once on actual start");
            assertEquals("calm", themes.getCurrentTheme().getKey(), "PLAYING applies calm theme");

            onFx(svc::pause);
            awaitState(svc, PlaybackState.PAUSED, 5);
            assertEquals("calm", themes.getCurrentTheme().getKey(), "PAUSED retains theme");

            onFx(svc::resume);
            awaitState(svc, PlaybackState.PLAYING, 5);
            assertEquals(1, started.size(), "resume must not duplicate history");

            onFx(() -> svc.seek(Duration.seconds(5)));
            Thread.sleep(600);
            AtomicReference<Duration> pos = new AtomicReference<>();
            onFx(() -> pos.set(svc.currentTimeProperty().get()));
            assertTrue(pos.get().toSeconds() >= 4.0, "seek to 5s expected, position=" + pos.get());

            onFx(svc::stop);
            awaitState(svc, PlaybackState.STOPPED, 5);
            assertEquals("default", themes.getCurrentTheme().getKey(), "STOPPED resets to Default");
        } finally {
            onFx(svc::dispose);
            themes.detach();
        }
    }

    @Test
    void queueAutoAdvancesOnCompletion() throws Exception {
        Path tmp = Files.createTempDirectory("aura-it-queue-");
        PlayerView.DemoAudioGenerator.generateAll(tmp.resolve("audio"));
        List<Song> all = PlayerView.DemoCatalog.songs(tmp.resolve("audio"));
        Song first = all.stream().filter(s -> s.getId().equals("demo-energetic-09")).findFirst().orElseThrow();
        Song second = all.stream().filter(s -> s.getId().equals("demo-happy-08")).findFirst().orElseThrow();
        PlaybackService svc = new PlaybackService(new FileAudioCacheService(tmp.resolve("cache")), (s, p) -> { });
        try {
            onFx(() -> svc.playQueue(List.of(first, second), 0));
            awaitState(svc, PlaybackState.PLAYING, 15);
            assertEquals(first, svc.getCurrentSong());
            CountDownLatch advanced = new CountDownLatch(1);
            ChangeListener<Song> listener = (obs, o, n) -> { if (second.equals(n)) advanced.countDown(); };
            svc.currentSongProperty().addListener(listener);
            try {
                boolean ok = advanced.await(25, TimeUnit.SECONDS);
                assertTrue(ok, "queue did not advance after first track completed (current=" + svc.getCurrentSong() + ")");
            } finally {
                svc.currentSongProperty().removeListener(listener);
            }
            assertEquals(second, svc.getCurrentSong());
            assertEquals(1, svc.getQueueIndex());
            assertEquals(2, svc.getQueueSize());
            awaitState(svc, PlaybackState.PLAYING, 10);
        } finally {
            onFx(svc::dispose);
        }
    }
}

class MoodJourneyTest {

    private final List<Song> catalogue = PlayerView.DemoCatalog.songs(Path.of("audio", "demo"));

    @Test void journeyMovesFromStartToTargetMood() {
        var journey = MoodJourneyView.buildJourney(catalogue, "Calm", "Energetic", 6);
        assertEquals(6, journey.size());
        assertEquals("calm", journey.get(0).song().getThemeKey());
        assertEquals("energetic", journey.get(5).song().getThemeKey());
        assertTrue(journey.get(0).reason().contains("Step 1 of 6"), journey.get(0).reason());
        assertTrue(journey.get(0).reason().contains("energy rising"), journey.get(0).reason());
        for (var item : journey) {
            assertFalse(item.reason().isBlank());
            assertNotNull(item.song());
        }
    }

    @Test void journeyReverseDirectionEasesEnergy() {
        var journey = MoodJourneyView.buildJourney(catalogue, "Energetic", "Calm", 6);
        assertEquals("energetic", journey.get(0).song().getThemeKey());
        assertEquals("calm", journey.get(5).song().getThemeKey());
        assertTrue(journey.get(0).reason().contains("energy easing"), journey.get(0).reason());
    }

    @Test void sameMoodJourneyStaysSteady() {
        var journey = MoodJourneyView.buildJourney(catalogue, "Happy", "Happy", 4);
        assertEquals(4, journey.size());
        for (var item : journey) {
            assertEquals("happy", item.song().getThemeKey());
            assertTrue(item.reason().contains("Staying with Happy"), item.reason());
        }
    }

    @Test void emptyCatalogueGivesEmptyJourney() {
        assertTrue(MoodJourneyView.buildJourney(List.of(), "Calm", "Happy", 6).isEmpty());
        assertTrue(MoodJourneyView.buildJourney(catalogue, "Calm", "Happy", 0).isEmpty());
    }
}
