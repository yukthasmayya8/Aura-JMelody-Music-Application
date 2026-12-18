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
