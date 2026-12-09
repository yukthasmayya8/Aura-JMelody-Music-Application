package aura;
import aura.demo.DemoAudioGenerator;
import aura.demo.DemoCatalog;
import aura.playback.FileAudioCacheService;
import aura.playback.InMemoryHistoryService;
import aura.playback.PlaybackService;
import aura.shared.Song;
import aura.theme.DefaultThemeService;
import aura.theme.ThemeController;
import aura.ui.PlayerView;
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

/**
 * AURA desktop entry point (standalone Member-1 demo shell).
 *
 * <p>In the integrated team app, this class is replaced by the team's main window:
 * create ONE PlaybackService + ThemeController there and inject them into PlayerView
 * (see docs/INTEGRATION.md). No other screen may create its own MediaPlayer.
 *
 * <p>Demo/testing aid: pass {@code --play-first} to auto-play the first queue track
 * shortly after launch (used to capture verified running screenshots; harmless in class demo).
 */
public class AuraPlayerApp extends Application {

    private PlaybackService playbackService;

    @Override
    public void start(Stage stage) throws Exception {
        // 1) Demo audio (generated once, local WAVs) + catalog
        Path audioDir = Path.of("audio", "demo");
        DemoAudioGenerator.generateAll(audioDir);
        List<Song> queue = new ArrayList<>(DemoCatalog.songs(audioDir));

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
                        .cacheStatus(aura.shared.CacheStatus.CACHED).build());
            }
        }

        // 2) The ONE shared playback engine + theme controller for the whole app
        playbackService = new PlaybackService(new FileAudioCacheService(), new InMemoryHistoryService());
        ThemeController themeController = new ThemeController(new DefaultThemeService(), playbackService);

        // 3) Player UI (reusable view)
        PlayerView playerView = new PlayerView(playbackService, themeController);
        playerView.setQueue(queue);

        BorderPane root = new BorderPane(playerView);
        Label footer = new Label("Member 1 · Player UI + Playback Controls + Dynamic Background  |  JavaFX MediaPlayer (real audio, no simulation)");
        footer.setFont(Font.font("Segoe UI", 11));
        footer.setTextFill(Color.web("#94a3b8"));
        footer.setAlignment(javafx.geometry.Pos.CENTER);
        VBox footerBox = new VBox(footer);
        footerBox.setAlignment(javafx.geometry.Pos.CENTER);
        footerBox.setPadding(new Insets(2, 0, 8, 0));
        // Footer sits over the gradient via the player view stack order: place as bottom of BorderPane
        root.setBottom(footerBox);
        root.setStyle("-fx-background-color: #0b1026;");

        Scene scene = new Scene(root, 900, 700);
        stage.setScene(scene);
        stage.setTitle("AURA — Your Personal Soundspace");
        stage.setMinWidth(720);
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
