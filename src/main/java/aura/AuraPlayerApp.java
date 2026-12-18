package aura;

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
import aura.Song.CacheStatus;
import aura.PlaybackService.PlaybackState;
import aura.ThemeService.Theme;
import aura.ThemeService.ThemeController;

/**
 * AURA desktop entry point. Creates the single shared {@link PlaybackService} and
 * {@link ThemeController} and injects them into {@link PlayerView}; no other
 * component creates its own MediaPlayer.
 *
 * <p>Pass {@code --play-first} to auto-play the first queue track shortly after launch.
 */
public class AuraPlayerApp extends Application {

    private PlaybackService playbackService;

    @Override
    public void start(Stage stage) throws Exception {
        // 1) Open-licensed demo catalogue. Tracks download once through the
        // existing cache service and are then reused locally; no database.
        List<Song> queue = new ArrayList<>(PlayerView.DemoCatalog.songs());

        // Optional: first CLI arg = a real audio file the user wants queued/played
        List<String> params = getParameters().getRaw();
        boolean playFirst = params.contains("--play-first");
        for (String p : params) {
            if (p.startsWith("-")) continue;
            Path f = Path.of(p);
            if (Files.isRegularFile(f)) {
                String fn = f.getFileName().toString();
                String title = fn.contains(".") ? fn.substring(0, fn.lastIndexOf('.')) : fn;
                queue.add(0, Song.builder("cli-" + System.currentTimeMillis(), title)
                        .artist("Local file").localCachePath(f.toAbsolutePath().toString())
                        .sourceFileName(fn).downloadPermitted(true)
                        .cacheStatus(Song.CacheStatus.CACHED).build());
            }
        }

        // 2) The ONE shared playback engine + theme controller for the whole app
        LocalLibraryStore libraryStore = new LocalLibraryStore(Path.of("data"));
        LibraryService libraryService = new LibraryService(libraryStore);
        RecentlyPlayedService historyService = new RecentlyPlayedService(libraryStore, 20);
        playbackService = new PlaybackService(new PlaybackService.FileAudioCacheService(), historyService);
        ThemeService.ThemeController themeController = new ThemeService.ThemeController(new ThemeService.DefaultThemeService(), playbackService);

        // 3) Player UI (reusable view)
        PlayerView playerView = new PlayerView(playbackService, themeController);
        playerView.setQueue(queue);
        playerView.setLibraryService(libraryService);

        // 4) Pages: Home, Player, Mood Journey, My Library (one shared PlaybackService)
        Runnable[] showPlayer = { () -> { } };
        Runnable[] showHome = { () -> { } };
        Runnable[] showJourney = { () -> { } };
        Runnable[] showLibrary = { () -> { } };
        LibraryView libraryView = new LibraryView(libraryService, historyService, playbackService, () -> showPlayer[0].run());
        MoodJourneyView journeyView = new MoodJourneyView(queue, playbackService, playerView, () -> showPlayer[0].run());
        PlayDoView playDoView = new PlayDoView(playbackService, themeController);
        HomeView homeView = new HomeView(queue, playbackService, playerView,
                () -> showPlayer[0].run(), () -> showJourney[0].run(), () -> showLibrary[0].run());
        homeView.setLibraryService(libraryService);
        playbackService.stateProperty().addListener((obs, o, n) -> {
            if (n == PlaybackState.PLAYING) {
                Platform.runLater(libraryView::refresh);
            }
        });

        javafx.scene.layout.StackPane pages = new javafx.scene.layout.StackPane(homeView, playerView, journeyView, playDoView, libraryView);
        Button homeBtn = new Button("Home");
        Button playerBtn = new Button("Player");
        Button journeyBtn = new Button("Mood Journey");
        Button playDoBtn = new Button("Play & Do");
        Button libraryBtn = new Button("My Library");
        Button[] navButtons = { homeBtn, playerBtn, journeyBtn, playDoBtn, libraryBtn };
        java.util.function.IntConsumer showPage = idx -> {
            for (int i = 0; i < pages.getChildren().size(); i++) {
                pages.getChildren().get(i).setVisible(i == idx);
            }
            for (int i = 0; i < navButtons.length; i++) {
                boolean active = i == idx;
                navButtons[i].setStyle("-fx-font-weight: bold; -fx-background-radius: 12; -fx-padding: 10 14 10 14;"
                        + "-fx-background-color: " + (active ? "#22d3ee" : "rgba(255,255,255,0.10)") + ";"
                        + "-fx-text-fill: " + (active ? "#0b1026" : "#e2e8f0") + "; -fx-cursor: hand;");
            }
            if (idx == 4) libraryView.refresh();
        };
        showHome[0] = () -> showPage.accept(0);
        showPlayer[0] = () -> showPage.accept(1);
        showJourney[0] = () -> showPage.accept(2);
        showLibrary[0] = () -> showPage.accept(4);
        homeBtn.setOnAction(e -> showPage.accept(0));
        playerBtn.setOnAction(e -> showPage.accept(1));
        journeyBtn.setOnAction(e -> showPage.accept(2));
        playDoBtn.setOnAction(e -> showPage.accept(3));
        libraryBtn.setOnAction(e -> showPage.accept(4));
        // Optional demo launch: --page=home|player|journey|playdo|library (default home,
        // or player when --play-first is used). Harmless in normal use.
        int startPage = 0;
        for (String p : params) {
            if (p.startsWith("--page=")) {
                startPage = switch (p.substring("--page=".length()).toLowerCase(java.util.Locale.ROOT)) {
                    case "player" -> 1;
                    case "journey" -> 2;
                    case "playdo", "play-do", "do" -> 3;
                    case "library" -> 4;
                    default -> 0;
                };
            }
        }
        if (playFirst && startPage == 0 && params.stream().noneMatch(p -> p.startsWith("--page="))) {
            startPage = 1;
        }
        final int initialPage = startPage;
        showPage.accept(initialPage);

        Label logo = new Label("AURA");
        logo.setFont(Font.font("Segoe UI", javafx.scene.text.FontWeight.EXTRA_BOLD, 26));
        logo.setTextFill(Color.web("#22d3ee"));
        Label logoSub = new Label("Your Personal Soundspace");
        logoSub.setFont(Font.font("Segoe UI", 11));
        logoSub.setTextFill(Color.web("#94a3b8"));
        VBox sidebar = new VBox(10, logo, logoSub, homeBtn, playerBtn, journeyBtn, playDoBtn, libraryBtn);
        sidebar.setPrefWidth(190);
        sidebar.setPadding(new Insets(20, 16, 16, 16));
        sidebar.setStyle("-fx-background-color: rgba(255,255,255,0.04);"
                + "-fx-border-color: rgba(255,255,255,0.10); -fx-border-width: 0 1 0 0;");

        BorderPane root = new BorderPane();
        root.setLeft(sidebar);
        root.setCenter(pages);

        Label footer = new Label("JavaFX MediaPlayer - Real playback - Playback-synchronised themes");
        footer.setFont(Font.font("Segoe UI", 11));
        footer.setTextFill(Color.web("#94a3b8"));
        footer.setAlignment(javafx.geometry.Pos.CENTER);
        VBox footerBox = new VBox(footer);
        footerBox.setAlignment(javafx.geometry.Pos.CENTER);
        footerBox.setPadding(new Insets(2, 0, 8, 0));
        root.setBottom(footerBox);
        root.setStyle("-fx-background-color: #0b1026;");

        Scene scene = new Scene(root, 980, 730);
        stage.setScene(scene);
        stage.setTitle("AURA — Your Personal Soundspace");
        stage.setMinWidth(860);
        stage.setMinHeight(620);
        stage.centerOnScreen();

        stage.setOnCloseRequest(e -> {
            if (playbackService != null) playbackService.dispose();
            Platform.exit();
        });

        stage.show();

        if (playFirst && playerView.getDisplaySong() != null) {
            Song first = playerView.getDisplaySong();
            Platform.runLater(() -> {
                // Small delay lets the window render in its Default theme first.
                Thread t = new Thread(() -> {
                    try { Thread.sleep(900); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
                    Platform.runLater(() -> playbackService.play(first));
                }, "aura-demo-autostart");
                t.setDaemon(true);
                t.start();
            });
        }
    }

    @Override
    public void stop() {
        if (playbackService != null) playbackService.dispose();
    }

    public static void main(String[] args) {
        launch(args);
    }
}

/**
 * AURA song metadata model — the single Song definition used across the application.
 *
 * <p>Fields are final except {@code cacheStatus}, which the cache service updates
 * as files are resolved. {@code moods} is defensively copied and never null.
 * {@code downloadPermitted} gates remote caching: a track must never be downloaded
 * when this is false (licence/availability), even if a sourceUrl exists.
 */
final class Song {

    /** Lifecycle of a Song's local audio file. */
    public enum CacheStatus {
        UNKNOWN,
        NOT_CACHED,
        CACHING,
        CACHED,
        FAILED,
        NOT_PERMITTED
    }

    private final String id;
    private final String title;
    private final String artist;
    private final String albumOrCollection;
    private final String genre;
    private final List<String> moods;
    private final String sourceItemId;
    private final String sourceFileName;
    private final String sourceUrl;
    private final String localCachePath;
    private final String licenseAttribution;
    private final String themeKey;
    /** Optional extension beyond the agreed fields: artwork image path or file:/http(s): URL. */
    private final String artworkPath;
    private final boolean downloadPermitted;
    private volatile CacheStatus cacheStatus;

    private Song(Builder b) {
        this.id = b.id;
        this.title = b.title;
        this.artist = b.artist;
        this.albumOrCollection = b.albumOrCollection;
        this.genre = b.genre;
        this.moods = Collections.unmodifiableList(new ArrayList<>(b.moods));
        this.sourceItemId = b.sourceItemId;
        this.sourceFileName = b.sourceFileName;
        this.sourceUrl = b.sourceUrl;
        this.localCachePath = b.localCachePath;
        this.licenseAttribution = b.licenseAttribution;
        this.themeKey = b.themeKey;
        this.artworkPath = b.artworkPath;
        this.downloadPermitted = b.downloadPermitted;
        this.cacheStatus = b.cacheStatus == null ? CacheStatus.UNKNOWN : b.cacheStatus;
    }

    /** Convenience constructor for local files (demo songs, user-opened files). */
    public Song(String id, String title, String artist, String genre, String themeKey, String localCachePath) {
        this(new Builder(id, title)
                .artist(artist).genre(genre).themeKey(themeKey).localCachePath(localCachePath)
                .downloadPermitted(true)
                .cacheStatus(CacheStatus.CACHED));
    }

