package aura.playback;

import aura.demo.DemoAudioGenerator;
import aura.demo.DemoCatalog;
import aura.shared.Song;
import aura.theme.DefaultThemeService;
import aura.theme.ThemeController;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.util.Duration;
import org.junit.jupiter.api.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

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
        DemoAudioGenerator.generateAll(tmp.resolve("audio"));
        Song song = DemoCatalog.songs(tmp.resolve("audio")).get(0); // Midnight Calm, themeKey=calm, 16s

        InMemoryHistoryService history = new InMemoryHistoryService();
        PlaybackService svc = new PlaybackService(new FileAudioCacheService(tmp.resolve("cache")), history);
        ThemeController themes = new ThemeController(new DefaultThemeService(), svc);
        assertEquals("default", themes.getCurrentTheme().getKey(), "launch theme must be Default");

        try {
            onFx(() -> svc.play(song));
            awaitState(svc, PlaybackState.PLAYING, 15);

            Duration d = svc.durationProperty().get();
            assertTrue(d.toSeconds() > 15 && d.toSeconds() < 17, "real duration expected ~16s, got " + d);
            assertEquals(1, history.getEntries().size(), "history recorded exactly once on actual start");
            assertEquals("calm", themes.getCurrentTheme().getKey(), "PLAYING applies calm theme");

            onFx(svc::pause);
            awaitState(svc, PlaybackState.PAUSED, 5);
            assertEquals("calm", themes.getCurrentTheme().getKey(), "PAUSED retains theme");

            onFx(svc::resume);
            awaitState(svc, PlaybackState.PLAYING, 5);
            assertEquals(1, history.getEntries().size(), "resume must not duplicate history");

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
}
