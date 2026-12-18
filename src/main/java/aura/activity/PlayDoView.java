package aura.activity;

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
import aura.service.PlaybackService;
import aura.service.PlaybackService.PlaybackState;
import aura.theme.ThemeService.Theme;
import aura.theme.ThemeService.ThemeController;
import aura.LibraryService;
import aura.ui.PlayerView;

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
public class PlayDoView extends VBox {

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

    public PlayDoView(PlaybackService service, ThemeController themeController) {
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
        for (Song s : aura.ui.PlayerView.DemoCatalog.songs()) {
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