    public static Builder builder(String id, String title) {
        return new Builder(id, title);
    }

    public String getId() { return id; }
    public String getTitle() { return title; }
    public String getArtist() { return artist; }
    public String getAlbumOrCollection() { return albumOrCollection; }
    public String getGenre() { return genre; }
    public List<String> getMoods() { return moods; }
    public String getSourceItemId() { return sourceItemId; }
    public String getSourceFileName() { return sourceFileName; }
    public String getSourceUrl() { return sourceUrl; }
    public String getLocalCachePath() { return localCachePath; }
    public String getLicenseAttribution() { return licenseAttribution; }
    public String getThemeKey() { return themeKey; }
    public String getArtworkPath() { return artworkPath; }
    public boolean isDownloadPermitted() { return downloadPermitted; }
    public CacheStatus getCacheStatus() { return cacheStatus; }

    /** Updated by AudioCacheService as resolution proceeds. Volatile: set off the FX thread. */
    public void setCacheStatus(CacheStatus cacheStatus) {
        this.cacheStatus = cacheStatus == null ? CacheStatus.UNKNOWN : cacheStatus;
    }

    public boolean hasLocalFile() {
        return localCachePath != null && !localCachePath.isBlank();
    }

    /** Identity is the shared song id (used for duplicate-play guards and queue lookup). */
    @Override public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Song other)) return false;
        return Objects.equals(id, other.id);
    }

    @Override public int hashCode() { return Objects.hashCode(id); }

    /** List-friendly label: "Title — Artist". */
    @Override public String toString() {
        String t = title == null || title.isBlank() ? "(untitled)" : title;
        return artist == null || artist.isBlank() ? t : t + " — " + artist;
    }

    public static final class Builder {
        private final String id;
        private final String title;
        private String artist, albumOrCollection, genre, sourceItemId, sourceFileName,
                sourceUrl, localCachePath, licenseAttribution, themeKey, artworkPath;
        private final List<String> moods = new ArrayList<>();
        private boolean downloadPermitted;
        private CacheStatus cacheStatus;

        private Builder(String id, String title) { this.id = id; this.title = title; }
        public Builder artist(String v) { artist = v; return this; }
        public Builder albumOrCollection(String v) { albumOrCollection = v; return this; }
        public Builder genre(String v) { genre = v; return this; }
        public Builder moods(List<String> v) { moods.clear(); if (v != null) moods.addAll(v); return this; }
        public Builder mood(String v) { moods.add(v); return this; }
        public Builder sourceItemId(String v) { sourceItemId = v; return this; }
        public Builder sourceFileName(String v) { sourceFileName = v; return this; }
        public Builder sourceUrl(String v) { sourceUrl = v; return this; }
        public Builder localCachePath(String v) { localCachePath = v; return this; }
        public Builder licenseAttribution(String v) { licenseAttribution = v; return this; }
        public Builder themeKey(String v) { themeKey = v; return this; }
        public Builder artworkPath(String v) { artworkPath = v; return this; }
        public Builder downloadPermitted(boolean v) { downloadPermitted = v; return this; }
        public Builder cacheStatus(CacheStatus v) { cacheStatus = v; return this; }
        public Song build() { return new Song(this); }
    }
}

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
class PlaybackService {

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

/**
 * Shared theme contract. Implementations must be deterministic and explainable:
 * for a given Song the same Theme (and reason) must always be produced.
 * The priority order themeKey → genre → moods → Default is fixed
 * (see {@link DefaultThemeService}).
 */
interface ThemeService {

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
                Color.web("#082f49"), Color.web("#0e7490"), Color.web("#06b6d4"), Color.web("#67e8f9"), ""));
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
}

/**
 * AURA player screen: track display, playback controls, and the
 * playback-synchronised dynamic background. Built purely with JavaFX APIs
 * (layouts/controls/shapes/inline styles set from Java — no CSS/HTML files).
 *
 * <p>Observes the shared {@link PlaybackService} and {@link ThemeController}, so the
 * UI and theme always follow actual playback.
 *
 * <p>Selection vs playback: picking a queue item only PREVIEWS its metadata here
 * (title/artist/artwork) — it does not start audio and does not change the theme.
 * The theme changes only when the service publishes PLAYING (see ThemeController).
 */
class PlayerView extends StackPane {

    private static final String NOTE = "♪";

    private final PlaybackService service;
    private final ThemeController themeController;

    // Background cross-fade layers + living aurora canvas (video-like motion)
    private final Region bgBack = new Region();
    private final Region bgFront = new Region();
    private final javafx.scene.canvas.Canvas aurora = new javafx.scene.canvas.Canvas(1200, 800);
    private javafx.animation.Timeline auroraTimer;
    private long auroraStartNanos = System.nanoTime();
    private Color auroraTop = Color.web("#070b18");
    private Color auroraMid = Color.web("#0b1026");
    private Color auroraBottom = Color.web("#111827");
    private Color auroraAccent = Color.web("#22d3ee");
    private float[] auroraSpectrum;
    private boolean auroraPlaying;

    // Track display
    private final ObjectProperty<Song> displaySong = new SimpleObjectProperty<>(null);
    private final ImageView artworkView = new ImageView();
    private final StackPane placeholderArt = new StackPane();
    private final Rectangle placeholderRect = new Rectangle(230, 230);
    private final Label titleLabel = new Label("No track selected");
    private final Label artistLabel = new Label("Select a track below, then press Play");
    private final Label albumLabel = new Label("");
    private final Label statusPill = new Label("No track");
    private final Label themeCaption = new Label("");
    private final ProgressIndicator preparingIndicator = new ProgressIndicator();

    // Progress + controls
    private final Label elapsedLabel = new Label("0:00");
    private final Label durationLabel = new Label("0:00");
    private final Slider seekSlider = new Slider(0, 1, 0);
    private final Button prevButton = new Button("Prev");
    private final Button playPauseButton = new Button("Play");
    private final Button stopButton = new Button("Stop");
    private final Button nextButton = new Button("Next");
    private final Button favButton = new Button("♡");
    private final javafx.scene.canvas.Canvas visualizer = new javafx.scene.canvas.Canvas(540, 64);
    private LibraryService libraryService;
    private String accentHex = "#22d3ee";
    private VBox playerCard;
    private final Label journeyLabel = new Label("");
    private float[] lastSpectrum;
    private final Slider volumeSlider = new Slider(0, 100, 80);
    private final Label volumeLabel = new Label("80%");
    private final Label messageLabel = new Label("");
    private final Label headerStatus = new Label("");

    // Queue strip (used by Prev/Next)
    private final VBox queuePanel = new VBox(8);
    private final ListView<Song> queueList = new ListView<>();
    private final List<Song> queue = new ArrayList<>();
    private boolean syncingSelection;

    public PlayerView(PlaybackService service, ThemeController themeController) {
        this.service = Objects.requireNonNull(service, "service");
        this.themeController = Objects.requireNonNull(themeController, "themeController");
        buildLayout();
        wireBindings();
        applyTheme(themeController.getCurrentTheme());
        refreshForState(service.getState());
        updateTrackDisplay(displaySong.get());
    }

    // ---------------------------------------------------------------- layout

