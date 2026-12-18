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
import aura.model.Song;
import aura.model.Song.CacheStatus;
import aura.service.PlaybackService;
import aura.service.PlaybackService.PlaybackState;
import aura.theme.ThemeService;
import aura.ui.PlayerView;
import aura.ui.MoodJourneyView;
import aura.ui.HomeView;
import aura.activity.PlayDoView;

/**
 * AURA desktop entry point. Creates the single shared {@link PlaybackService} and
 * {@link ThemeController} and injects them into {@link PlayerView}; no other
 * component creates its own MediaPlayer.
 *
 * <p>Pass {@code --play-first} to auto-play the first queue track shortly after launch.
 */
public class AuraPlayerApp extends Application {

    private PlaybackService playbackService;
    private PlayDoView playDoView;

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
        aura.store.NotesStore notesStore = new aura.store.NotesStore(Path.of("data"));
        aura.activity.GalleryStore galleryStore = new aura.activity.GalleryStore(Path.of("data"));

        // 3) Player UI (reusable view)
        PlayerView playerView = new PlayerView(playbackService, themeController);
        playerView.setQueue(queue);
        playerView.setLibraryService(libraryService);
        playerView.setNotesStore(notesStore);

        // 4) Pages: Home, Player, Mood Journey, My Library (one shared PlaybackService)
        Runnable[] showPlayer = { () -> { } };
        Runnable[] showHome = { () -> { } };
        Runnable[] showJourney = { () -> { } };
        Runnable[] showLibrary = { () -> { } };
        Runnable[] showGallery = { () -> { } };
        LibraryView libraryView = new LibraryView(libraryService, historyService, playbackService, () -> showPlayer[0].run());
        MoodJourneyView journeyView = new MoodJourneyView(queue, playbackService, playerView, () -> showPlayer[0].run());
        playDoView = new PlayDoView(playbackService, themeController);
        playDoView.setGalleryStore(galleryStore);
        aura.ui.GalleryView galleryView = new aura.ui.GalleryView(galleryStore);
        playDoView.setOnArtworkSaved(galleryView::refresh);
        HomeView homeView = new HomeView(queue, playbackService, playerView,
                () -> showPlayer[0].run(), () -> showJourney[0].run(), () -> showLibrary[0].run());
        homeView.setLibraryService(libraryService);
        playbackService.stateProperty().addListener((obs, o, n) -> {
            if (n == PlaybackState.PLAYING) {
                Platform.runLater(libraryView::refresh);
            }
        });

