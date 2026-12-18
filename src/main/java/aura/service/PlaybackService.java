package aura.service;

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
import aura.model.Song.CacheStatus;

/**
 * The single shared playback engine for AURA. Every screen must observe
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
    private final ObjectProperty<float[]> spectrum = new SimpleObjectProperty<>(null);

    private MediaPlayer mediaPlayer;
    private Object playToken = new Object();
    private boolean historyRecorded;
    private java.util.List<Song> playQueue = java.util.List.of();
    private int queueIndex = -1;
    private final javafx.beans.property.IntegerProperty queueIndexProp = new javafx.beans.property.SimpleIntegerProperty(-1);
    private final javafx.beans.property.IntegerProperty queueSizeProp = new javafx.beans.property.SimpleIntegerProperty(0);

    private void publishQueueState() {
        queueIndexProp.set(queueIndex);
        queueSizeProp.set(playQueue.size());
    }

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
        playQueue = java.util.List.of();
        queueIndex = -1;
        publishQueueState();
        startTrack(song, false);
    }

    /** Play a queue in order, advancing automatically when a track completes. */
    public void playQueue(java.util.List<Song> songs, int startIndex) {
        if (songs == null || songs.isEmpty()) {
            fail("No tracks to play. Generate a journey first.");
            return;
        }
        playQueue = java.util.List.copyOf(songs);
        queueIndex = Math.max(0, Math.min(startIndex, playQueue.size() - 1));
        publishQueueState();
        startTrack(playQueue.get(queueIndex), true);
    }

    private void startTrack(Song song, boolean forceReload) {
        if (song == null) {
            fail("No track selected. Choose a song, then press Play.");
            return;
        }
        PlaybackState s = state.get();
        boolean sameSong = song.equals(currentSong.get());
        if (!forceReload && sameSong) {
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
        playQueue = java.util.List.of();
        queueIndex = -1;
        publishQueueState();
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
        playQueue = java.util.List.of();
        queueIndex = -1;
        publishQueueState();
        spectrum.set(null);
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
    /** Latest audio spectrum magnitudes (Live Aura visualizer), or null when idle. */
    public ObjectProperty<float[]> spectrumProperty() { return spectrum; }
    /** Current queue position (-1 when not playing a queue); for the journey indicator. */
    public javafx.beans.property.IntegerProperty queueIndexProperty() { return queueIndexProp; }
    public javafx.beans.property.IntegerProperty queueSizeProperty() { return queueSizeProp; }
    public int getQueueIndex() { return queueIndex; }
    public int getQueueSize() { return playQueue.size(); }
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
        mp.setAudioSpectrumNumBands(32);
        mp.setAudioSpectrumInterval(0.05);
        mp.setAudioSpectrumListener((timestamp, numBands, magnitudes, phases) -> {
            if (token != playToken || mediaPlayer != mp) return;
            float[] copy = magnitudes == null ? null : magnitudes.clone();
            Platform.runLater(() -> { if (token == playToken) spectrum.set(copy); });
        });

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
            if (queueIndex >= 0 && queueIndex + 1 < playQueue.size()) {
                queueIndex++;
                publishQueueState();
                startTrack(playQueue.get(queueIndex), true);
                return;
            }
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

    public static double clampVolume(double v) {
        if (Double.isNaN(v)) return 0.0;
        return Math.max(0.0, Math.min(1.0, v));
    }

    public static Duration clampSeek(Duration position, Duration total) {
        if (position == null || total == null
                || total.equals(Duration.UNKNOWN) || total.lessThanOrEqualTo(Duration.ZERO)) {
            return Duration.ZERO;
        }
        if (position.lessThan(Duration.ZERO)) return Duration.ZERO;
        if (position.greaterThan(total)) return total;
        return position;
    }

/**
 * Observable playback states, published by the single shared PlaybackService.
 * Theme rule (docs): only PLAYING applies a track theme; PAUSED retains it;
 * STOPPED/COMPLETED/ERROR/EMPTY restore the Default theme.
 */
public enum PlaybackState {
    EMPTY,
    PREPARING,
    READY,
    PLAYING,
    PAUSED,
    STOPPED,
    COMPLETED,
    ERROR
}

/**
 * Shared cache-first audio resolution. Implementations must never download a
 * track unless the Song permits it, and the returned Task runs off the FX thread.
 */
public interface AudioCacheService {

    /** Already-available local file for this song, if any (no download). */
    Optional<File> getCachedFile(Song song);

    /** Async resolution: local hit, file: URL, or permitted http(s) download. */
    Task<File> resolveTask(Song song);
}

/**
 * File-system AudioCacheService.
 *
 * <p>Resolution order: (1) Song.localCachePath if it is a non-empty file;
 * (2) Song.sourceUrl as file: URI / plain existing path; (3) http(s) download
 * into the cache directory — ONLY when {@code song.isDownloadPermitted()}.
 * Downloaded/cached files are validated (exists, length &gt; 0) before use.
 * {@link #resolve(Song)} is blocking: call it off the JavaFX thread (the Task does).
 */
public static class FileAudioCacheService implements AudioCacheService {

    private final Path cacheDir;

    public FileAudioCacheService() {
        this(Path.of(System.getProperty("user.home"), ".aura", "cache"));
    }

    public FileAudioCacheService(Path cacheDir) {
        this.cacheDir = cacheDir;
    }

    public Path getCacheDir() { return cacheDir; }

    @Override
    public Optional<File> getCachedFile(Song song) {
        if (song == null) return Optional.empty();
        Optional<File> f = localFileOf(song);
        return f.filter(x -> x.isFile() && x.length() > 0);
    }

    @Override
    public Task<File> resolveTask(Song song) {
        return new Task<>() {
            @Override protected File call() throws Exception {
                return resolve(song);
            }
        };
    }

    /** Blocking resolution. Throws IOException with a user-readable reason on failure. */
    public File resolve(Song song) throws IOException {
        if (song == null) throw new IOException("No track selected.");

        Optional<File> local = getCachedFile(song);
        if (local.isPresent()) {
            song.setCacheStatus(CacheStatus.CACHED);
            return local.get();
        }
        // localCachePath was named but missing/empty: fall through to sourceUrl only if present.
        String url = song.getSourceUrl() == null ? "" : song.getSourceUrl().strip();
        if (url.isEmpty()) {
            song.setCacheStatus(CacheStatus.FAILED);
            throw new IOException("Audio file not found for “" + song.getTitle()
                    + "”. It has not been cached yet — download it from the library or open a local file.");
        }
        String lower = url.toLowerCase(Locale.ROOT);
        if (lower.startsWith("file:")) {
            File f = new File(URI.create(url));
            if (f.isFile() && f.length() > 0) { song.setCacheStatus(CacheStatus.CACHED); return f; }
            song.setCacheStatus(CacheStatus.FAILED);
            throw new IOException("Local audio file is missing or empty: " + f.getPath());
        }
        if (!(lower.startsWith("http://") || lower.startsWith("https://"))) {
            File f = new File(url);
            if (f.isFile() && f.length() > 0) { song.setCacheStatus(CacheStatus.CACHED); return f; }
            song.setCacheStatus(CacheStatus.FAILED);
            throw new IOException("Unsupported or missing audio source for “" + song.getTitle() + "”.");
        }
        if (!song.isDownloadPermitted()) {
            song.setCacheStatus(CacheStatus.NOT_PERMITTED);
            throw new IOException("“" + song.getTitle() + "” cannot be downloaded (licence/availability). "
                    + "Supply a local cached file to play it.");
        }
        // Permitted remote download into cache.
        song.setCacheStatus(CacheStatus.CACHING);
        try {
            Files.createDirectories(cacheDir);
            Path target = cacheDir.resolve(cacheFileName(song, url));
            if (Files.isRegularFile(target) && Files.size(target) > 0) {
                song.setCacheStatus(CacheStatus.CACHED);
                return target.toFile();
            }
            download(url, target);
            if (!Files.isRegularFile(target) || Files.size(target) == 0) {
                Files.deleteIfExists(target);
                throw new IOException("Downloaded audio was empty for “" + song.getTitle() + "”.");
            }
            song.setCacheStatus(CacheStatus.CACHED);
            return target.toFile();
        } catch (IOException e) {
            song.setCacheStatus(CacheStatus.FAILED);
            throw e;
        }
    }

    private void download(String url, Path target) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(10_000);
        conn.setReadTimeout(20_000);
        conn.setInstanceFollowRedirects(true);
        conn.setRequestProperty("User-Agent", "AURA-JavaFX-Player/1.0");
        int code = conn.getResponseCode();
        if (code < 200 || code >= 300) {
            conn.disconnect();
            throw new IOException("Download failed (HTTP " + code + ") for " + url);
        }
        try (InputStream in = conn.getInputStream()) {
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            conn.disconnect();
        }
    }

    private Optional<File> localFileOf(Song song) {
        if (!song.hasLocalFile()) return Optional.empty();
        return Optional.of(new File(song.getLocalCachePath()));
    }

    static String cacheFileName(Song song, String url) {
        String raw = song.getSourceFileName();
        if (raw == null || raw.isBlank()) {
            String path = "";
            try { path = URI.create(url).getPath(); } catch (Exception ignored) { /* fall through */ }
            int slash = path.lastIndexOf('/');
            raw = slash >= 0 ? path.substring(slash + 1) : "track";
        }
        String id = song.getId() == null ? "track" : song.getId();
        return sanitize(id) + "-" + sanitize(raw.isBlank() ? "track" : raw);
    }

    static String sanitize(String s) {
        return s.replaceAll("[^A-Za-z0-9._-]", "_");
    }
}

/**
 * Shared history hook. The playback engine calls this ONLY after JavaFX confirms
 * actual playback started (MediaPlayer onPlaying), at most once per play session.
 */
public interface HistoryService {
    void recordStartedPlayback(Song song, Duration position);
}




}