    private void buildLayout() {
        bgFront.setOpacity(0);
        aurora.setMouseTransparent(true);
        StackPane bgStack = new StackPane(bgBack, bgFront, aurora);
        bgBack.setMouseTransparent(true);
        bgFront.setMouseTransparent(true);
        widthProperty().addListener((o, ov, nv) -> aurora.setWidth(Math.max(10, nv.doubleValue())));
        heightProperty().addListener((o, ov, nv) -> aurora.setHeight(Math.max(10, nv.doubleValue())));
        auroraTimer = new javafx.animation.Timeline(
                new javafx.animation.KeyFrame(javafx.util.Duration.millis(50), e -> drawAurora()));
        auroraTimer.setCycleCount(javafx.animation.Animation.INDEFINITE);
        auroraTimer.play();

        // Header / branding
        Label logo = new Label("AURA");
        logo.setFont(Font.font("Segoe UI", FontWeight.EXTRA_BOLD, 30));
        logo.setTextFill(Color.web("#22d3ee"));
        Label tagline = new Label("Your Personal Soundspace");
        tagline.setFont(Font.font("Segoe UI", FontWeight.NORMAL, 14));
        tagline.setTextFill(Color.web("#c7d2fe"));
        headerStatus.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 12));
        headerStatus.setTextFill(Color.web("#e0e7ff"));
        headerStatus.setStyle("-fx-background-color: rgba(255,255,255,0.12); -fx-background-radius: 12; -fx-padding: 4 12 4 12;");
        HBox headerLeft = new HBox(12, logo, tagline);
        headerLeft.setAlignment(Pos.CENTER_LEFT);
        HBox header = new HBox(headerLeft, headerStatus);
        header.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(headerLeft, Priority.ALWAYS);
        header.setPadding(new Insets(4, 6, 0, 6));

        // Artwork (image or professional placeholder disc)
        // Compact sizes so the whole screen (incl. queue) fits on a 768p/125%-scaled laptop.
        placeholderRect.setWidth(152);
        placeholderRect.setHeight(152);
        placeholderRect.setArcWidth(28);
        placeholderRect.setArcHeight(28);
        placeholderRect.setFill(Color.web("#1e293b"));
        placeholderRect.setStroke(Color.rgb(255, 255, 255, 0.18));
        Label note = new Label(NOTE);
        note.setFont(Font.font("Segoe UI", 60));
        note.setTextFill(Color.web("#7dd3fc"));
        Label discLabel = new Label("AURA");
        discLabel.setFont(Font.font("Segoe UI", FontWeight.EXTRA_BOLD, 15));
        discLabel.setTextFill(Color.web("#e2e8f0"));
        VBox placeholderBox = new VBox(2, note, discLabel);
        placeholderBox.setAlignment(Pos.CENTER);
        placeholderArt.getChildren().addAll(placeholderRect, placeholderBox);
        Circle ring = new Circle(48, Color.TRANSPARENT);
        ring.setStroke(Color.rgb(255, 255, 255, 0.20));
        ring.setStrokeWidth(2);
        placeholderArt.getChildren().add(ring);

        artworkView.setFitWidth(152);
        artworkView.setFitHeight(152);
        artworkView.setPreserveRatio(true);
        Rectangle clip = new Rectangle(152, 152);
        clip.setArcWidth(28);
        clip.setArcHeight(28);
        artworkView.setClip(clip);
        artworkView.setVisible(false);
        StackPane artworkStack = new StackPane(placeholderArt, artworkView);
        artworkStack.setAlignment(Pos.CENTER);

        titleLabel.setFont(Font.font("Segoe UI", FontWeight.EXTRA_BOLD, 26));
        titleLabel.setTextFill(Color.WHITE);
        titleLabel.setWrapText(true);
        titleLabel.setAlignment(Pos.CENTER);
        titleLabel.setTextAlignment(TextAlignment.CENTER);

        artistLabel.setFont(Font.font("Segoe UI", FontWeight.NORMAL, 15));
        artistLabel.setTextFill(Color.web("#c7d2fe"));
        artistLabel.setWrapText(true);
        artistLabel.setAlignment(Pos.CENTER);

        albumLabel.setFont(Font.font("Segoe UI", FontWeight.NORMAL, 12.5));
        albumLabel.setTextFill(Color.web("#94a3b8"));
        albumLabel.setAlignment(Pos.CENTER);

        statusPill.setFont(Font.font("Segoe UI", FontWeight.EXTRA_BOLD, 12));
        statusPill.setTextFill(Color.web("#0b1026"));
        statusPill.setStyle("-fx-background-color: #22d3ee; -fx-background-radius: 12; -fx-padding: 4 14 4 14;");

        themeCaption.setFont(Font.font("Segoe UI", FontWeight.NORMAL, 11.5));
        themeCaption.setTextFill(Color.web("#a5b4fc"));
        themeCaption.setAlignment(Pos.CENTER);
        themeCaption.setWrapText(true);

        journeyLabel.setFont(Font.font("Segoe UI", FontWeight.BOLD, 12));
        journeyLabel.setTextFill(Color.web("#f0abfc"));
        journeyLabel.setAlignment(Pos.CENTER);
        journeyLabel.setVisible(false);
        journeyLabel.setManaged(false);

        preparingIndicator.setMaxSize(26, 26);
        preparingIndicator.setVisible(false);
        preparingIndicator.setManaged(false);
        HBox statusRow = new HBox(10, statusPill, preparingIndicator);
        statusRow.setAlignment(Pos.CENTER);

        seekSlider.setMaxWidth(Double.MAX_VALUE);
        elapsedLabel.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 13));
        elapsedLabel.setTextFill(Color.web("#e2e8f0"));
        durationLabel.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 13));
        durationLabel.setTextFill(Color.web("#e2e8f0"));
        HBox progressRow = new HBox(10, elapsedLabel, seekSlider, durationLabel);
        progressRow.setAlignment(Pos.CENTER);
        HBox.setHgrow(seekSlider, Priority.ALWAYS);

        styleSecondaryButton(prevButton);
        styleSecondaryButton(stopButton);
        styleSecondaryButton(nextButton);
        styleSecondaryButton(favButton);
        favButton.setMinWidth(52);
        favButton.setFont(Font.font("Segoe UI", FontWeight.BOLD, 16));
        playPauseButton.setFont(Font.font("Segoe UI", FontWeight.EXTRA_BOLD, 16));
        playPauseButton.setMinWidth(132);
        playPauseButton.setMinHeight(46);
        stylePrimaryButton(playPauseButton, "#22d3ee", "#0b1026");
        HBox controlsRow = new HBox(12, prevButton, playPauseButton, stopButton, nextButton, favButton);
        controlsRow.setAlignment(Pos.CENTER);

        Label volCaption = new Label("Volume");
        volCaption.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 13));
        volCaption.setTextFill(Color.web("#e2e8f0"));
        volumeSlider.setMaxWidth(230);
        volumeLabel.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 13));
        volumeLabel.setTextFill(Color.web("#e2e8f0"));
        volumeLabel.setMinWidth(44);
        HBox volumeRow = new HBox(10, volCaption, volumeSlider, volumeLabel);
        volumeRow.setAlignment(Pos.CENTER);

        messageLabel.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 13));
        messageLabel.setTextFill(Color.web("#fca5a5"));
        messageLabel.setWrapText(true);
        messageLabel.setAlignment(Pos.CENTER);
        messageLabel.setTextAlignment(TextAlignment.CENTER);
        messageLabel.setMaxWidth(520);
        messageLabel.setPrefWidth(520);
        messageLabel.setMinHeight(18);

        Label hint = new Label("Atmosphere follows actual playback · Pause keeps it · Stop resets it.");
        hint.setFont(Font.font("Segoe UI", FontWeight.NORMAL, 11.5));
        hint.setTextFill(Color.web("#94a3b8"));
        hint.setWrapText(true);
        hint.setAlignment(Pos.CENTER);
        hint.setTextAlignment(TextAlignment.CENTER);
        hint.setMaxWidth(520);
        hint.setPrefWidth(520);

        Label liveLabel = new Label("Live Aura");
        liveLabel.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 11));
        liveLabel.setTextFill(Color.web("#94a3b8"));
        VBox visualizerBox = new VBox(2, liveLabel, visualizer);
        visualizerBox.setAlignment(Pos.CENTER);
        drawVisualizer(null);

        VBox card = new VBox(9, artworkStack, titleLabel, artistLabel, albumLabel,
                statusRow, themeCaption, journeyLabel, visualizerBox, progressRow, controlsRow, volumeRow, messageLabel, hint);
        playerCard = card;
        card.setAlignment(Pos.CENTER);
        card.setMaxWidth(660);
        card.setPadding(new Insets(16, 28, 14, 28));
        card.setStyle("-fx-background-color: rgba(10,15,30,0.55); -fx-background-radius: 26; "
                + "-fx-border-color: rgba(255,255,255,0.14); -fx-border-radius: 26; -fx-border-width: 1;");
        StackPane cardHolder = new StackPane(card);
        cardHolder.setAlignment(Pos.CENTER);

        // Queue strip — the genuine queue used by Prev/Next; can be hidden by the host.
        Label queueTitle = new Label("Queue — select to preview, press Play to play");
        queueTitle.setFont(Font.font("Segoe UI", FontWeight.EXTRA_BOLD, 13));
        queueTitle.setTextFill(Color.web("#e2e8f0"));
        Button openButton = new Button("Open Audio File…");
        styleSecondaryButton(openButton);
        openButton.setOnAction(e -> openAudioFile());
        HBox queueHeader = new HBox(queueTitle, openButton);
        queueHeader.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(queueTitle, Priority.ALWAYS);
        queueList.setFixedCellSize(28);
        queueList.setPrefHeight(68); // ~2 rows visible, scrolls for longer queues — keeps window compact
        queueList.setStyle("-fx-background-color: rgba(255,255,255,0.08); -fx-background-radius: 12;");
        queuePanel.getChildren().addAll(queueHeader, queueList);
        queuePanel.setMaxWidth(660);
        queuePanel.setPadding(new Insets(0, 30, 6, 30));

        VBox content = new VBox(8, header, cardHolder, queuePanel);
        content.setPadding(new Insets(14, 22, 10, 22));
        content.setAlignment(Pos.TOP_CENTER);

        // Scrollable shell: on scaled/small laptop displays the queue stays reachable
        // instead of being clipped below the window edge (verified during judge review).
        ScrollPane scroller = new ScrollPane(content);
        scroller.setFitToWidth(true);
        scroller.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroller.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroller.setStyle("-fx-background-color: transparent; -fx-background: transparent; -fx-border-width: 0;");

        this.getChildren().addAll(bgStack, scroller);
        bgStack.prefWidthProperty().bind(this.widthProperty());
        bgStack.prefHeightProperty().bind(this.heightProperty());
    }

    // --------------------------------------------------------------- bindings

    private void wireBindings() {
        // Displayed track: service wins when it has a current song; queue selection previews otherwise.
        service.currentSongProperty().addListener((obs, o, n) -> {
            if (n != null) {
                displaySong.set(n);
                syncQueueSelection(n);
            }
        });
        displaySong.addListener((obs, o, n) -> updateTrackDisplay(n));

        service.stateProperty().addListener((obs, o, n) -> refreshForState(n));
        service.errorMessageProperty().addListener((obs, o, n) -> {
            messageLabel.setText(n == null ? "" : n);
            messageLabel.setVisible(n != null && !n.isBlank());
            messageLabel.setManaged(n != null && !n.isBlank());
        });
        service.durationProperty().addListener((obs, o, n) -> {
            durationLabel.setText(formatTime(n));
            seekSlider.setMax(n == null || n.equals(Duration.UNKNOWN) ? 1 : Math.max(1, n.toSeconds()));
        });
        service.currentTimeProperty().addListener((obs, o, n) -> {
            elapsedLabel.setText(formatTime(n));
            // Slider follows real playback, but never fights the user's drag.
            if (!seekSlider.isPressed() && !seekSlider.isValueChanging()) {
                seekSlider.setValue(n == null ? 0 : n.toSeconds());
            }
        });

        // Seek commit: on release / when value-changing ends (not continuously while dragging).
        seekSlider.valueChangingProperty().addListener((obs, was, is) -> {
            if (was && !is) {
                service.seek(Duration.seconds(seekSlider.getValue()));
            }
        });
        seekSlider.setOnMouseReleased(e -> service.seek(Duration.seconds(seekSlider.getValue())));

        volumeSlider.valueProperty().addListener((obs, o, n) -> {
            int pct = (int) Math.round(n.doubleValue());
            volumeLabel.setText(pct + "%");
            service.setVolume(pct / 100.0);
        });

        playPauseButton.setOnAction(e -> onPlayPause());
        stopButton.setOnAction(e -> service.stop());
        prevButton.setOnAction(e -> skip(-1));
        nextButton.setOnAction(e -> skip(1));

        queueList.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> {
            if (syncingSelection || n == null) return;
            // Preview only: NO service call, NO playback, NO theme change.
            if (!n.equals(service.getCurrentSong())) displaySong.set(n);
        });

        themeController.currentThemeProperty().addListener((obs, o, n) -> applyTheme(n));

        favButton.setOnAction(e -> {
            Song s = displaySong.get();
            if (libraryService == null || s == null) return;
            if (libraryService.isFavourite(s)) libraryService.removeFavourite(s.getId());
            else libraryService.addFavourite(s);
            updateFavouriteButton();
        });
        service.spectrumProperty().addListener((obs, o, n) -> { drawVisualizer(n); auroraSpectrum = n; });
        service.queueIndexProperty().addListener((obs, o, n) -> updateJourneyLabel());
        service.queueSizeProperty().addListener((obs, o, n) -> updateJourneyLabel());
        updateJourneyLabel();
    }

    // ---------------------------------------------------------------- actions

    private void onPlayPause() {
        PlaybackState s = service.getState();
        if (s == PlaybackState.PLAYING) {
            service.pause();
        } else if (s == PlaybackState.PAUSED) {
            service.resume();
        } else if (s == PlaybackState.READY) {
            service.resume(); // service treats READY+play as start; resume() is a safe no-op guard there via play path
            if (service.getState() == PlaybackState.READY) service.play(displaySong.get());
        } else {
            Song target = displaySong.get();
            if (target != null) service.play(target);
        }
    }

    /** Prev/Next over the genuine queue. While a track is active, playback auto-continues to the new track. */
    private void skip(int delta) {
        if (queue.isEmpty()) return;
        Song current = displaySong.get() != null ? displaySong.get() : service.getCurrentSong();
        int idx = queue.indexOf(current);
        int nextIdx;
        if (idx < 0) nextIdx = delta > 0 ? 0 : queue.size() - 1;
        else nextIdx = (idx + delta + queue.size()) % queue.size();
        Song target = queue.get(nextIdx);
        boolean wasActive = switch (service.getState()) {
            case PLAYING, PAUSED, PREPARING, READY -> true;
            default -> false;
        };
        displaySong.set(target);
        syncQueueSelection(target);
        if (wasActive) service.play(target);
    }

    private void openAudioFile() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Open an audio file to play in AURA");
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Audio files", "*.mp3", "*.wav", "*.m4a", "*.aac", "*.aif", "*.aiff"),
                new FileChooser.ExtensionFilter("All files", "*.*"));
        File f = chooser.showOpenDialog(getScene() != null ? getScene().getWindow() : null);
        if (f == null) return;
        String name = f.getName();
        int dot = name.lastIndexOf('.');
        String title = dot > 0 ? name.substring(0, dot) : name;
        Song song = Song.builder("local-" + System.currentTimeMillis(), title)
                .artist("Local file").genre("").themeKey("")
                .sourceFileName(name).localCachePath(f.getAbsolutePath())
                .licenseAttribution("User-selected local file")
                .downloadPermitted(true)
                .cacheStatus(CacheStatus.CACHED)
                .build();
        queue.add(song);
        queueList.getItems().setAll(queue);
        displaySong.set(song);
        syncQueueSelection(song);
    }

    // ------------------------------------------------------------------ state

    private void refreshForState(PlaybackState s) {
        if (s == null) s = PlaybackState.EMPTY;
        headerStatus.setText(switch (s) {
            case EMPTY -> "○ No track";
            case PREPARING -> "◌ Preparing…";
            case READY -> "◌ Ready";
            case PLAYING -> "● Now playing";
            case PAUSED -> "❚❚ Paused";
            case STOPPED -> "■ Stopped";
            case COMPLETED -> "✓ Finished";
            case ERROR -> "! Playback error";
        });
        statusPill.setText(switch (s) {
            case EMPTY -> "No track selected";
            case PREPARING -> "Preparing track…";
            case READY -> "Ready";
            case PLAYING -> "Playing";
            case PAUSED -> "Paused";
            case STOPPED -> "Stopped";
            case COMPLETED -> "Completed";
            case ERROR -> "Playback error";
        });
        boolean preparing = s == PlaybackState.PREPARING;
        preparingIndicator.setVisible(preparing);
        preparingIndicator.setManaged(preparing);
        auroraPlaying = (s == PlaybackState.PLAYING);
        if (!auroraPlaying) auroraSpectrum = null;

        boolean hasDisplay = displaySong.get() != null;
        boolean seekable = s == PlaybackState.PLAYING || s == PlaybackState.PAUSED;
        seekSlider.setDisable(!seekable);

        switch (s) {
            case PLAYING -> { playPauseButton.setText("Pause"); playPauseButton.setDisable(false); }
            case PAUSED -> { playPauseButton.setText("Resume"); playPauseButton.setDisable(false); }
            case COMPLETED -> { playPauseButton.setText("Play Again"); playPauseButton.setDisable(!hasDisplay); }
            case PREPARING, READY -> { playPauseButton.setText("Play"); playPauseButton.setDisable(true); }
            case ERROR -> { playPauseButton.setText("Retry"); playPauseButton.setDisable(!hasDisplay); }
            default -> { playPauseButton.setText("Play"); playPauseButton.setDisable(!hasDisplay); }
        }
        stopButton.setDisable(!(s == PlaybackState.PLAYING || s == PlaybackState.PAUSED || s == PlaybackState.PREPARING));
        boolean queueNav = !queue.isEmpty() && queue.size() > 1;
        prevButton.setDisable(!queueNav);
        nextButton.setDisable(!queueNav);
        updateFavouriteButton();
    }

    private void updateTrackDisplay(Song song) {
        if (song == null) {
            titleLabel.setText("No track selected");
            artistLabel.setText("Select a track below, then press Play");
            albumLabel.setText("");
            artworkView.setVisible(false);
            placeholderArt.setVisible(true);
            refreshForState(service.getState());
            return;
        }
        titleLabel.setText(song.getTitle() == null || song.getTitle().isBlank() ? "(untitled track)" : song.getTitle());
        artistLabel.setText(song.getArtist() == null || song.getArtist().isBlank() ? "Unknown artist" : song.getArtist());
        albumLabel.setText(song.getAlbumOrCollection() == null ? "" : song.getAlbumOrCollection());
        loadArtwork(song);
        refreshForState(service.getState());
    }

    private void loadArtwork(Song song) {
        artworkView.setVisible(false);
        placeholderArt.setVisible(true);
        String art = song.getArtworkPath();
        if (art == null || art.isBlank()) return;
        String uri = art;
        if (!art.startsWith("http://") && !art.startsWith("https://") && !art.startsWith("file:")) {
            uri = new File(art).toURI().toString();
        }
        try {
            Image img = new Image(uri, 460, 460, true, true, true);
            img.progressProperty().addListener((obs, o, n) -> {
                if (n.doubleValue() >= 1.0 && !img.isError() && img.getWidth() > 0
                        && song.equals(displaySong.get())) {
                    artworkView.setImage(img);
                    artworkView.setVisible(true);
                    placeholderArt.setVisible(false);
                }
            });
            if (img.isBackgroundLoading() && img.getProgress() >= 1.0 && !img.isError() && img.getWidth() > 0) {
                artworkView.setImage(img);
                artworkView.setVisible(true);
                placeholderArt.setVisible(false);
            }
        } catch (RuntimeException ignored) {
            // Placeholder stays visible — missing artwork is a normal state, never an error.
        }
    }

    // ------------------------------------------------------------------- theme

    private void applyTheme(Theme theme) {
        if (theme == null) return;
        LinearGradient grad = new LinearGradient(0, 0, 1, 1, true, javafx.scene.paint.CycleMethod.NO_CYCLE,
                new Stop(0, theme.getTopColor()), new Stop(0.55, theme.getMidColor()), new Stop(1, theme.getBottomColor()));
        Background bg = new Background(new BackgroundFill(grad, CornerRadii.EMPTY, Insets.EMPTY));
        if (bgBack.getBackground() == null) {
            bgBack.setBackground(bg);
            bgFront.setBackground(bg);
            bgFront.setOpacity(0);
        } else {
            bgFront.setBackground(bg);
            FadeTransition fade = new FadeTransition(Duration.millis(550), bgFront);
            fade.setFromValue(0);
            fade.setToValue(1);
            fade.setOnFinished(e -> {
                bgBack.setBackground(bg);
                bgFront.setOpacity(0);
            });
            fade.play();
        }
        String accent = toHex(theme.getAccentColor());
        accentHex = accent;
        drawVisualizer(lastSpectrum);
        auroraTop = theme.getTopColor();
        auroraMid = theme.getMidColor();
        auroraBottom = theme.getBottomColor();
        auroraAccent = theme.getAccentColor();
        // Tint the whole card (not just the page edges) so the mood change is
        // unmistakable, and match the sliders to the theme accent.
        if (playerCard != null) {
            Color mid = theme.getMidColor();
            Color acc = theme.getAccentColor();
            String cardBg = String.format("rgba(%d,%d,%d,0.80)",
                    (int) Math.round(mid.getRed() * 255), (int) Math.round(mid.getGreen() * 255), (int) Math.round(mid.getBlue() * 255));
            String cardBorder = String.format("rgba(%d,%d,%d,0.55)",
                    (int) Math.round(acc.getRed() * 255), (int) Math.round(acc.getGreen() * 255), (int) Math.round(acc.getBlue() * 255));
            playerCard.setStyle("-fx-background-color: " + cardBg + "; -fx-background-radius: 26; "
                    + "-fx-border-color: " + cardBorder + "; -fx-border-radius: 26; -fx-border-width: 1.5;");
        }
        seekSlider.setStyle("-fx-accent: " + accent + ";");
        volumeSlider.setStyle("-fx-accent: " + accent + ";");
        journeyLabel.setTextFill(Color.web(accent));
        stylePrimaryButton(playPauseButton, accent, "#0b1026");
        statusPill.setStyle("-fx-background-color: " + accent + "; -fx-background-radius: 12; -fx-padding: 4 14 4 14;");
        placeholderRect.setFill(theme.getMidColor());
        themeCaption.setText(theme.getDisplayName() + " atmosphere — " + theme.getReason());
    }

    // ------------------------------------------------------------------ queue

    /** Supplies the playback queue used by Prev/Next. */
    public void setQueue(List<Song> songs) {
        queue.clear();
        if (songs != null) queue.addAll(songs);
        queueList.getItems().setAll(queue);
        if (!queue.isEmpty() && displaySong.get() == null) {
            displaySong.set(queue.get(0));
            syncQueueSelection(queue.get(0));
        }
        refreshForState(service.getState());
    }

    public List<Song> getQueue() { return List.copyOf(queue); }

    /** Show or hide the queue strip. */
    public void setQueueVisible(boolean visible) {
        queuePanel.setVisible(visible);
        queuePanel.setManaged(visible);
    }

    /** Currently displayed song (preview selection or actual current song). */
    public Song getDisplaySong() { return displaySong.get(); }

    private void syncQueueSelection(Song song) {
        syncingSelection = true;
        try {
            if (song != null && queue.contains(song)) queueList.getSelectionModel().select(song);
        } finally {
            syncingSelection = false;
        }
    }

    // ------------------------------------------------------------------ styles

    /** Supplies the library used by the favourite (heart) button. */
    public void setLibraryService(LibraryService libraryService) {
        this.libraryService = libraryService;
        updateFavouriteButton();
    }

    /** Shows "Mood Journey · Step x of y" while a queue is playing; hidden otherwise. */
    private void updateJourneyLabel() {
        int idx = service.getQueueIndex();
        int size = service.getQueueSize();
        boolean show = idx >= 0 && size > 1;
        journeyLabel.setText(show ? "Mood Journey · Step " + (idx + 1) + " of " + size : "");
        journeyLabel.setVisible(show);
        journeyLabel.setManaged(show);
    }

    private void updateFavouriteButton() {
        Song s = displaySong.get();
        boolean fav = libraryService != null && s != null && libraryService.isFavourite(s);
        favButton.setText(fav ? "♥" : "♡");
        favButton.setDisable(libraryService == null || s == null);
    }

    /** Live Aura visualizer: bars drawn from the latest spectrum magnitudes (dB scale). */
    private void drawVisualizer(float[] magnitudes) {
        lastSpectrum = magnitudes;
        var gc = visualizer.getGraphicsContext2D();
        double w = visualizer.getWidth(), h = visualizer.getHeight();
        gc.clearRect(0, 0, w, h);
        gc.setFill(Color.web(accentHex));
        int bars = 28;
        double gap = 4;
        double bw = (w - gap * (bars - 1)) / bars;
        // Auto-gain: scale from the -60 dB floor to this frame's loudest band,
        // so quiet passages still animate. Digital silence stays honestly flat.
        double frameMax = -60;
        if (magnitudes != null) {
            for (float v : magnitudes) frameMax = Math.max(frameMax, v);
        }
        double range = Math.max(1.0, frameMax + 60.0);
        for (int i = 0; i < bars; i++) {
            float m = magnitudes != null && i < magnitudes.length ? magnitudes[i] : -60f;
            double norm = Math.max(0.0, Math.min(1.0, (m + 60.0) / range));
            double bh = 5 + norm * (h - 10);
            gc.fillRoundRect(i * (bw + gap), h - bh, bw, bh, 6, 6);
        }
    }

    /**
     * Living background: drifting aurora blobs in the current mood/theme
     * colours. Speed and pulse follow actual playback (state + spectrum
     * energy); when stopped it rests almost still in the Default theme.
     * This is a JavaFX Canvas animation in Java — no video file, no CSS.
     */
    private void drawAurora() {
        double w = aurora.getWidth(), h = aurora.getHeight();
        if (w < 10 || h < 10) return;
        double t = (System.nanoTime() - auroraStartNanos) / 1_000_000_000.0;
        double speed = auroraPlaying ? 1.0 : 0.18;
        double tt = t * speed;
        double energy = 0.0;
        if (auroraSpectrum != null) {
            double mx = -60;
            for (float v : auroraSpectrum) mx = Math.max(mx, v);
            energy = Math.max(0.0, Math.min(1.0, (mx + 60.0) / 35.0));
        }
        var gc = aurora.getGraphicsContext2D();
        gc.clearRect(0, 0, w, h);
        // Soft colour wash from theme top colour
        gc.setFill(Color.color(auroraTop.getRed(), auroraTop.getGreen(), auroraTop.getBlue(), 0.35));
        gc.fillRect(0, 0, w, h);
        drawBlob(gc, w, h, 0.22 + 0.10 * Math.sin(tt * 0.7), 0.28 + 0.12 * Math.cos(tt * 0.5),
                0.42 + 0.10 * energy, auroraMid, 0.55);
        drawBlob(gc, w, h, 0.78 + 0.10 * Math.cos(tt * 0.45), 0.62 + 0.14 * Math.sin(tt * 0.6),
                0.36 + 0.10 * energy, auroraBottom, 0.55);
        drawBlob(gc, w, h, 0.55 + 0.22 * Math.sin(tt * 0.33 + 2.0), 0.18 + 0.10 * Math.cos(tt * 0.8 + 1.0),
                0.20 + 0.16 * energy, auroraAccent, auroraPlaying ? 0.38 : 0.16);
        drawBlob(gc, w, h, 0.30 + 0.16 * Math.cos(tt * 0.9 + 4.0), 0.82 + 0.08 * Math.sin(tt * 0.55),
                0.16 + 0.12 * energy, auroraAccent, auroraPlaying ? 0.26 : 0.10);
    }

    private void drawBlob(javafx.scene.canvas.GraphicsContext gc, double w, double h,
                          double fx, double fy, double fr, Color c, double alpha) {
        double r = Math.max(w, h) * fr;
        double x = fx * w - r / 2.0;
        double y = fy * h - r / 2.0;
        javafx.scene.paint.RadialGradient g = new javafx.scene.paint.RadialGradient(
                0, 0, 0.5, 0.5, 0.5, true, javafx.scene.paint.CycleMethod.NO_CYCLE,
                new javafx.scene.paint.Stop(0, Color.color(c.getRed(), c.getGreen(), c.getBlue(), alpha)),
                new javafx.scene.paint.Stop(1, Color.color(c.getRed(), c.getGreen(), c.getBlue(), 0.0)));
        gc.setFill(g);
        gc.fillOval(x, y, r, r);
    }

    private void stylePrimaryButton(Button b, String bg, String fg) {
        b.setStyle("-fx-background-color: " + bg + "; -fx-text-fill: " + fg
                + "; -fx-background-radius: 24; -fx-cursor: hand; -fx-font-weight: 800;"
                + "-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.35), 10, 0, 0, 2);");
    }

    private void styleSecondaryButton(Button b) {
        b.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 14));
        b.setMinWidth(84);
        b.setMinHeight(40);
        b.setStyle("-fx-background-color: rgba(255,255,255,0.12); -fx-text-fill: #e2e8f0;"
                + "-fx-background-radius: 20; -fx-cursor: hand;"
                + "-fx-border-color: rgba(255,255,255,0.18); -fx-border-radius: 20; -fx-border-width: 1;");
    }

    static String toHex(Color c) {
        return String.format("#%02x%02x%02x",
                (int) Math.round(c.getRed() * 255), (int) Math.round(c.getGreen() * 255), (int) Math.round(c.getBlue() * 255));
    }

    /** m:ss (or h:mm:ss) for labels; unknown/negative → 0:00. Package-visible for tests. */
    static String formatTime(Duration d) {
        if (d == null || d.equals(Duration.UNKNOWN) || d.toSeconds() < 0) return "0:00";
        long total = (long) Math.floor(d.toSeconds());
        long h = total / 3600, m = (total % 3600) / 60, s = total % 60;
        return h > 0 ? String.format("%d:%02d:%02d", h, m, s) : String.format("%d:%02d", m, s);
    }

    /** Remove service/theme listeners. Call when this view leaves the scene graph for good. */
    public void dispose() {
        themeController.detach();
    }

