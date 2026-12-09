package aura.playback;

import aura.shared.Song;
import javafx.application.Platform;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.concurrent.Task;
import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;
import javafx.util.Duration;

import java.io.File;
import java.util.Objects;

/**
 * The single shared playback engine for AURA (Member 1). Every screen must observe
 * this one instance — never create a second MediaPlayer/service elsewhere.
 *
 * <p>Threading: public operations are called from the JavaFX Application Thread
 * (UI actions). Cache/file/network work runs on a daemon worker thread; all
 * property updates and MediaPlayer callback handling happen on the FX thread.
 *
 * <p>Stale-callback safety: every play/stop/dispose installs a fresh generation
 * token. Async callbacks (cache task, Media/MediaPlayer events) capture their
 * token and do nothing unless it is still the current token AND their player is
 * still {@link #mediaPlayer}. Rapid track switching therefore cannot let the old
 * track drive the new track's UI, and two tracks can never play together (the old
 * player is stopped+disposed before a new one is created).
 */
public class PlaybackService {

    private final AudioCacheService cacheService;
    private final HistoryService historyService;

    private final ObjectProperty<Song> currentSong = new SimpleObjectProperty<>(null);
    private final ObjectProperty<PlaybackState> state = new SimpleObjectProperty<>(PlaybackState.EMPTY);
    private final ObjectProperty<Duration> duration = new SimpleObjectProperty<>(Duration.ZERO);
    private final ObjectProperty<Duration> currentTime = new SimpleObjectProperty<>(Duration.ZERO);
    private final ObjectProperty<String> errorMessage = new SimpleObjectProperty<>(null);
    private final DoubleProperty volume = new SimpleDoubleProperty(0.8);

    private MediaPlayer mediaPlayer;
    private Object playToken = new Object();
    private boolean historyRecorded;

    public PlaybackService(AudioCacheService cacheService, HistoryService historyService) {
        this.cacheService = Objects.requireNonNull(cacheService, "cacheService");
        this.historyService = Objects.requireNonNull(historyService, "historyService");
        volume.addListener((obs, o, n) -> {
            MediaPlayer mp = mediaPlayer;
            if (mp != null) mp.setVolume(clampVolume(n.doubleValue()));
        });
    }

    // ------------------------------------------------------------------ API

    /**
     * Load (cache-first), prepare and play {@code song}.
     * Idempotent guards: same song while PREPARING/PLAYING is ignored; PAUSED resumes;
     * STOPPED/COMPLETED/ERROR for the same song reloads/restarts from the beginning.
     */
    public void play(Song song) {
        if (song == null) {
            fail("No track selected. Choose a song, then press Play.");
            return;
        }
        PlaybackState s = state.get();
        boolean sameSong = song.equals(currentSong.get());
        if (sameSong) {
            if (s == PlaybackState.PREPARING || s == PlaybackState.PLAYING) return; // duplicate Play
            if (s == PlaybackState.PAUSED) { resume(); return; }
            if (s == PlaybackState.READY && mediaPlayer != null) { mediaPlayer.play(); return; }
            // STOPPED / COMPLETED / ERROR / EMPTY: fall through and (re)load from the start.
        }

        Object token = new Object();
        playToken = token;
        disposePlayer();

        currentSong.set(song);
        duration.set(Duration.ZERO);
        currentTime.set(Duration.ZERO);
        errorMessage.set(null);
        historyRecorded = false;
        state.set(PlaybackState.PREPARING);

        Task<File> task = cacheService.resolveTask(song);
        task.setOnSucceeded(ev -> {
            if (token != playToken) return; // superseded or stopped while preparing
            File file = task.getValue();
            if (file == null || !file.isFile() || file.length() == 0) {
                fail("Audio file is missing or empty for “" + song.getTitle() + "”.");
                return;
            }
            Platform.runLater(() -> {
                if (token != playToken) return;
                startPlayer(song, file, token);
            });
        });
        task.setOnFailed(ev -> {
            if (token != playToken) return;
            Throwable ex = task.getException();
            String msg = ex != null && ex.getMessage() != null ? ex.getMessage()
                    : "Could not prepare “" + song.getTitle() + "” for playback.";
            fail(msg);
        });
        Thread t = new Thread(task, "aura-audio-prepare");
        t.setDaemon(true);
        t.start();
    }

    public void pause() {
        MediaPlayer mp = mediaPlayer;
        if (mp != null && state.get() == PlaybackState.PLAYING) {
            mp.pause(); // onPaused publishes PAUSED; position is preserved by MediaPlayer
        }
    }

    public void resume() {
        MediaPlayer mp = mediaPlayer;
        if (mp == null) return;
        if (state.get() == PlaybackState.PAUSED) {
            mp.play(); // onPlaying publishes PLAYING (history already recorded this session)
        } else if (state.get() == PlaybackState.COMPLETED) {
            mp.seek(Duration.ZERO);
            mp.play();
        }
    }

    /** Stop: invalidate pending preparation, dispose the player, reset position, publish STOPPED. */
    public void stop() {
        playToken = new Object(); // stale cache/media callbacks now no-op
        disposePlayer();
        currentTime.set(Duration.ZERO);
        errorMessage.set(null);
        state.set(currentSong.get() == null ? PlaybackState.EMPTY : PlaybackState.STOPPED);
    }