        javafx.scene.layout.StackPane pages = new javafx.scene.layout.StackPane(homeView, playerView, journeyView, playDoView, libraryView, galleryView);
        Button homeBtn = new Button("Home");
        Button playerBtn = new Button("Player");
        Button journeyBtn = new Button("Mood Journey");
        Button playDoBtn = new Button("Play & Do");
        Button libraryBtn = new Button("My Library");
        Button galleryBtn = new Button("My Artwork");
        Button[] navButtons = { homeBtn, playerBtn, journeyBtn, playDoBtn, libraryBtn, galleryBtn };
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
            if (idx == 5) galleryView.refresh();
            // Leaving Play & Do must stop its AnimationTimers (breathing, pace dot).
            if (idx != 3) playDoView.stopActivities();
        };
        showHome[0] = () -> showPage.accept(0);
        showPlayer[0] = () -> showPage.accept(1);
        showJourney[0] = () -> showPage.accept(2);
        showLibrary[0] = () -> showPage.accept(4);
        showGallery[0] = () -> showPage.accept(5);
        homeBtn.setOnAction(e -> showPage.accept(0));
        playerBtn.setOnAction(e -> showPage.accept(1));
        journeyBtn.setOnAction(e -> showPage.accept(2));
        playDoBtn.setOnAction(e -> showPage.accept(3));
        libraryBtn.setOnAction(e -> showPage.accept(4));
        galleryBtn.setOnAction(e -> showPage.accept(5));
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
                    case "gallery", "artwork" -> 5;
                    default -> 0;
                };
            }
        }
        if (playFirst && startPage == 0 && params.stream().noneMatch(p -> p.startsWith("--page="))) {
            startPage = 1;
        }
        final int initialPage = startPage;
        showPage.accept(initialPage);
        // Optional demo launch: --activity=along opens Draw Along on the Play & Do
        // page (used for screenshots/the demo script; harmless in normal use).
        for (String p : params) {
            if (p.equals("--activity=along")) {
                showPage.accept(3);
                playDoView.openDrawAlong();
            }
        }

        Label logo = new Label("AURA");
        logo.setFont(Font.font("Segoe UI", javafx.scene.text.FontWeight.EXTRA_BOLD, 26));
        logo.setTextFill(Color.web("#22d3ee"));
        Label logoSub = new Label("Your Personal Soundspace");
        logoSub.setFont(Font.font("Segoe UI", 11));
        logoSub.setTextFill(Color.web("#94a3b8"));
        VBox sidebar = new VBox(10, logo, logoSub, homeBtn, playerBtn, journeyBtn, playDoBtn, libraryBtn, galleryBtn);
        sidebar.setPrefWidth(190);
        sidebar.setPadding(new Insets(20, 16, 16, 16));
        sidebar.setStyle("-fx-background-color: rgba(255,255,255,0.04);"
                + "-fx-border-color: rgba(255,255,255,0.10); -fx-border-width: 0 1 0 0;");

        BorderPane root = new BorderPane();
        root.setLeft(sidebar);
        root.setCenter(pages);

        // ---- Mini-player: compact transport visible on every page ----
        Label miniTitle = new Label("Nothing playing — choose a song to start");
        miniTitle.setMaxWidth(320);
        miniTitle.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 13));
        miniTitle.setTextFill(Color.web("#e2e8f0"));
        miniTitle.setOnMouseClicked(e -> showPlayer[0].run());
        Button miniPrev = new Button("⏮");
        Button miniPlay = new Button("▶");
        Button miniNext = new Button("⏭");
        javafx.scene.control.ProgressBar miniProgress = new javafx.scene.control.ProgressBar(0);
        miniProgress.setPrefWidth(240);
        Label miniTime = new Label("0:00 / 0:00");
        miniTime.setFont(Font.font("Segoe UI", 12));
        miniTime.setTextFill(Color.web("#94a3b8"));
        String miniBtnStyle = "-fx-background-color: rgba(255,255,255,0.12); -fx-text-fill: #e2e8f0;"
                + " -fx-background-radius: 18; -fx-cursor: hand; -fx-font-size: 13; -fx-padding: 4 12 4 12;";
        for (Button b : new Button[]{miniPrev, miniPlay, miniNext}) b.setStyle(miniBtnStyle);
        miniPlay.setMinWidth(74);
        HBox mini = new HBox(10, miniTitle, miniPrev, miniPlay, miniNext, miniProgress, miniTime);
        mini.setAlignment(javafx.geometry.Pos.CENTER);
        mini.setPadding(new Insets(8, 16, 6, 16));
        mini.setStyle("-fx-background-color: rgba(255,255,255,0.05);"
                + " -fx-border-color: rgba(255,255,255,0.12); -fx-border-width: 1 0 0 0;");
        HBox.setHgrow(miniTitle, Priority.ALWAYS);
        miniPrev.setOnAction(e -> playbackService.prev());
        miniNext.setOnAction(e -> playbackService.next());
        miniPlay.setOnAction(e -> playbackService.togglePlayPause());

        playbackService.currentSongProperty().addListener((obs, o, n) -> miniTitle.setText(
                n == null ? "Nothing playing — choose a song to start"
                        : n.getTitle() + (n.getArtist() == null || n.getArtist().isBlank() ? "" : " — " + n.getArtist())));
        playbackService.stateProperty().addListener((obs, o, n) ->
                miniPlay.setText(n == PlaybackState.PLAYING ? "⏸" : "▶"));
        Runnable updateMiniProgress = () -> {
            Duration dur = playbackService.durationProperty().get();
            Duration cur = playbackService.currentTimeProperty().get();
            double total = dur == null || dur.equals(Duration.UNKNOWN) ? 0 : Math.max(0, dur.toSeconds());
            double pos = cur == null ? 0 : Math.max(0, cur.toSeconds());
            miniProgress.setProgress(total > 0 ? Math.min(1, pos / total) : 0);
            miniTime.setText(mss(pos) + " / " + mss(total));
        };
        playbackService.currentTimeProperty().addListener((obs, o, n) -> updateMiniProgress.run());
        playbackService.durationProperty().addListener((obs, o, n) -> updateMiniProgress.run());

        Label footer = new Label("JavaFX MediaPlayer - Real playback - Playback-synchronised themes");
        footer.setFont(Font.font("Segoe UI", 11));
        footer.setTextFill(Color.web("#94a3b8"));
        footer.setAlignment(javafx.geometry.Pos.CENTER);
        VBox footerBox = new VBox(footer);
        footerBox.setAlignment(javafx.geometry.Pos.CENTER);
        footerBox.setPadding(new Insets(2, 0, 8, 0));
        root.setBottom(new VBox(mini, footerBox));
        root.setStyle("-fx-background-color: #0b1026;");

        Scene scene = new Scene(root, 980, 730);

        // ---- Keyboard shortcuts (documented in the README) ----
        // Space = play/pause (ignored while typing or when a button has focus),
        // Ctrl+←/→ = prev/next, Ctrl+↑/↓ = volume, Ctrl+S = shuffle,
        // Ctrl+T = repeat cycle, Ctrl+F = focus the Home search box.
        scene.getAccelerators().put(new javafx.scene.input.KeyCodeCombination(javafx.scene.input.KeyCode.SPACE), () -> {
            javafx.scene.Node focus = scene.getFocusOwner();
            if (focus instanceof TextInputControl || focus instanceof javafx.scene.control.ButtonBase) return;
            playbackService.togglePlayPause();
        });
        scene.getAccelerators().put(new javafx.scene.input.KeyCodeCombination(javafx.scene.input.KeyCode.RIGHT,
                javafx.scene.input.KeyCombination.CONTROL_DOWN), () -> playbackService.next());
        scene.getAccelerators().put(new javafx.scene.input.KeyCodeCombination(javafx.scene.input.KeyCode.LEFT,
                javafx.scene.input.KeyCombination.CONTROL_DOWN), () -> playbackService.prev());
        scene.getAccelerators().put(new javafx.scene.input.KeyCodeCombination(javafx.scene.input.KeyCode.UP,
                javafx.scene.input.KeyCombination.CONTROL_DOWN),
                () -> playbackService.setVolume(playbackService.getVolume() + 0.05));
        scene.getAccelerators().put(new javafx.scene.input.KeyCodeCombination(javafx.scene.input.KeyCode.DOWN,
                javafx.scene.input.KeyCombination.CONTROL_DOWN),
                () -> playbackService.setVolume(playbackService.getVolume() - 0.05));
        scene.getAccelerators().put(new javafx.scene.input.KeyCodeCombination(javafx.scene.input.KeyCode.S,
                javafx.scene.input.KeyCombination.CONTROL_DOWN),
                () -> playbackService.setShuffle(!playbackService.isShuffle()));
        scene.getAccelerators().put(new javafx.scene.input.KeyCodeCombination(javafx.scene.input.KeyCode.T,
                javafx.scene.input.KeyCombination.CONTROL_DOWN),
                () -> playbackService.cycleRepeat());
        scene.getAccelerators().put(new javafx.scene.input.KeyCodeCombination(javafx.scene.input.KeyCode.F,
                javafx.scene.input.KeyCombination.CONTROL_DOWN), () -> {
            showHome[0].run();
            Platform.runLater(homeView::focusSearch);
        });
        // Sketch Studio undo/redo (no-op unless the studio is open; text fields keep native undo).
        scene.getAccelerators().put(new javafx.scene.input.KeyCodeCombination(javafx.scene.input.KeyCode.Z,
                javafx.scene.input.KeyCombination.CONTROL_DOWN), () -> {
            if (scene.getFocusOwner() instanceof TextInputControl) return;
            playDoView.undoSketch();
        });
        scene.getAccelerators().put(new javafx.scene.input.KeyCodeCombination(javafx.scene.input.KeyCode.Y,
                javafx.scene.input.KeyCombination.CONTROL_DOWN), () -> {
            if (scene.getFocusOwner() instanceof TextInputControl) return;
            playDoView.redoSketch();
        });
        scene.getAccelerators().put(new javafx.scene.input.KeyCodeCombination(javafx.scene.input.KeyCode.Z,
                javafx.scene.input.KeyCombination.CONTROL_DOWN, javafx.scene.input.KeyCombination.SHIFT_DOWN), () -> {
            if (scene.getFocusOwner() instanceof TextInputControl) return;
            playDoView.redoSketch();
        });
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

    /** m:ss for the mini-player time readout. */
    private static String mss(double seconds) {
        long s = Math.max(0, (long) seconds);
        return (s / 60) + ":" + String.format("%02d", s % 60);
    }

    @Override
    public void stop() {
        if (playDoView != null) playDoView.stopActivities(); // no AnimationTimer outlives the window
        if (playbackService != null) playbackService.dispose();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