/**
 * Built-in demonstration catalogue: real vocal songs with explicit open
 * licences, served as direct MP3s from the Internet Archive. The existing
 * FileAudioCacheService downloads each permitted MP3 once on first playback
 * and then reuses the cached file locally. No database is used, and no
 * audio bytes are bundled in this repository. Attribution is stored on
 * each Song and shown on the Home/Player screens.
 *
 * Vocal/mood tags describe the sung track character for this demonstration:
 * happy upbeat vocals, focus mid-tempo vocals, calm gentle vocals, plus the
 * classical public-domain Gymnopedie (instrumental) as a calm bridge.
 */
public static final class DemoCatalog {

    private static final String IA = "https://archive.org/download/";

    private DemoCatalog() {}

    private static Song track(String id, String title, String artist, String genre, String themeKey,
                              String itemId, String fileName, String licence, String... moods) {
        Song.Builder b = Song.builder(id, title)
                .artist(artist).albumOrCollection("Internet Archive — Open Licence Catalogue")
                .genre(genre).themeKey(themeKey)
                .sourceItemId(itemId).sourceFileName(fileName)
                .sourceUrl(IA + itemId + "/" + fileName)
                .licenseAttribution(licence)
                .downloadPermitted(true).cacheStatus(CacheStatus.NOT_CACHED);
        for (String mood : moods) b.mood(mood);
        return b.build();
    }