    /** Seek only when a ready media with known duration exists. Clamped to [0, duration]. */
    public void seek(Duration position) {
        MediaPlayer mp = mediaPlayer;
        Duration d = duration.get();
        if (mp == null || d == null || d.equals(Duration.UNKNOWN) || d.lessThanOrEqualTo(Duration.ZERO)) return;
        if (position == null) return;
        Duration clamped = clampSeek(position, d);
        mp.seek(clamped);
        currentTime.set(clamped);
    }

    public void setVolume(double v) {
        volume.set(clampVolume(v));
    }

    /** Release all media resources. Call on application close. */
    public void dispose() {
        playToken = new Object();
        disposePlayer();
        currentSong.set(null);
        duration.set(Duration.ZERO);
        currentTime.set(Duration.ZERO);
        errorMessage.set(null);
        state.set(PlaybackState.EMPTY);
    }

    // ------------------------------------------------------------- properties

    public ObjectProperty<Song> currentSongProperty() { return currentSong; }
    public ObjectProperty<PlaybackState> stateProperty() { return state; }
    public ObjectProperty<Duration> durationProperty() { return duration; }
    public ObjectProperty<Duration> currentTimeProperty() { return currentTime; }
    public ObjectProperty<String> errorMessageProperty() { return errorMessage; }
    public DoubleProperty volumeProperty() { return volume; }
    public Song getCurrentSong() { return currentSong.get(); }
    public PlaybackState getState() { return state.get(); }
    public double getVolume() { return volume.get(); }

    // --------------------------------------------------------------- internals

    private void startPlayer(Song song, File file, Object token) {
        Media media;
        try {
            media = new Media(file.toURI().toString());
        } catch (RuntimeException e) {
            fail("“" + song.getTitle() + "” could not be opened as audio. The file may be corrupt or in an unsupported format.");
            return;
        }
        MediaPlayer mp = new MediaPlayer(media);
        mediaPlayer = mp;
        mp.setVolume(clampVolume(volume.get()));

        media.errorProperty().addListener((obs, o, n) -> {
            if (token != playToken || mediaPlayer != mp) return;
            String detail = n != null && n.getMessage() != null ? n.getMessage() : null;
            fail("“" + song.getTitle() + "” could not be prepared"
                    + (detail == null ? "." : ": " + detail)
                    + " The file may be corrupt or in an unsupported format.");
        });
        mp.errorProperty().addListener((obs, o, n) -> {
            if (token != playToken || mediaPlayer != mp) return;
            if (n != null) fail("Playback failed for “" + song.getTitle() + "”. Please choose another track.");
        });
        mp.setOnReady(() -> {
            if (token != playToken || mediaPlayer != mp) return;
            Duration d = media.getDuration();
            if (d != null && !d.equals(Duration.UNKNOWN)) duration.set(d);
            state.set(PlaybackState.READY);
            mp.play(); // onPlaying will publish PLAYING + record history exactly once
        });
        mp.setOnPlaying(() -> {
            if (token != playToken || mediaPlayer != mp) return;
            if (!historyRecorded) {
                historyRecorded = true;
                historyService.recordStartedPlayback(song, mp.getCurrentTime());
            }
            errorMessage.set(null);
            state.set(PlaybackState.PLAYING);
        });
        mp.setOnPaused(() -> {
            if (token != playToken || mediaPlayer != mp) return;
            state.set(PlaybackState.PAUSED);
        });
        mp.setOnStopped(() -> {
            if (token != playToken || mediaPlayer != mp) return;
            currentTime.set(Duration.ZERO);
            state.set(PlaybackState.STOPPED);
        });
        mp.setOnEndOfMedia(() -> {
            if (token != playToken || mediaPlayer != mp) return;
            Duration d = duration.get();
            if (d != null && !d.equals(Duration.UNKNOWN)) currentTime.set(d);
            state.set(PlaybackState.COMPLETED);
        });
        mp.currentTimeProperty().addListener((obs, o, n) -> {
            if (token != playToken || mediaPlayer != mp) return;
            currentTime.set(n);
        });
    }

    private void disposePlayer() {
        MediaPlayer mp = mediaPlayer;
        mediaPlayer = null;
        if (mp != null) {
            try { mp.stop(); } catch (RuntimeException ignored) { /* already disposed */ }
            mp.dispose();
        }
    }

    private void fail(String message) {
        errorMessage.set(message);
        state.set(PlaybackState.ERROR);
    }

    static double clampVolume(double v) {
        if (Double.isNaN(v)) return 0.0;
        return Math.max(0.0, Math.min(1.0, v));
    }

    static Duration clampSeek(Duration position, Duration total) {
        if (position == null || total == null
                || total.equals(Duration.UNKNOWN) || total.lessThanOrEqualTo(Duration.ZERO)) {
            return Duration.ZERO;
        }
        if (position.lessThan(Duration.ZERO)) return Duration.ZERO;
        if (position.greaterThan(total)) return total;
        return position;
    }
}