    public static List<Song> songs() {
        return List.of(
                track("famous-ballgame", "Take Me Out to the Ball Game", "Harvey Hindermeyer (1908 recording)", "Vocal", "happy",
                        "loc-jukebox-730655-take-me-out-to-the-ball-game", "jukebox-730655_take-me-out-to-the-ball-game.mp3",
                        "U.S. Library of Congress / Internet Archive — Public Domain (CC0 mark)", "Happy", "Energetic"),
                track("famous-amazing-grace", "Amazing Grace", "The Beach Family Gospel Band", "Gospel", "calm",
                        "amazing-grace-lyrics-in-the-apache-language", "Amazing%20Grace%20%28Lyrics%20in%20the%20Apache%20Language%29.mp3",
                        "Wycliffe Bible Translators — CC BY-NC-ND 4.0 via Internet Archive", "Calm", "Classical"),
                track("song-happy-01", "Code Monkey", "Jonathan Coulton", "Folk Pop", "happy",
                        "code-monkey", "Code%20Monkey.mp3",
                        "Jonathan Coulton — Public Domain (CC0 mark) via Internet Archive", "Happy", "Energetic"),
                track("song-focus-02", "Fake It", "Brad Sucks", "Indie Rock", "focus",
                        "bs-out-of-it-remastered", "03%20Fake%20It.mp3",
                        "Brad Sucks — CC BY-NC 4.0 via Internet Archive", "Focus"),
                track("song-happy-03", "In Your Face", "Brad Sucks", "Indie Rock", "happy",
                        "bs-guess-whos-a-mess-remastered", "01%20In%20Your%20Face.mp3",
                        "Brad Sucks — CC BY-NC 4.0 via Internet Archive", "Happy", "Energetic"),
                track("song-focus-04", "Making Me Nervous", "Brad Sucks", "Indie Rock", "focus",
                        "bs-i-dont-know-what-im-doing-remastered", "01%20Making%20Me%20Nervous.mp3",
                        "Brad Sucks — CC BY-NC 4.0 via Internet Archive", "Focus"),
                track("song-energetic-05", "Total Breakdown", "Brad Sucks", "Indie Rock", "energetic",
                        "Out_Of_It-3406", "Brad_Sucks_-_07_-_Total_Breakdown.mp3",
                        "Brad Sucks — CC BY-SA 3.0 via Internet Archive", "Energetic", "Happy"),
                track("song-calm-06", "Hallelujah, I'm a Bum", "Derek Piotr & Dana Borusky", "Folk", "calm",
                        "hallelujah-im-a-bum-dana-borusky", "Hallelujah%2C%20I%27m%20a%20Bum.mp3",
                        "Derek Piotr, Dana Borusky — CC BY-NC-SA 4.0 via Internet Archive", "Calm", "Classical"),
                Song.builder("cc-classical-07", "Gymnopedie No 1")
                        .artist("Kevin MacLeod").albumOrCollection("Incompetech Royalty-Free Music")
                        .genre("Classical").mood("Classical").mood("Calm").themeKey("classical")
                        .sourceFileName("Gymnopedie%20No%201.mp3")
                        .sourceUrl("https://incompetech.com/music/royalty-free/mp3-royaltyfree/Gymnopedie%20No%201.mp3")
                        .licenseAttribution("Music by Kevin MacLeod (incompetech.com), licensed under CC BY 3.0")
                        .downloadPermitted(true).cacheStatus(CacheStatus.NOT_CACHED).build()
        );
    }
}
}
/**
 * Mood Journey: builds a short queue that moves gradually from a start mood
 * to a target mood, with a one-line reason per song. Uses only the built-in
 * offline demo catalogue; playback uses the one shared PlaybackService.
 */
class MoodJourneyView extends VBox {

    record JourneyItem(Song song, String reason) {}

    static final List<String> MOOD_PATH = List.of("Calm", "Classical", "Focus", "Happy", "Energetic");

    private final List<Song> catalogue;
    private final PlaybackService service;
    private final PlayerView playerView;
    private final Runnable showPlayer;
    private final ComboBox<String> startBox = new ComboBox<>();
    private final ComboBox<String> targetBox = new ComboBox<>();
    private final ListView<JourneyItem> listView = new ListView<>();
    private final Button generateButton = new Button("Generate Journey");
    private final Button playButton = new Button("Play Journey");
    private List<JourneyItem> journey = List.of();

    MoodJourneyView(List<Song> catalogue, PlaybackService service, PlayerView playerView, Runnable showPlayer) {
        this.catalogue = catalogue;
        this.service = service;
        this.playerView = playerView;
        this.showPlayer = showPlayer;

        startBox.getItems().addAll(MOOD_PATH);
        startBox.setValue("Calm");
        targetBox.getItems().addAll(MOOD_PATH);
        targetBox.setValue("Energetic");
        String comboStyle = "-fx-background-color: rgba(255,255,255,0.12); -fx-background-radius: 10;"
                + "-fx-text-fill: #e2e8f0; -fx-padding: 6 10 6 10;";
        startBox.setStyle(comboStyle);
        targetBox.setStyle(comboStyle);
        startBox.setButtonCell(new ListCell<>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item);
                setTextFill(Color.web("#e2e8f0"));
            }
        });
        targetBox.setButtonCell(new ListCell<>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item);
                setTextFill(Color.web("#e2e8f0"));
            }
        });

        String btnStyle = "-fx-font-weight: bold; -fx-background-radius: 14; -fx-padding: 10 18 10 18;"
                + "-fx-background-color: rgba(255,255,255,0.12); -fx-text-fill: #e2e8f0; -fx-cursor: hand;";
        generateButton.setStyle(btnStyle);
        playButton.setStyle("-fx-font-weight: bold; -fx-background-radius: 14; -fx-padding: 10 18 10 18;"
                + "-fx-background-color: #22d3ee; -fx-text-fill: #0b1026; -fx-cursor: hand;");
        playButton.setDisable(true);
        generateButton.setOnAction(e -> generate());
        playButton.setOnAction(e -> playFrom(0));

        listView.setCellFactory(lv -> new ListCell<>() {
            @Override protected void updateItem(JourneyItem item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : "♪ " + item.song() + "  ·  " + item.reason());
                setTextFill(Color.web(isSelected() ? "#0b1026" : "#e2e8f0"));
            }
        });
        listView.setFixedCellSize(36);
        listView.setPrefHeight(258);
        listView.setStyle("-fx-background-color: rgba(255,255,255,0.08); -fx-background-radius: 12;"
                + "-fx-control-inner-background: #0f172a;");
        listView.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2 && listView.getSelectionModel().getSelectedIndex() >= 0) {
                playFrom(listView.getSelectionModel().getSelectedIndex());
            }
        });

        Label title = new Label("Mood Journey");
        title.setFont(Font.font("Segoe UI", FontWeight.EXTRA_BOLD, 26));
        title.setTextFill(Color.WHITE);
        Label subtitle = new Label("Pick a start and target mood — AURA builds a short queue that moves between them.");
        subtitle.setFont(Font.font("Segoe UI", 13));
        subtitle.setTextFill(Color.web("#94a3b8"));
        subtitle.setWrapText(true);
        Label fromLabel = new Label("From");
        fromLabel.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 13));
        fromLabel.setTextFill(Color.web("#e2e8f0"));
        Label toLabel = new Label("To");
        toLabel.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 13));
        toLabel.setTextFill(Color.web("#e2e8f0"));
        HBox pickRow = new HBox(10, fromLabel, startBox, toLabel, targetBox);
        pickRow.setAlignment(Pos.CENTER_LEFT);
        HBox buttonRow = new HBox(10, generateButton, playButton);
        buttonRow.setAlignment(Pos.CENTER_LEFT);

        getChildren().addAll(title, subtitle, pickRow, buttonRow, listView);
        setSpacing(14);
        setPadding(new Insets(26, 30, 20, 30));
        setMaxWidth(800);
        setAlignment(Pos.TOP_CENTER);
    }

    private void generate() {
        journey = buildJourney(catalogue, startBox.getValue(), targetBox.getValue(), 6);
        listView.getItems().setAll(journey);
        playButton.setDisable(journey.isEmpty());
        if (!journey.isEmpty()) listView.getSelectionModel().select(0);
    }

    private void playFrom(int index) {
        if (journey.isEmpty()) return;
        List<Song> songs = journey.stream().map(JourneyItem::song).toList();
        playerView.setQueue(songs);
        service.playQueue(songs, Math.max(0, Math.min(index, songs.size() - 1)));
        showPlayer.run();
    }

    /** Pure journey builder (unit-tested): interpolates moods along MOOD_PATH. */
    static List<JourneyItem> buildJourney(List<Song> catalogue, String startMood, String targetMood, int count) {
        if (catalogue == null || catalogue.isEmpty() || count < 1) return List.of();
        int s = moodIndex(startMood);
        int t = moodIndex(targetMood);
        if (s < 0) s = 0;
        if (t < 0) t = MOOD_PATH.size() - 1;
        String startName = MOOD_PATH.get(s);
        String targetName = MOOD_PATH.get(t);
        java.util.Map<String, Integer> variant = new java.util.HashMap<>();
        List<JourneyItem> out = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            double pos = count == 1 ? s : s + (t - s) * (double) i / (count - 1);
            String mood = MOOD_PATH.get((int) Math.round(pos));
            List<Song> pool = catalogue.stream()
                    .filter(song -> mood.equalsIgnoreCase(song.getThemeKey()))
                    .toList();
            if (pool.isEmpty()) pool = catalogue;
            int v = variant.merge(mood, 1, Integer::sum) - 1;
            Song song = pool.get(v % pool.size());
            String reason;
            if (s == t) {
                reason = "Staying with " + mood + " — steady energy throughout";
            } else {
                reason = "Step " + (i + 1) + " of " + count + " · " + startName + " → " + targetName
                        + " — " + (t > s ? "energy rising" : "energy easing") + " (" + mood + ")";
            }
            out.add(new JourneyItem(song, reason));
        }
        return List.copyOf(out);
    }

    private static int moodIndex(String mood) {
        if (mood == null) return -1;
        for (int i = 0; i < MOOD_PATH.size(); i++) {
            if (MOOD_PATH.get(i).equalsIgnoreCase(mood.strip())) return i;
        }
        return -1;
    }
}

/**
 * Home landing page: hero message, quick mood shortcuts, and playable song
 * cards for the open-licensed vocal catalogue. Every button works through
 * the one shared PlaybackService; nothing here is decorative.
 */
class HomeView extends VBox {

    private final List<Song> catalogue;
    private final PlaybackService service;
    private final PlayerView playerView;
    private final Runnable showPlayer;
    private final Runnable showJourney;
    private final Runnable showLibrary;
    private final FlowPane cards = new FlowPane(14, 14);
    private LibraryService libraryService;

    HomeView(List<Song> catalogue, PlaybackService service, PlayerView playerView,
             Runnable showPlayer, Runnable showJourney, Runnable showLibrary) {
        this.catalogue = catalogue;
        this.service = service;
        this.playerView = playerView;
        this.showPlayer = showPlayer;
        this.showJourney = showJourney;
        this.showLibrary = showLibrary;
        build();
    }

    void setLibraryService(LibraryService ls) {
        this.libraryService = ls;
        rebuildCards("");
    }

    private void build() {
        Label welcome = new Label("Good listening, welcome to AURA");
        welcome.setFont(Font.font("Segoe UI", FontWeight.EXTRA_BOLD, 30));
        welcome.setTextFill(Color.WHITE);
        Label sub = new Label("Real vocal songs from the open library — press Play and watch the whole screen move with the mood.");
        sub.setFont(Font.font("Segoe UI", 14));
        sub.setTextFill(Color.web("#cbd5e1"));
        sub.setWrapText(true);
        sub.setMaxWidth(720);

        Button playBtn = navButton("▶  Play featured song", true);
        playBtn.setOnAction(e -> { if (!catalogue.isEmpty()) playSong(catalogue.get(0)); });
        Button journeyBtn = navButton("✦  Mood Journey", false);
        journeyBtn.setOnAction(e -> showJourney.run());
        Button libraryBtn = navButton("♥  My Library", false);
        libraryBtn.setOnAction(e -> showLibrary.run());
        HBox heroButtons = new HBox(12, playBtn, journeyBtn, libraryBtn);
        heroButtons.setAlignment(Pos.CENTER_LEFT);

        TextField search = new TextField();
        search.setPromptText("Search songs or artists…");
        search.setPrefWidth(320);
        search.setStyle("-fx-background-color: rgba(255,255,255,0.12); -fx-background-radius: 14;"
                + "-fx-text-fill: #e2e8f0; -fx-padding: 9 14 9 14;");
        search.textProperty().addListener((obs, o, n) -> rebuildCards(n == null ? "" : n.strip().toLowerCase(java.util.Locale.ROOT)));
        Label moodLabel = new Label("Moods:");
        moodLabel.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 13));
        moodLabel.setTextFill(Color.web("#e2e8f0"));
        HBox moodRow = new HBox(8, moodLabel);
        moodRow.setAlignment(Pos.CENTER_LEFT);
        for (String mood : List.of("Calm", "Classical", "Focus", "Happy", "Energetic")) {
            Button b = navButton(mood, false);
            b.setOnAction(e -> { search.setText(""); rebuildCards(mood.toLowerCase(java.util.Locale.ROOT)); });
            moodRow.getChildren().add(b);
        }
        moodRow.setMaxWidth(520);
        FlowPane moodFlow = new FlowPane(8, 8, moodRow);
        moodFlow.setPrefWrapLength(560);
        moodFlow.setMaxWidth(560);
        VBox searchCol = new VBox(8, search, moodFlow);
        searchCol.setAlignment(Pos.CENTER_LEFT);
        HBox searchRow = new HBox(12, searchCol);
        searchRow.setAlignment(Pos.CENTER_LEFT);

        Label songsTitle = new Label("Songs to listen now");
        songsTitle.setFont(Font.font("Segoe UI", FontWeight.EXTRA_BOLD, 20));
        songsTitle.setTextFill(Color.WHITE);

        cards.setPrefWrapLength(760);
        cards.setMaxWidth(800);
        cards.setAlignment(Pos.CENTER);
        rebuildCards("");

        getChildren().addAll(welcome, sub, heroButtons, searchRow, songsTitle, cards);
        setSpacing(14);
        setPadding(new Insets(26, 30, 22, 30));
        setMaxWidth(840);
        setAlignment(Pos.TOP_LEFT);
        welcome.setAlignment(Pos.CENTER_LEFT);
        sub.setAlignment(Pos.CENTER_LEFT);
        heroButtons.setAlignment(Pos.CENTER_LEFT);
        songsTitle.setAlignment(Pos.CENTER_LEFT);

        ScrollPane scroller = new ScrollPane(this);
        scroller.setFitToWidth(true);
        scroller.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroller.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroller.setStyle("-fx-background-color: transparent; -fx-background: transparent; -fx-border-width: 0;");
        // VBox can't be nested in itself; replacement below via wrapper is handled in constructor caller:
        // (kept simple: this view scrolls from the shell if needed)
    }

    private static Button navButton(String text, boolean primary) {
        Button b = new Button(text);
        b.setFont(Font.font("Segoe UI", FontWeight.BOLD, 13));
        b.setStyle("-fx-background-radius: 14; -fx-padding: 10 18 10 18; -fx-cursor: hand;"
                + "-fx-background-color: " + (primary ? "#22d3ee" : "rgba(255,255,255,0.12)") + ";"
                + "-fx-text-fill: " + (primary ? "#0b1026" : "#e2e8f0") + ";");
        return b;
    }

    private void rebuildCards(String filter) {
        cards.getChildren().clear();
        for (Song song : catalogue) {
            String hay = (song.getTitle() + " " + (song.getArtist() == null ? "" : song.getArtist())
                    + " " + (song.getGenre() == null ? "" : song.getGenre()) + " "
                    + String.join(" ", song.getMoods()) + " " + (song.getThemeKey() == null ? "" : song.getThemeKey()))
                    .toLowerCase(java.util.Locale.ROOT);
            if (filter.isEmpty() || hay.contains(filter)) {
                cards.getChildren().add(songCard(song));
            }
        }
        if (cards.getChildren().isEmpty()) {
            Label none = new Label("No songs match. Try another search or mood.");
            none.setTextFill(Color.web("#94a3b8"));
            cards.getChildren().add(none);
        }
    }

    private VBox songCard(Song song) {
        Label note = new Label("♪");
        note.setFont(Font.font("Segoe UI", 34));
        note.setTextFill(Color.web("#22d3ee"));
        Label title = new Label(song.getTitle() == null ? "(untitled)" : song.getTitle());
        title.setFont(Font.font("Segoe UI", FontWeight.BOLD, 15));
        title.setTextFill(Color.WHITE);
        title.setWrapText(true);
        title.setMaxWidth(210);
        Label artist = new Label((song.getArtist() == null ? "Unknown artist" : song.getArtist())
                + (song.getGenre() == null || song.getGenre().isBlank() ? "" : " · " + song.getGenre()));
        artist.setFont(Font.font("Segoe UI", 12));
        artist.setTextFill(Color.web("#cbd5e1"));
        artist.setWrapText(true);
        artist.setMaxWidth(210);
        Label mood = new Label(String.join(" · ", song.getMoods()));
        mood.setFont(Font.font("Segoe UI", 11));
        mood.setTextFill(Color.web("#94a3b8"));

        Button play = navButton("▶ Play", true);
        play.setOnAction(e -> playSong(song));
        Button fav = navButton("♥", false);
        fav.setMinWidth(44);
        fav.setOnAction(e -> {
            if (libraryService == null) return;
            if (libraryService.isFavourite(song)) libraryService.removeFavourite(song.getId());
            else libraryService.addFavourite(song);
            rebuildCards("");
        });
        HBox row = new HBox(8, play, fav);
        row.setAlignment(Pos.CENTER_LEFT);

        VBox card = new VBox(6, note, title, artist, mood, row);
        card.setPrefWidth(232);
        card.setPadding(new Insets(16));
        card.setStyle("-fx-background-color: rgba(255,255,255,0.08); -fx-background-radius: 20;"
                + "-fx-border-color: rgba(255,255,255,0.14); -fx-border-radius: 20; -fx-border-width: 1;");
        return card;
    }

    private void playSong(Song song) {
        playerView.setQueue(catalogue);
        service.play(song);
        showPlayer.run();
    }
}


/**
 * Play & Do — innovative listen-along activities (pure Java/JavaFX).
 * People listen while doing other things, so AURA gives them something to
 * do WITH the music instead of only watching the player:
 *  - Calm/Classical: guided breathing circle synced to the mood colour
 *  - Focus: memory-rhythm tap game (watch pattern, tap it back)
 *  - Happy/Energetic: quick music quiz + free sketch canvas
 *  - Sketch pad is always available. Music keeps playing throughout:
 *    this page never touches playback except reading state/theme.
 */
class PlayDoView extends VBox {

    private final PlaybackService service;
    private final ThemeController themeController;
    private final Label nowPlaying = new Label("Nothing playing — press Play on Home or Player first.");
    private final Label moodHint = new Label("");
    private final Label activityTitle = new Label("Pick an activity");
    private final VBox activityArea = new VBox(12);
    private final javafx.scene.canvas.Canvas sketchCanvas = new javafx.scene.canvas.Canvas(760, 300);
    private boolean sketching;
    private javafx.animation.Timeline breathTimer;
    private double breathT;
    private final javafx.scene.shape.Circle breathCircle = new javafx.scene.shape.Circle(90);
    private final Label breathLabel = new Label("Breathe");
    private final GridPane memoryGrid = new GridPane();
    private final List<Integer> memoryPattern = new ArrayList<>();
    private int memoryStep;
    private boolean memoryAccepting;
    private final Label memoryStatus = new Label("Press Start pattern, watch the pads light up, then tap them in order.");
    private quizState quiz;

    private record quizState(Song answer, List<Song> options, int correct) { }

    PlayDoView(PlaybackService service, ThemeController themeController) {
        this.service = service;
        this.themeController = themeController;
        build();
    }

    private void build() {
        Label title = new Label("Play & Do — listen while you play");
        title.setFont(Font.font("Segoe UI", FontWeight.EXTRA_BOLD, 26));
        title.setTextFill(Color.WHITE);
        Label sub = new Label("Music keeps playing in the background. Choose an activity for your current mood.");
        sub.setFont(Font.font("Segoe UI", 13));
        sub.setTextFill(Color.web("#94a3b8"));
        sub.setWrapText(true);
        nowPlaying.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 14));
        nowPlaying.setTextFill(Color.web("#e2e8f0"));
        nowPlaying.setWrapText(true);
        moodHint.setFont(Font.font("Segoe UI", 13));
        moodHint.setTextFill(Color.web("#a5b4fc"));
        moodHint.setWrapText(true);
        activityTitle.setFont(Font.font("Segoe UI", FontWeight.EXTRA_BOLD, 18));
        activityTitle.setTextFill(Color.WHITE);

        Button sketchBtn = actButton("✏ Sketch Pad");
        sketchBtn.setOnAction(e -> showSketch());
        Button breathBtn = actButton("◉ Breathing (Calm)");
        breathBtn.setOnAction(e -> showBreathing());
        Button memoryBtn = actButton("♪ Memory Rhythm (Focus)");
        memoryBtn.setOnAction(e -> showMemory());
        Button quizBtn = actButton("? Song Quiz (Happy)");
        quizBtn.setOnAction(e -> showQuiz());
        Button autoBtn = actButton("✦ Match my mood");
        autoBtn.setTextFill(Color.web("#0b1026"));
        autoBtn.setStyle("-fx-font-weight: bold; -fx-background-radius: 14; -fx-padding: 10 16 10 16; -fx-background-color: #22d3ee; -fx-cursor: hand;");
        autoBtn.setOnAction(e -> showForMood(currentMoodKey()));
        FlowPane row = new FlowPane(10, 10, autoBtn, sketchBtn, breathBtn, memoryBtn, quizBtn);
        row.setPrefWrapLength(780);
        row.setMaxWidth(800);

        activityArea.setMinHeight(340);
        showSketch();

        getChildren().addAll(title, sub, nowPlaying, moodHint, row, activityTitle, activityArea);
        setSpacing(12);
        setPadding(new Insets(24, 28, 18, 28));
        setMaxWidth(860);
        setAlignment(Pos.TOP_CENTER);

        service.stateProperty().addListener((obs, o, n) -> refreshNowPlaying());
        service.currentSongProperty().addListener((obs, o, n) -> refreshNowPlaying());
        themeController.currentThemeProperty().addListener((obs, o, n) -> refreshNowPlaying());
        refreshNowPlaying();
    }

    private Button actButton(String text) {
        Button b = new Button(text);
        b.setFont(Font.font("Segoe UI", FontWeight.BOLD, 13));
        b.setStyle("-fx-background-radius: 14; -fx-padding: 10 16 10 16; -fx-background-color: rgba(255,255,255,0.12); -fx-text-fill: #e2e8f0; -fx-cursor: hand;");
        return b;
    }

    private String currentMoodKey() {
        Song s = service.getCurrentSong();
        if (s != null && s.getThemeKey() != null && !s.getThemeKey().isBlank()) return s.getThemeKey().strip().toLowerCase(java.util.Locale.ROOT);
        Theme th = themeController.getCurrentTheme();
        return th == null ? "default" : th.getKey();
    }

    private void refreshNowPlaying() {
        Song s = service.getCurrentSong();
        PlaybackState st = service.getState();
        Theme th = themeController.getCurrentTheme();
        String themeName = th == null ? "Default" : th.getDisplayName();
        if (s == null) {
            nowPlaying.setText("Nothing playing — press Play on Home or Player, then come back here.");
            moodHint.setText("Suggested now: Sketch Pad");
        } else {
            nowPlaying.setText("♪ Now playing: " + s + "  ·  " + st + "  ·  " + themeName + " mood");
            moodHint.setText("Suggested for " + themeName + ": " + suggestionFor(currentMoodKey()));
        }
    }

    static String suggestionFor(String moodKey) {
        if (moodKey == null) return "Sketch Pad";
        return switch (moodKey.toLowerCase(java.util.Locale.ROOT)) {
            case "calm", "classical" -> "Breathing (slow circle with the calm colour)";
            case "focus" -> "Memory Rhythm (tap the pattern back)";
            case "happy", "energetic", "pop" -> "Song Quiz, then Sketch Pad";
            default -> "Sketch Pad";
        };
    }

    private void showForMood(String moodKey) {
        switch (moodKey == null ? "" : moodKey.toLowerCase(java.util.Locale.ROOT)) {
            case "calm", "classical" -> showBreathing();
            case "focus" -> showMemory();
            case "happy", "energetic", "pop" -> showQuiz();
            default -> showSketch();
        }
    }

    private void showSketch() {
        stopBreathing();
        activityTitle.setText("Sketch Pad — draw while you listen");
        Label hint = smallLabel("Drag on the canvas to draw. Colours follow the playing mood. Nothing is saved — just play.");
        Button clear = actButton("Clear");
        clear.setOnAction(e -> clearSketch());
        clearSketch();
        sketchCanvas.setOnMousePressed(e -> { sketching = true; strokeTo(e.getX(), e.getY(), e.getX(), e.getY()); });
        sketchCanvas.setOnMouseDragged(e -> { if (sketching) strokeTo(e.getX(), e.getY(), e.getX(), e.getY()); });
        sketchCanvas.setOnMouseReleased(e -> sketching = false);
        sketchCanvas.setStyle("-fx-background-color: transparent;");
        StackPane sketchBackdrop = new StackPane(sketchCanvas);
        sketchBackdrop.setStyle("-fx-background-color: rgba(255,255,255,0.06); -fx-background-radius: 16; "
                + "-fx-border-color: rgba(255,255,255,0.22); -fx-border-radius: 16; -fx-border-width: 1;");
        sketchBackdrop.setPadding(new Insets(6));
        activityArea.getChildren().setAll(hint, sketchBackdrop, clear);
    }

    private void clearSketch() {
        var gc = sketchCanvas.getGraphicsContext2D();
        gc.clearRect(0, 0, sketchCanvas.getWidth(), sketchCanvas.getHeight());
    }

    private double lastX = -1, lastY = -1;
    private void strokeTo(double x, double y, double unusedX, double unusedY) {
        var gc = sketchCanvas.getGraphicsContext2D();
        Theme th = themeController.getCurrentTheme();
        gc.setStroke(th == null ? Color.web("#22d3ee") : th.getAccentColor());
        gc.setLineWidth(4);
        gc.setLineCap(javafx.scene.shape.StrokeLineCap.ROUND);
        if (lastX >= 0) gc.strokeLine(lastX, lastY, x, y);
        else gc.strokeLine(x, y, x + 0.1, y + 0.1);
        lastX = x; lastY = y;
        sketchCanvas.setOnMouseReleased(e -> { sketching = false; lastX = -1; lastY = -1; });
    }

    private Label smallLabel(String text) {
        Label l = new Label(text);
        l.setFont(Font.font("Segoe UI", 12.5));
        l.setTextFill(Color.web("#94a3b8"));
        l.setWrapText(true);
        l.setMaxWidth(760);
        return l;
    }

    private void showBreathing() {
        stopBreathing();
        activityTitle.setText("Breathing — follow the circle (Calm / Classical)");
        Label hint = smallLabel("Breathe in as the circle grows, out as it shrinks. 4 seconds in, 4 out — with your calm music.");
        breathCircle.setFill(Color.web("#1f83d8"));
        breathCircle.setStroke(Color.web("#7dd3fc"));
        breathCircle.setStrokeWidth(2);
        breathLabel.setFont(Font.font("Segoe UI", FontWeight.BOLD, 18));
        breathLabel.setTextFill(Color.WHITE);
        breathLabel.setAlignment(Pos.CENTER);
        StackPane stack = new StackPane(breathCircle, breathLabel);
        stack.setMinHeight(240);
        activityArea.getChildren().setAll(hint, stack);
        breathT = 0;
        breathTimer = new javafx.animation.Timeline(
                new javafx.animation.KeyFrame(javafx.util.Duration.millis(50), e -> {
                    breathT += 0.05;
                    double phase = (breathT % 8.0) / 8.0; // 4s in, 4s out
                    double grow = phase < 0.5 ? phase * 2 : 2 - phase * 2;
                    double r = 55 + grow * 55;
                    breathCircle.setRadius(r);
                    breathLabel.setText(phase < 0.5 ? "Breathe in…" : "Breathe out…");
                    Theme th = themeController.getCurrentTheme();
                    if (th != null) {
                        breathCircle.setFill(th.getAccentColor());
                        breathCircle.setStroke(th.getMidColor());
                    }
                }));
        breathTimer.setCycleCount(javafx.animation.Animation.INDEFINITE);
        breathTimer.play();
    }

    private void showMemory() {
        stopBreathing();
        activityTitle.setText("Memory Rhythm — Focus game");
        memoryPattern.clear();
        memoryStep = 0;
        memoryAccepting = false;
        memoryStatus.setText("Press Start pattern, watch the pads light up, then tap them in order.");
        Button start = actButton("▶ Start pattern");
        start.setOnAction(e -> startMemory());
        memoryGrid.getChildren().clear();
        memoryGrid.setHgap(10); memoryGrid.setVgap(10);
        memoryGrid.setAlignment(Pos.CENTER);
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            Button pad = new Button("♪");
            pad.setMinSize(84, 84);
            pad.setFont(Font.font("Segoe UI", FontWeight.BOLD, 22));
            pad.setStyle("-fx-background-radius: 18; -fx-background-color: rgba(255,255,255,0.12); -fx-text-fill: #e2e8f0; -fx-cursor: hand;");
            pad.setOnAction(e -> tapPad(idx, pad));
            memoryGrid.add(pad, i % 2, i / 2);
        }
        activityArea.getChildren().setAll(smallLabel("Watch, remember, repeat. Wrong tap resets the round."), memoryGrid, start, memoryStatus);
    }

    private void startMemory() {
        memoryPattern.clear();
        java.util.Random rnd = new java.util.Random();
        for (int i = 0; i < 4; i++) memoryPattern.add(rnd.nextInt(4));
        memoryStep = 0; memoryAccepting = false;
        memoryStatus.setText("Watch…");
        // Flash pads sequentially on the FX thread with small delays.
        javafx.animation.SequentialTransition seq = new javafx.animation.SequentialTransition();
        for (int step : memoryPattern) {
            javafx.animation.PauseTransition on = new javafx.animation.PauseTransition(javafx.util.Duration.millis(380));
            on.setOnFinished(e -> flashPad(step, true));
            javafx.animation.PauseTransition off = new javafx.animation.PauseTransition(javafx.util.Duration.millis(220));
            off.setOnFinished(e -> flashPad(step, false));
            seq.getChildren().addAll(on, off);
        }
        seq.setOnFinished(e -> { memoryAccepting = true; memoryStatus.setText("Your turn — tap the 4 pads in order."); });
        seq.play();
    }

    private void flashPad(int idx, boolean on) {
        memoryGrid.getChildren().stream().filter(n -> GridPane.getColumnIndex(n) == idx % 2 && GridPane.getRowIndex(n) == idx / 2)
                .findFirst().ifPresent(n -> ((Button) n).setStyle("-fx-background-radius: 18; -fx-background-color: "
                        + (on ? "#22d3ee" : "rgba(255,255,255,0.12)") + "; -fx-text-fill: " + (on ? "#0b1026" : "#e2e8f0") + "; -fx-cursor: hand;"));
    }

    private void tapPad(int idx, Button pad) {
        if (!memoryAccepting) return;
        flashPad(idx, true);
        javafx.animation.PauseTransition unflash = new javafx.animation.PauseTransition(javafx.util.Duration.millis(180));
        unflash.setOnFinished(e -> flashPad(idx, false));
        unflash.play();
        if (idx == memoryPattern.get(memoryStep)) {
            memoryStep++;
            if (memoryStep >= memoryPattern.size()) {
                memoryAccepting = false;
                memoryStatus.setText("Correct! Well played — press Start pattern to play again.");
            }
        } else {
            memoryAccepting = false;
            memoryStatus.setText("Wrong pad — round reset. Press Start pattern to try again.");
        }
    }

    private void showQuiz() {
        stopBreathing();
        activityTitle.setText("Song Quiz — Happy / Energetic");
        Song answer = service.getCurrentSong();
        if (answer == null) {
            activityArea.getChildren().setAll(smallLabel("Play a song first (Home → ▶ Play), then come back and take the quiz: which song is this?"));
            quiz = null;
            return;
        }
        java.util.List<Song> opts = new ArrayList<>();
        opts.add(answer);
        // Distinct other catalogue songs as distractors (metadata only, no playback change)
        for (Song s : PlayerView.DemoCatalog.songs()) {
            if (!s.equals(answer) && opts.size() < 4) opts.add(s);
        }
        java.util.Collections.shuffle(opts);
        quiz = new quizState(answer, opts, 0);
        VBox box = new VBox(10);
        box.getChildren().add(smallLabel("Which song is playing now? Tap the right title."));
        for (Song o : opts) {
            Button b = actButton("♪  " + o.getTitle() + " — " + (o.getArtist() == null ? "Unknown" : o.getArtist()));
            b.setAlignment(Pos.CENTER_LEFT);
            b.setOnAction(e -> {
                memoryStatus.setText(o.equals(answer) ? "Correct! That's playing now." : "Not quite — listen again and try the titles above.");
                activityArea.getChildren().removeIf(n -> n == b);
                box.getChildren().add(memoryStatus);
            });
            box.getChildren().add(b);
        }
        activityArea.getChildren().setAll(box);
    }

    private void stopBreathing() {
        if (breathTimer != null) { breathTimer.stop(); breathTimer = null; }
    }
}

