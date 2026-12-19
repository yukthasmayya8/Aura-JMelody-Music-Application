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

import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/**
 * Play & Do — innovative listen-along activities (pure Java/JavaFX).
 * People listen while doing other things, so AURA gives them something to
 * do WITH the music instead of only watching the player:
 *  - Calm/Classical: guided breathing circle synced to the mood colour
 *  - Focus: memory-rhythm tap game (watch pattern, tap it back)
 *  - Happy/Energetic: quick music quiz + free sketch canvas
 *  - Sketch Studio is always available. Music keeps playing throughout:
 *    this page never touches playback except reading state/theme.
 */
public class PlayDoView extends VBox {

    private final PlaybackService service;
    private final ThemeController themeController;
    private final Label nowPlaying = new Label("Nothing playing — press Play on Home or Player first.");
    private final Label moodHint = new Label("");
    private final Label activityTitle = new Label("Pick an activity");
    private final VBox activityArea = new VBox(12);
    private final javafx.scene.canvas.Canvas sketchCanvas = new javafx.scene.canvas.Canvas(760, 320);
    private boolean sketching;

    // ---- Sketch Studio (Phase 2) ----------------------------------------
    private final SketchHistory sketchHistory = new SketchHistory();
    private SketchOp.Tool sketchTool = SketchOp.Tool.PEN;
    private int sketchColor = 0xFF22D3EE;
    private double sketchSize = 6;
    private double sketchOpacity = 1.0;
    private boolean sketchGrid;
    private boolean sketchVisible;
    private boolean sketchUiBuilt;
    private BufferedImage sketchDoc;
    private javafx.scene.image.WritableImage sketchFxImage;
    private final List<double[]> livePoints = new ArrayList<>();
    private double shapeStartX, shapeStartY;
    private GalleryStore galleryStore;
    private Runnable onArtworkSaved;
    private aura.store.DailyChallenge challenge;
    private final Label sketchStatus = new Label("");
    private final List<Button> colorSwatches = new ArrayList<>();
    private final List<Button> moodSwatches = new ArrayList<>();
    private Button undoBtn, redoBtn, gridBtn;
    private Label sizeValue, opacityValue;

    // ---- Draw Along (Phase 3) -------------------------------------------
    private final javafx.scene.canvas.Canvas alongCanvas = new javafx.scene.canvas.Canvas(760, 300);
    private GuidePath alongGuide = GuidePath.wave();
    private boolean alongUiBuilt;
    private boolean alongGuideVisible = true;
    private double alongBpm = 100;
    private double alongTolerance = 12;
    private double alongActiveMs;              // playing time only — the pace waits with the music
    private long alongLastNanos = -1;
    private boolean alongDrawing;
    private List<double[]> alongLive;
    private final List<List<double[]>> alongStrokes = new ArrayList<>();
    private javafx.animation.AnimationTimer alongTimer;
    private final Label alongScoreLabel = new Label("");
    private final Label alongPaceLabel = new Label("");
    private int alongLastPct = -1;

    /** 28-colour palette (24+ required by the spec). */
    private static final int[] PALETTE = {
            0xFF000000, 0xFFFFFFFF, 0xFFEF4444, 0xFFF97316, 0xFFFBBF24, 0xFFEAB308,
            0xFF84CC16, 0xFF22C55E, 0xFF14B8A6, 0xFF06B6D4, 0xFF22D3EE, 0xFF0EA5E9,
            0xFF3B82F6, 0xFF6366F1, 0xFF8B5CF6, 0xFFA855F7, 0xFFD946EF, 0xFFEC4899,
            0xFFF43F5E, 0xFF94A3B8, 0xFF64748B, 0xFF475569, 0xFF78350F, 0xFF166534,
            0xFF0F766E, 0xFF1E3A8A, 0xFF7F1D1D, 0xFF312E81
    };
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

    // ---- Phase 5 games: Beat Catcher, Ripple Pond, Mood Garden ----------
    private final javafx.scene.canvas.Canvas beatCanvas = new javafx.scene.canvas.Canvas(760, 320);
    private final javafx.scene.canvas.Canvas rippleCanvas = new javafx.scene.canvas.Canvas(760, 320);
    private final javafx.scene.canvas.Canvas gardenCanvas = new javafx.scene.canvas.Canvas(760, 300);
    private final aura.activity.BeatCatcherGame beatGame = new aura.activity.BeatCatcherGame();
    private final aura.activity.RipplePondGame rippleGame = new aura.activity.RipplePondGame(760, 320);
    private final aura.activity.PeakDetector gardenPeaks = new aura.activity.PeakDetector();
    private javafx.animation.AnimationTimer beatTimer;
    private javafx.animation.AnimationTimer rippleTimer;
    private javafx.animation.AnimationTimer gardenTimer;
    private boolean beatVisible;
    private boolean rippleVisible;
    private boolean gardenVisible;
    private boolean beatUiBuilt;
    private boolean rippleUiBuilt;
    private boolean gardenUiBuilt;
    /** Shared game clock — advances only while the music is actually PLAYING. */
    private double gameNow;
    private long gameLastNanos = -1;
    /** When the last spectrum peak hit (garden watering window). */
    private double lastGardenPeakSec = Double.NEGATIVE_INFINITY;
    private final Label beatHud = new Label("");
    private final Label rippleHud = new Label("");
    private final Label gardenHud = new Label("");
    private String beatFeedback = "";
    private long beatFeedbackUntilMs;
    private String rippleFeedback = "";
    private long rippleFeedbackUntilMs;
    private String lastBeatSummary = "";
    private String lastRippleSummary = "";
    private String lastGardenSummary = "";
    /** Injected by the app so the same garden is planted on every real play. */
    private aura.store.MoodGarden garden;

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

        Button sketchBtn = actButton("✏ Sketch Studio");
        sketchBtn.setOnAction(e -> showSketch());
        Button alongBtn = actButton("✎ Draw Along");
        alongBtn.setOnAction(e -> showDrawAlong());
        Button breathBtn = actButton("◉ Breathing (Calm)");
        breathBtn.setOnAction(e -> showBreathing());
        Button memoryBtn = actButton("♪ Memory Rhythm (Focus)");
        memoryBtn.setOnAction(e -> showMemory());
        Button quizBtn = actButton("? Song Quiz (Happy)");
        quizBtn.setOnAction(e -> showQuiz());
        Button rippleBtn = actButton("◎ Ripple Pond (Calm)");
        rippleBtn.setOnAction(e -> showRipple());
        Button gardenBtn = actButton("❀ Mood Garden (Classical)");
        gardenBtn.setOnAction(e -> showGarden());
        Button beatBtn = actButton("⚡ Beat Catcher (Energetic)");
        beatBtn.setOnAction(e -> showBeat());
        Button autoBtn = actButton("✦ Match my mood");
        autoBtn.setTextFill(Color.web("#0b1026"));
        autoBtn.setStyle("-fx-font-weight: bold; -fx-background-radius: 14; -fx-padding: 10 16 10 16; -fx-background-color: #22d3ee; -fx-cursor: hand;");
        autoBtn.setOnAction(e -> showForMood(currentMoodKey()));
        FlowPane row = new FlowPane(10, 10, autoBtn, sketchBtn, alongBtn, breathBtn, memoryBtn, quizBtn,
                rippleBtn, gardenBtn, beatBtn);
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
        // Phase 5: the ONE spectrum feed — routed to whichever game is open.
        // The games never touch playback; they only read this property.
        service.spectrumProperty().addListener((obs, o, n) -> {
            if (n == null) return;
            if (beatVisible) {
                beatGame.onSpectrum(n, gameNow);
            } else if (rippleVisible) {
                rippleGame.onSpectrum(n, gameNow);
            } else if (gardenVisible && gardenPeaks.detect(n, gameNow) >= 0) {
                lastGardenPeakSec = gameNow;
            }
        });
        themeController.currentThemeProperty().addListener((obs, o, n) -> {
            refreshNowPlaying();
            if (sketchVisible) updateMoodPalette(); // mood palette follows the playing song
        });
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
            moodHint.setText("Suggested now: Sketch Studio");
        } else {
            nowPlaying.setText("♪ Now playing: " + s + "  ·  " + st + "  ·  " + themeName + " mood");
            moodHint.setText("Suggested for " + themeName + ": " + suggestionFor(currentMoodKey()));
        }
    }

    static String suggestionFor(String moodKey) {
        if (moodKey == null) return "Sketch Studio";
        return switch (moodKey.toLowerCase(java.util.Locale.ROOT)) {
            case "calm" -> "Breathing, or Ripple Pond (meet the music's ripples)";
            case "classical" -> "Mood Garden (grow a plant with your listening)";
            case "focus" -> "Memory Rhythm (tap the pattern back)";
            case "happy", "pop" -> "Song Quiz, then Sketch Studio";
            case "energetic" -> "Beat Catcher (notes fall on the beat — tap to score)";
            default -> "Sketch Studio";
        };
    }

    private void showForMood(String moodKey) {
        switch (moodKey == null ? "" : moodKey.toLowerCase(java.util.Locale.ROOT)) {
            case "calm" -> showBreathing();
            case "classical" -> showGarden();
            case "focus" -> showMemory();
            case "happy", "pop" -> showQuiz();
            case "energetic" -> showBeat();
            default -> showSketch();
        }
    }

    private void showSketch() {
        stopBreathing();
        stopAlong();
        stopGames();
        sketchVisible = true;
        activityTitle.setText("Sketch Studio — tools, palette, undo/redo, save your art");
        if (!sketchUiBuilt) {
            sketchUiBuilt = true;
            buildSketchUi();
        }
        VBox workspace = sketchWorkspace(); // creates the swatches…
        updateMoodPalette();                // …then colours them from the live theme
        updateSketchButtons();
        renderSketch(null);
        activityArea.getChildren().setAll(workspace);
    }

    /** Build the studio once; state lives in fields so re-visits keep it. */
    private void buildSketchUi() {
        sketchCanvas.setOnMousePressed(e -> {
            sketching = true;
            livePoints.clear();
            livePoints.add(new double[]{e.getX(), e.getY()});
            shapeStartX = e.getX();
            shapeStartY = e.getY();
            renderSketch(previewOp(e.getX(), e.getY()));
        });
        sketchCanvas.setOnMouseDragged(e -> {
            if (!sketching) return;
            if (isShapeTool()) {
                renderSketch(previewOp(e.getX(), e.getY()));
            } else {
                double[] last = livePoints.get(livePoints.size() - 1);
                if (Math.hypot(e.getX() - last[0], e.getY() - last[1]) >= 1.5) {
                    livePoints.add(new double[]{e.getX(), e.getY()});
                }
                renderSketch(previewOp(e.getX(), e.getY()));
            }
        });
        sketchCanvas.setOnMouseReleased(e -> {
            if (!sketching) return;
            sketching = false;
            SketchOp op = finalOp(e.getX(), e.getY());
            livePoints.clear();
            if (op != null) sketchHistory.commit(op);
            renderSketch(null);
            updateSketchButtons();
        });
        sketchCanvas.setStyle("-fx-background-color: transparent;");
        sketchStatus.setFont(Font.font("Segoe UI", FontWeight.NORMAL, 12));
        sketchStatus.setTextFill(Color.web("#94a3b8"));
        sketchStatus.setWrapText(true);
    }

    /** Toolbar + palette + canvas, assembled for the current state. */
    private VBox sketchWorkspace() {
        Label hint = smallLabel("Pick a tool and drag on the canvas. Ctrl+Z / Ctrl+Y undo & redo. "
                + "Save PNG stores your art in data/gallery/ for the My Artwork page.");

        HBox tools = new HBox(6);
        tools.setAlignment(Pos.CENTER_LEFT);
        for (SketchOp.Tool tool : SketchOp.Tool.values()) {
            Button b = new Button(switch (tool) {
                case PEN -> "✏ Pen";
                case ERASER -> "⌫ Eraser";
                case LINE -> "／ Line";
                case RECT -> "▭ Rect";
                case ELLIPSE -> "◯ Ellipse";
                case AURA -> "✦ Aura Brush";
            });
            b.setUserData(tool);
            b.setFont(Font.font("Segoe UI", FontWeight.BOLD, 12));
            styleToolButton(b, tool == sketchTool);
            b.setOnAction(e -> {
                sketchTool = tool;
                for (javafx.scene.Node n : tools.getChildren()) {
                    if (n instanceof Button tb) styleToolButton(tb, tb.getUserData() == sketchTool);
                }
            });
            tools.getChildren().add(b);
        }

        undoBtn = new Button("↩ Undo");
        redoBtn = new Button("↪ Redo");
        gridBtn = new Button(sketchGrid ? "Grid: On" : "Grid: Off");
        Button clearBtn = new Button("Clear");
        Button saveBtn = new Button("⬇ Save PNG");
        for (Button b : new Button[]{undoBtn, redoBtn, gridBtn, clearBtn, saveBtn}) {
            b.setFont(Font.font("Segoe UI", FontWeight.BOLD, 12));
            b.setStyle("-fx-background-color: rgba(255,255,255,0.12); -fx-text-fill: #e2e8f0;"
                    + " -fx-background-radius: 10; -fx-padding: 6 12 6 12; -fx-cursor: hand;");
        }
        undoBtn.setOnAction(e -> undoSketch());
        redoBtn.setOnAction(e -> redoSketch());
        gridBtn.setOnAction(e -> {
            sketchGrid = !sketchGrid;
            gridBtn.setText(sketchGrid ? "Grid: On" : "Grid: Off");
            renderSketch(null);
        });
        clearBtn.setOnAction(e -> {
            sketchHistory.clear();
            renderSketch(null);
            updateSketchButtons();
            sketchStatus.setText("Canvas cleared — Ctrl+Z brings it back.");
        });
        saveBtn.setOnAction(e -> saveSketchPng());
        HBox historyRow = new HBox(6, undoBtn, redoBtn, gridBtn, clearBtn, saveBtn, sketchStatus);
        historyRow.setAlignment(Pos.CENTER_LEFT);

        // Palette row: 28 colours + the live mood palette + brush controls.
        colorSwatches.clear(); // rebuilt on every visit — keep the lists honest
        moodSwatches.clear();
        FlowPane palette = new FlowPane(4, 4);
        palette.setPrefWrapLength(760);
        for (int argb : PALETTE) {
            Button sw = swatch(argb);
            sw.setOnAction(e -> {
                sketchColor = argb;
                refreshSwatchSelection();
            });
            swatchStyle(sw, argb, argb == sketchColor);
            colorSwatches.add(sw);
            palette.getChildren().add(sw);
        }
        Label moodCap = smallLabel("Mood:");
        moodCap.setMinWidth(42);
        HBox moodRow = new HBox(4);
        moodRow.setAlignment(Pos.CENTER_LEFT);
        for (int i = 0; i < 4; i++) {
            Button sw = swatch(0xFF22D3EE);
            final int idx = i;
            sw.setOnAction(e -> {
                if (idx < moodSwatches.size()) {
                    sketchColor = (int) Long.parseLong(moodSwatches.get(idx).getUserData().toString(), 16);
                    refreshSwatchSelection();
                }
            });
            moodSwatches.add(sw);
            moodRow.getChildren().add(sw);
        }

        Label sizeCap = smallLabel("Size");
        Slider sizeSlider = new Slider(1, 60, sketchSize);
        sizeSlider.setPrefWidth(110);
        sizeValue = smallLabel((int) sketchSize + "px");
        sizeValue.setMinWidth(44);
        sizeSlider.valueProperty().addListener((obs, o, n) -> {
            sketchSize = n.doubleValue();
            sizeValue.setText((int) sketchSize + "px");
        });
        Label opCap = smallLabel("Opacity");
        Slider opSlider = new Slider(5, 100, sketchOpacity * 100);
        opSlider.setPrefWidth(110);
        opacityValue = smallLabel((int) (sketchOpacity * 100) + "%");
        opacityValue.setMinWidth(44);
        opSlider.valueProperty().addListener((obs, o, n) -> {
            sketchOpacity = n.doubleValue() / 100.0;
            opacityValue.setText((int) Math.round(n.doubleValue()) + "%");
        });
        HBox brushRow = new HBox(8, sizeCap, sizeSlider, sizeValue, opCap, opSlider, opacityValue);
        brushRow.setAlignment(Pos.CENTER_LEFT);

        HBox paletteRow = new HBox(14, palette, new VBox(4, moodRow));
        paletteRow.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(palette, Priority.ALWAYS);

        StackPane sketchBackdrop = new StackPane(sketchCanvas);
        sketchBackdrop.setStyle("-fx-background-color: rgba(255,255,255,0.06); -fx-background-radius: 16; "
                + "-fx-border-color: rgba(255,255,255,0.22); -fx-border-radius: 16; -fx-border-width: 1;");
        sketchBackdrop.setPadding(new Insets(6));

        VBox box = new VBox(8, hint, tools, historyRow, paletteRow, brushRow, sketchBackdrop);
        box.setMaxWidth(800);
        return box;
    }

    private static boolean isShapeTool(SketchOp.Tool t) {
        return t == SketchOp.Tool.LINE || t == SketchOp.Tool.RECT || t == SketchOp.Tool.ELLIPSE;
    }

    private boolean isShapeTool() { return isShapeTool(sketchTool); }

    private void styleToolButton(Button b, boolean selected) {
        b.setStyle("-fx-background-radius: 10; -fx-padding: 6 10 6 10; -fx-cursor: hand;"
                + "-fx-background-color: " + (selected ? "#22d3ee" : "rgba(255,255,255,0.12)") + ";"
                + "-fx-text-fill: " + (selected ? "#0b1026" : "#e2e8f0") + ";"
                + (selected ? "-fx-font-weight: bold;" : ""));
    }

    private Button swatch(int argb) {
        Button sw = new Button();
        sw.setPrefSize(20, 20);
        sw.setMinSize(20, 20);
        sw.setMaxSize(20, 20);
        sw.setUserData(String.format("%08x", argb));
        return sw;
    }

    private void swatchStyle(Button sw, int argb, boolean selected) {
        sw.setStyle(String.format("-fx-background-color: #%08x; -fx-background-radius: 6;"
                + " -fx-border-color: %s; -fx-border-radius: 6; -fx-border-width: %s; -fx-cursor: hand;",
                argb & 0xFFFFFF, selected ? "#ffffff" : "rgba(255,255,255,0.25)", selected ? "2" : "1"));
    }

    private void refreshSwatchSelection() {
        for (Button sw : colorSwatches) {
            int argb = (int) Long.parseLong(sw.getUserData().toString(), 16);
            swatchStyle(sw, argb, argb == sketchColor);
        }
        for (Button sw : moodSwatches) {
            int argb = (int) Long.parseLong(sw.getUserData().toString(), 16);
            swatchStyle(sw, argb, argb == sketchColor);
        }
    }

    /** Refresh the 4 mood swatches from the live theme (updates as the song changes). */
    private void updateMoodPalette() {
        Theme th = themeController.getCurrentTheme();
        if (th == null || moodSwatches.size() < 4) return;
        int[] cols = {toArgb(th.getTopColor()), toArgb(th.getMidColor()),
                toArgb(th.getBottomColor()), toArgb(th.getAccentColor())};
        for (int i = 0; i < 4; i++) {
            Button sw = moodSwatches.get(i);
            sw.setUserData(String.format("%08x", cols[i]));
            swatchStyle(sw, cols[i], cols[i] == sketchColor);
        }
    }

    static int toArgb(javafx.scene.paint.Color c) {
        if (c == null) return 0xFF22D3EE;
        int r = (int) Math.round(Math.max(0, Math.min(1, c.getRed())) * 255);
        int g = (int) Math.round(Math.max(0, Math.min(1, c.getGreen())) * 255);
        int b = (int) Math.round(Math.max(0, Math.min(1, c.getBlue())) * 255);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /** Op while dragging: shapes preview their two points; freehand shows the live path. */
    private SketchOp previewOp(double x, double y) {
        if (isShapeTool()) {
            return SketchOp.shape(sketchTool, sketchColor, sketchSize, sketchOpacity,
                    shapeStartX, shapeStartY, x, y);
        }
        return liveOp(x, y);
    }

    /** Op committed on release (null for degenerate input). */
    private SketchOp finalOp(double x, double y) {
        if (isShapeTool()) {
            if (Math.hypot(x - shapeStartX, y - shapeStartY) < 2) return null;
            return SketchOp.shape(sketchTool, sketchColor, sketchSize, sketchOpacity,
                    shapeStartX, shapeStartY, x, y);
        }
        if (livePoints.isEmpty()) return null;
        return liveOp(x, y);
    }

    private SketchOp liveOp(double x, double y) {
        double[] xs = new double[livePoints.size() + 1];
        double[] ys = new double[livePoints.size() + 1];
        for (int i = 0; i < livePoints.size(); i++) {
            xs[i] = livePoints.get(i)[0];
            ys[i] = livePoints.get(i)[1];
        }
        xs[xs.length - 1] = x;
        ys[ys.length - 1] = y;
        return switch (sketchTool) {
            case ERASER -> SketchOp.polyline(SketchOp.Tool.ERASER, 0xFF000000, sketchSize, sketchOpacity, xs, ys);
            case AURA -> SketchOp.aura(sketchSize, sketchOpacity, xs, ys, moodPaletteInts());
            default -> SketchOp.polyline(SketchOp.Tool.PEN, sketchColor, sketchSize, sketchOpacity, xs, ys);
        };
    }

    private int[] moodPaletteInts() {
        int[] out = new int[moodSwatches.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = (int) Long.parseLong(moodSwatches.get(i).getUserData().toString(), 16);
        }
        if (out.length == 0) out = new int[]{sketchColor};
        return out;
    }

    /** Replay history (+ optional preview) into the shared document, blit to canvas. */
    private void renderSketch(SketchOp preview) {
        int w = (int) sketchCanvas.getWidth();
        int h = (int) sketchCanvas.getHeight();
        if (w <= 0 || h <= 0) return;
        if (sketchDoc == null || sketchDoc.getWidth() != w || sketchDoc.getHeight() != h) {
            sketchDoc = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            sketchFxImage = null;
        }
        Graphics2D g = sketchDoc.createGraphics();
        try {
            g.setComposite(AlphaComposite.Clear);
            g.fillRect(0, 0, w, h);
            g.setComposite(AlphaComposite.SrcOver);
            SketchRenderer.render(g, sketchHistory.ops(), w, h, sketchGrid);
            if (preview != null) SketchRenderer.render(g, List.of(preview), w, h, false);
        } finally {
            g.dispose();
        }
        if (sketchFxImage == null
                || (int) sketchFxImage.getWidth() != w || (int) sketchFxImage.getHeight() != h) {
            sketchFxImage = new javafx.scene.image.WritableImage(w, h);
        }
        // Bulk pixel copy (no javafx-swing dependency needed).
        int[] pixels = sketchDoc.getRGB(0, 0, w, h, null, 0, w);
        sketchFxImage.getPixelWriter().setPixels(0, 0, w, h,
                javafx.scene.image.PixelFormat.getIntArgbInstance(), pixels, 0, w);
        var gc = sketchCanvas.getGraphicsContext2D();
        gc.clearRect(0, 0, w, h);
        gc.drawImage(sketchFxImage, 0, 0);
    }

    private void updateSketchButtons() {
        if (undoBtn == null) return;
        undoBtn.setDisable(!sketchHistory.canUndo());
        redoBtn.setDisable(!sketchHistory.canRedo());
    }

    /** Ctrl+Z (wired by the app entry point; no-op unless the studio is open). */
    public void undoSketch() {
        if (!sketchVisible || !sketchHistory.undo()) return;
        renderSketch(null);
        updateSketchButtons();
        sketchStatus.setText("Undone — Ctrl+Y redoes.");
    }

    /** Ctrl+Y / Ctrl+Shift+Z. */
    public void redoSketch() {
        if (!sketchVisible || !sketchHistory.redo()) return;
        renderSketch(null);
        updateSketchButtons();
        sketchStatus.setText("Redone.");
    }

    public boolean isSketchVisible() { return sketchVisible; }

    public void setGalleryStore(GalleryStore galleryStore) { this.galleryStore = galleryStore; }

    public void setOnArtworkSaved(Runnable onArtworkSaved) { this.onArtworkSaved = onArtworkSaved; }

    /** Daily Challenge (Phase 4): real sketch saves and scores count as progress. */
    public void setChallenge(aura.store.DailyChallenge challenge) { this.challenge = challenge; }

    /** PNG export (grid excluded) written off the FX thread into data/gallery/. */
    private void saveSketchPng() {
        if (sketchHistory.isEmpty()) {
            sketchStatus.setText("Nothing to save yet — draw something first.");
            return;
        }
        if (galleryStore == null) {
            sketchStatus.setText("Gallery storage is not available.");
            return;
        }
        Song current = service.getCurrentSong();
        String title = current != null && current.getTitle() != null && !current.getTitle().isBlank()
                ? current.getTitle() : "aura-sketch";
        BufferedImage export = new BufferedImage(sketchDoc.getWidth(), sketchDoc.getHeight(),
                BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = export.createGraphics();
        SketchRenderer.render(g, sketchHistory.ops(), export.getWidth(), export.getHeight(), false);
        g.dispose();
        sketchStatus.setText("Saving…");
        Thread t = new Thread(() -> {
            try {
                Path file = galleryStore.save(export, title);
                if (challenge != null) {
                    challenge.recordEvent("sketch", 1, java.time.LocalDate.now());
                }
                javafx.application.Platform.runLater(() -> {
                    sketchStatus.setText("✓ Saved to " + file.getFileName() + " — see My Artwork.");
                    if (onArtworkSaved != null) onArtworkSaved.run();
                });
            } catch (IOException ex) {
                javafx.application.Platform.runLater(() ->
                        sketchStatus.setText("Could not save: " + ex.getMessage()));
            }
        }, "aura-gallery-save");
        t.setDaemon(true);
        t.start();
    }

    private Label smallLabel(String text) {
        Label l = new Label(text);
        l.setFont(Font.font("Segoe UI", 12.5));
        l.setTextFill(Color.web("#94a3b8"));
        l.setWrapText(true);
        l.setMaxWidth(760);
        return l;
    }

    // -------------------------------------------------- Draw Along (Phase 3)

    private void showDrawAlong() {
        stopBreathing();
        stopAlong();
        stopGames();
        sketchVisible = false;
        activityTitle.setText("Draw Along — trace the guide at the tempo of your music");
        if (!alongUiBuilt) {
            alongUiBuilt = true;
            buildAlongUi();
        }
        updateAlongPaceLabel();
        renderAlong();
        activityArea.getChildren().setAll(alongWorkspace());
        startAlongTimer();
    }

    /** Public opener for the --activity=along demo launch flag. */
    public void openDrawAlong() {
        showDrawAlong();
    }

    /** Canvas handlers are attached once; the toolbar is rebuilt per visit. */
    private void buildAlongUi() {
        alongCanvas.setOnMousePressed(e -> {
            alongDrawing = true;
            alongLive = new ArrayList<>();
            alongLive.add(new double[]{e.getX(), e.getY()});
            renderAlong();
        });
        alongCanvas.setOnMouseDragged(e -> {
            if (!alongDrawing || alongLive == null) return;
            double[] last = alongLive.get(alongLive.size() - 1);
            if (Math.hypot(e.getX() - last[0], e.getY() - last[1]) >= 1.5) {
                alongLive.add(new double[]{e.getX(), e.getY()});
                renderAlong();
            }
        });
        alongCanvas.setOnMouseReleased(e -> {
            if (!alongDrawing) return;
            alongDrawing = false;
            if (alongLive != null && alongLive.size() > 1) alongStrokes.add(alongLive);
            alongLive = null;
            alongScoreLabel.setText(""); // the drawing changed, so the old score no longer applies
            renderAlong();
        });
        alongCanvas.setStyle("-fx-background-color: transparent;");
    }

    private VBox alongWorkspace() {
        Label hint = smallLabel("Trace the glowing guide with your mouse. The pace dot only moves while the music "
                + "is playing — set the tempo, then press “Score my trace”.");

        HBox guides = new HBox(6);
        guides.setAlignment(Pos.CENTER_LEFT);
        String[] names = {"Wave", "Spiral", "Heart", "Star"};
        GuidePath[] paths = {GuidePath.wave(), GuidePath.spiral(), GuidePath.heart(), GuidePath.star()};
        for (int i = 0; i < names.length; i++) {
            final GuidePath g = paths[i];
            Button b = new Button(names[i]);
            styleAlongButton(b, names[i].equals(alongGuide.getName()));
            b.setOnAction(e -> {
                alongGuide = g;
                alongScoreLabel.setText(""); // a different guide invalidates the score
                for (javafx.scene.Node n : guides.getChildren()) {
                    if (n instanceof Button bb) styleAlongButton(bb, bb.getText().equals(alongGuide.getName()));
                }
                renderAlong();
            });
            guides.getChildren().add(b);
        }

        Button guideBtn = new Button(alongGuideVisible ? "Guide: On" : "Guide: Off");
        styleAlongButton(guideBtn, alongGuideVisible);
        guideBtn.setOnAction(e -> {
            alongGuideVisible = !alongGuideVisible;
            guideBtn.setText(alongGuideVisible ? "Guide: On" : "Guide: Off");
            styleAlongButton(guideBtn, alongGuideVisible);
            renderAlong();
        });

        Button clearBtn = new Button("Clear trace");
        styleAlongButton(clearBtn, false);
        clearBtn.setOnAction(e -> {
            alongStrokes.clear();
            alongLive = null;
            alongScoreLabel.setText("");
            renderAlong();
        });

        Button scoreBtn = new Button("Score my trace");
        scoreBtn.setFont(Font.font("Segoe UI", FontWeight.BOLD, 13));
        scoreBtn.setStyle("-fx-background-color: #22d3ee; -fx-text-fill: #0b1026; -fx-background-radius: 12;"
                + " -fx-padding: 7 14 7 14; -fx-cursor: hand; -fx-font-weight: bold;");
        scoreBtn.setOnAction(e -> scoreAlongTrace());

        HBox tools = new HBox(6, guides, guideBtn, clearBtn, scoreBtn);
        tools.setAlignment(Pos.CENTER_LEFT);

        Label paceCap = smallLabel("Pace");
        Slider paceSlider = new Slider(60, 180, alongBpm);
        paceSlider.setPrefWidth(160);
        paceSlider.valueProperty().addListener((obs, o, n) -> {
            alongBpm = n.doubleValue();
            alongLastPct = -1;
            updateAlongPaceLabel();
        });
        alongPaceLabel.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 12));
        alongPaceLabel.setTextFill(Color.web("#a5b4fc"));
        HBox paceRow = new HBox(8, paceCap, paceSlider, alongPaceLabel);
        paceRow.setAlignment(Pos.CENTER_LEFT);

        alongScoreLabel.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 13));
        alongScoreLabel.setTextFill(Color.web("#fbbf24"));
        alongScoreLabel.setWrapText(true);

        StackPane backdrop = new StackPane(alongCanvas);
        backdrop.setStyle("-fx-background-color: rgba(255,255,255,0.06); -fx-background-radius: 16;"
                + " -fx-border-color: rgba(255,255,255,0.22); -fx-border-radius: 16; -fx-border-width: 1;");
        backdrop.setPadding(new Insets(6));

        VBox box = new VBox(8, hint, tools, paceRow, alongScoreLabel, backdrop);
        box.setMaxWidth(800);
        return box;
    }

    private static void styleAlongButton(Button b, boolean selected) {
        b.setFont(Font.font("Segoe UI", FontWeight.BOLD, 12));
        b.setStyle("-fx-background-radius: 10; -fx-padding: 7 12 7 12; -fx-cursor: hand;"
                + "-fx-background-color: " + (selected ? "#22d3ee" : "rgba(255,255,255,0.12)") + ";"
                + "-fx-text-fill: " + (selected ? "#0b1026" : "#e2e8f0") + ";"
                + (selected ? "-fx-font-weight: bold;" : ""));
    }

    /** Tempo read-out plus live lap progress (only re-rendered on change). */
    private void updateAlongPaceLabel() {
        double lap = Pacing.secondsPerLap(alongBpm);
        int pct = (int) Math.round(Pacing.progressAt(alongActiveMs, lap) * 100);
        if (pct == alongLastPct) return;
        alongLastPct = pct;
        alongPaceLabel.setText(String.format("%.0f BPM · lap %.1fs · %d%%", alongBpm, lap, pct));
    }

    /** Repaint guide, trace and pace dot. */
    private void renderAlong() {
        int w = (int) alongCanvas.getWidth();
        int h = (int) alongCanvas.getHeight();
        if (w <= 0 || h <= 0) return;
        var gc = alongCanvas.getGraphicsContext2D();
        gc.clearRect(0, 0, w, h);
        Theme th = themeController.getCurrentTheme();
        Color accent = th == null ? Color.web("#22d3ee") : th.getAccentColor();

        if (alongGuideVisible) {
            double[][] pts = toArrays(alongGuide.scaled(w, h));
            gc.save();
            gc.setLineDashes(7, 7);
            gc.setStroke(accent.deriveColor(0, 1, 1, 0.5));
            gc.setLineWidth(4);
            gc.strokePolyline(pts[0], pts[1], pts[0].length);
            gc.restore();
        }

        gc.setLineCap(javafx.scene.shape.StrokeLineCap.ROUND);
        gc.setLineJoin(javafx.scene.shape.StrokeLineJoin.ROUND);
        gc.setLineWidth(5);
        gc.setStroke(Color.web("#e2e8f0"));
        for (List<double[]> stroke : alongStrokes) drawStroke(gc, stroke);
        if (alongLive != null) {
            gc.setStroke(accent);
            drawStroke(gc, alongLive);
        }

        // Pace dot: advances only while the shared service is PLAYING.
        double[] dot = Pacing.pointAt(alongGuide, alongActiveMs, alongBpm, w, h);
        gc.setFill(accent);
        gc.fillOval(dot[0] - 9, dot[1] - 9, 18, 18);
        gc.setStroke(Color.WHITE);
        gc.setLineWidth(2);
        gc.strokeOval(dot[0] - 9, dot[1] - 9, 18, 18);
        updateAlongPaceLabel();
    }

    private void drawStroke(javafx.scene.canvas.GraphicsContext gc, List<double[]> pts) {
        if (pts == null || pts.isEmpty()) return;
        if (pts.size() == 1) {
            gc.fillOval(pts.get(0)[0] - 2.5, pts.get(0)[1] - 2.5, 5, 5);
            return;
        }
        double[][] a = toArrays(pts);
        gc.strokePolyline(a[0], a[1], a[0].length);
    }

    private static double[][] toArrays(List<double[]> pts) {
        double[] xs = new double[pts.size()];
        double[] ys = new double[pts.size()];
        for (int i = 0; i < pts.size(); i++) {
            xs[i] = pts.get(i)[0];
            ys[i] = pts.get(i)[1];
        }
        return new double[][]{xs, ys};
    }

    private void startAlongTimer() {
        if (alongTimer != null) return;
        alongLastNanos = -1;
        alongTimer = new javafx.animation.AnimationTimer() {
            @Override
            public void handle(long now) {
                if (alongLastNanos < 0) alongLastNanos = now;
                double dtMs = (now - alongLastNanos) / 1_000_000.0;
                alongLastNanos = now;
                // Pace with the music: time only accumulates while playback runs.
                if (dtMs > 0 && dtMs < 500 && service.getState() == PlaybackState.PLAYING) {
                    alongActiveMs += dtMs;
                }
                renderAlong();
            }
        };
        alongTimer.start();
    }

    /** Stop the pace timer (called when the activity or page is left). */
    private void stopAlong() {
        if (alongTimer != null) {
            alongTimer.stop();
            alongTimer = null;
        }
        alongLastNanos = -1;
    }

    /** Called by the app when the Play & Do page hides or the window closes. */
    public void stopActivities() {
        stopBreathing();
        stopAlong();
        stopGames();
        if (garden != null) garden.save(); // flush real growth, never per frame
    }

    /**
     * Open a Phase 5 game directly — used by the {@code --game=beat|ripple|garden}
     * launch flag for screenshots and the demo script (a real user reaches the
     * same code through the activity buttons).
     */
    public void openGame(String game) {
        switch (game == null ? "" : game.toLowerCase(java.util.Locale.ROOT)) {
            case "beat" -> showBeat();
            case "ripple" -> showRipple();
            case "garden" -> showGarden();
            default -> { }
        }
    }

    /**
     * Score the trace honestly: path match (point F1 against the guide) plus
     * edge match (Sobel outline of the drawing vs a dilated guide mask),
     * computed off the FX thread.
     */
    private void scoreAlongTrace() {
        List<List<double[]>> strokes = new ArrayList<>();
        for (List<double[]> s : alongStrokes) strokes.add(new ArrayList<>(s));
        int userPoints = strokes.stream().mapToInt(List::size).sum();
        if (userPoints == 0) {
            alongScoreLabel.setText("Nothing to score yet — trace the guide first.");
            return;
        }
        final int w = (int) alongCanvas.getWidth();
        final int h = (int) alongCanvas.getHeight();
        final GuidePath guide = alongGuide;
        final double tolerance = alongTolerance;
        alongScoreLabel.setText("Scoring…");
        Thread worker = new Thread(() -> {
            List<double[]> guidePts = guide.scaled(w, h);
            List<double[]> userPts = new ArrayList<>(userPoints);
            for (List<double[]> s : strokes) userPts.addAll(s);

            StrokeScorer.Score path = StrokeScorer.pointScore(guidePts, userPts, tolerance);
            boolean[] guideMask = StrokeScorer.rasterizeGuide(guidePts, w, h, 3);
            StrokeScorer.Score edge = StrokeScorer.edgeScore(guideMask,
                    documentPixels(strokes, w, h), w, h, tolerance);
            double overall = (path.score() + edge.score()) / 2.0;
            if (challenge != null) {
                // Real Draw Along score counts towards "Score 70% or better" (best of the day).
                challenge.recordEvent("drawalong", (int) Math.round(overall * 100),
                        java.time.LocalDate.now());
            }
            String text = String.format("Path match %d%% · Edge match %d%% — %s",
                    path.percent(), edge.percent(), StrokeScorer.Score.grade(overall));
            javafx.application.Platform.runLater(() -> alongScoreLabel.setText(text));
        }, "aura-trace-score");
        worker.setDaemon(true);
        worker.start();
    }

    /** Rasterise the user's strokes (transparent background) for Sobel scoring. */
    private static int[] documentPixels(List<List<double[]>> strokes, int w, int h) {
        BufferedImage doc = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = doc.createGraphics();
        try {
            g.setColor(java.awt.Color.WHITE);
            g.setStroke(new java.awt.BasicStroke(5f, java.awt.BasicStroke.CAP_ROUND,
                    java.awt.BasicStroke.JOIN_ROUND));
            for (List<double[]> s : strokes) {
                if (s.size() < 2) continue;
                double[][] a = toArrays(s);
                int[] xs = new int[a[0].length];
                int[] ys = new int[a[1].length];
                for (int i = 0; i < xs.length; i++) {
                    xs[i] = (int) Math.round(a[0][i]);
                    ys[i] = (int) Math.round(a[1][i]);
                }
                g.drawPolyline(xs, ys, xs.length);
            }
        } finally {
            g.dispose();
        }
        return doc.getRGB(0, 0, w, h, null, 0, w);
    }

    private void showBreathing() {
        stopBreathing();
        stopAlong();
        stopGames();
        sketchVisible = false;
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
        stopAlong();
        stopGames();
        sketchVisible = false;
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
        stopAlong();
        stopGames();
        sketchVisible = false;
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

    // ================================================ Phase 5: the three games

    /** Stop every Phase 5 game timer (called before showing any other activity). */
    private void stopGames() {
        if (beatTimer != null) { beatTimer.stop(); beatTimer = null; }
        if (rippleTimer != null) { rippleTimer.stop(); rippleTimer = null; }
        if (gardenTimer != null) { gardenTimer.stop(); gardenTimer = null; }
        gameLastNanos = -1;
        beatVisible = false;
        rippleVisible = false;
        gardenVisible = false;
    }

    /** The app injects the one garden that is planted on every real play. */
    public void setGarden(aura.store.MoodGarden garden) { this.garden = garden; }

    private aura.store.MoodGarden garden() {
        if (garden == null) garden = new aura.store.MoodGarden();
        return garden;
    }

    /**
     * Advance the shared game clock with real time, but only while the music
     * is PLAYING — every game waits with the music and never touches it.
     * Returns the seconds contributed this frame (0 while paused).
     */
    private double tickClock(long nowNanos) {
        if (gameLastNanos < 0) {
            gameLastNanos = nowNanos;
            return 0;
        }
        double dt = (nowNanos - gameLastNanos) / 1_000_000_000.0;
        gameLastNanos = nowNanos;
        if (dt > 0 && dt < 0.5 && service.getState() == PlaybackState.PLAYING) {
            gameNow += dt;
            return dt;
        }
        return 0;
    }

    // ------------------------------------------------------- Beat Catcher

    private void showBeat() {
        stopBreathing();
        stopAlong();
        stopGames();
        sketchVisible = false;
        beatVisible = true;
        activityTitle.setText("Beat Catcher — notes fall on the beat (Energetic)");
        if (!beatUiBuilt) {
            beatUiBuilt = true;
            beatHud.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 13));
            beatHud.setTextFill(Color.web("#e2e8f0"));
            beatHud.setWrapText(true);
            beatCanvas.setFocusTraversable(true);
            beatCanvas.setOnMouseClicked(e -> beatLaneTap(e.getX()));
            beatCanvas.setOnKeyPressed(e -> {
                switch (e.getCode()) {
                    case A, DIGIT1 -> beatLaneTap(0.5 * laneWidth());
                    case S, DIGIT2 -> beatLaneTap(1.5 * laneWidth());
                    case D, DIGIT3 -> beatLaneTap(2.5 * laneWidth());
                    case F, DIGIT4 -> beatLaneTap(3.5 * laneWidth());
                    default -> { }
                }
            });
        }
        beatGame.reset();
        lastBeatSummary = "";
        beatHud.setText("Score 0 · Combo 0 · Accuracy 0% — click a lane (or A S D F) as a note reaches the line.");
        activityArea.getChildren().setAll(
                smallLabel("Notes are born from your music's beats — hit PERFECT for 100, GOOD for 50. A miss breaks the combo."),
                beatCanvas, beatHud);
        startBeatTimer();
        beatCanvas.requestFocus();
    }

    private double laneWidth() {
        return beatCanvas.getWidth() / aura.activity.BeatCatcherGame.LANES;
    }

    private void beatLaneTap(double x) {
        int lane = (int) Math.max(0, Math.min(
                aura.activity.BeatCatcherGame.LANES - 1, x / laneWidth()));
        long nowMs = System.currentTimeMillis();
        switch (beatGame.tap(lane, gameNow)) {
            case PERFECT -> {
                beatFeedback = "PERFECT +" + aura.activity.BeatCatcherGame.SCORE_PERFECT;
                beatFeedbackUntilMs = nowMs + 550;
            }
            case GOOD -> {
                beatFeedback = "GOOD +" + aura.activity.BeatCatcherGame.SCORE_GOOD;
                beatFeedbackUntilMs = nowMs + 550;
            }
            case NONE -> { /* empty tap: no feedback, no penalty */ }
        }
    }

    private void startBeatTimer() {
        if (beatTimer != null) return;
        gameLastNanos = -1;
        beatTimer = new javafx.animation.AnimationTimer() {
            @Override
            public void handle(long now) {
                tickClock(now);
                beatGame.tick(gameNow);
                renderBeat();
            }
        };
        beatTimer.start();
    }

    private void renderBeat() {
        javafx.scene.canvas.GraphicsContext g = beatCanvas.getGraphicsContext2D();
        double w = beatCanvas.getWidth();
        double h = beatCanvas.getHeight();
        double laneW = laneWidth();
        double hitY = h - 54;

        g.setFill(Color.web("#0b1026"));
        g.fillRect(0, 0, w, h);
        g.setFill(Color.web("#ffffff", 0.03));
        for (int i = 0; i < aura.activity.BeatCatcherGame.LANES; i += 2) {
            g.fillRect(i * laneW, 0, laneW, h);
        }
        g.setStroke(Color.web("#334155"));
        g.setLineWidth(1);
        for (int i = 1; i < aura.activity.BeatCatcherGame.LANES; i++) {
            g.strokeLine(i * laneW, 0, i * laneW, h);
        }

        Theme th = themeController.getCurrentTheme();
        Color accent = th == null ? Color.web("#22d3ee") : th.getAccentColor();

        g.setStroke(accent);
        g.setLineWidth(2);
        g.strokeLine(0, hitY, w, hitY);
        g.setFill(Color.web("#94a3b8"));
        g.setFont(Font.font("Segoe UI", FontWeight.BOLD, 13));
        String[] keys = {"A", "S", "D", "F"};
        for (int i = 0; i < aura.activity.BeatCatcherGame.LANES; i++) {
            g.fillText(keys[i], i * laneW + laneW / 2 - 4, h - 16);
        }

        double topY = 14;
        for (aura.activity.BeatCatcherGame.Note n : beatGame.activeNotes()) {
            double p = (n.hitTimeSec - gameNow) / aura.activity.BeatCatcherGame.TRAVEL_SEC;
            double y = hitY - p * (hitY - topY);
            if (y < -24 || y > h + 24) continue;
            double x = n.lane * laneW + 7;
            g.setFill(accent);
            g.fillRoundRect(x, y - 9, laneW - 14, 18, 10, 10);
        }

        if (System.currentTimeMillis() < beatFeedbackUntilMs) {
            g.setFill(Color.WHITE);
            g.setFont(Font.font("Segoe UI", FontWeight.BOLD, 17));
            g.setTextAlign(javafx.scene.text.TextAlignment.CENTER);
            g.fillText(beatFeedback, w / 2, 32);
            g.setTextAlign(javafx.scene.text.TextAlignment.LEFT);
        }

        String summary = String.format(
                "Score %d · Combo %d (best %d) · Accuracy %.0f%% · Perfect %d · Good %d · Miss %d",
                beatGame.getScore(), beatGame.getCombo(), beatGame.getMaxCombo(), beatGame.accuracy(),
                beatGame.getPerfect(), beatGame.getGood(), beatGame.getMisses());
        if (!summary.equals(lastBeatSummary)) {
            lastBeatSummary = summary;
            beatHud.setText(summary);
        }
    }

    // --------------------------------------------------------- Ripple Pond

    private void showRipple() {
        stopBreathing();
        stopAlong();
        stopGames();
        sketchVisible = false;
        rippleVisible = true;
        activityTitle.setText("Ripple Pond — meet the music's ripples (Calm)");
        if (!rippleUiBuilt) {
            rippleUiBuilt = true;
            rippleHud.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 13));
            rippleHud.setTextFill(Color.web("#e2e8f0"));
            rippleHud.setWrapText(true);
            rippleCanvas.setOnMouseClicked(e -> rippleGame.tap(e.getX(), e.getY()));
        }
        rippleGame.reset();
        lastRippleSummary = "";
        rippleHud.setText("Resonances 0 — tap the pond to send your ripple.");
        activityArea.getChildren().setAll(
                smallLabel("The music drops rings where its beats land. Tap anywhere: your ring resonates with a music ring the moment their fronts touch. No fail state — just calm."),
                rippleCanvas, rippleHud);
        startRippleTimer();
    }

    private void startRippleTimer() {
        if (rippleTimer != null) return;
        gameLastNanos = -1;
        rippleTimer = new javafx.animation.AnimationTimer() {
            @Override
            public void handle(long now) {
                double dt = tickClock(now);
                int fresh = rippleGame.update(dt);
                if (fresh > 0) {
                    rippleFeedback = "RESONANCE ×" + rippleGame.getResonances();
                    rippleFeedbackUntilMs = System.currentTimeMillis() + 700;
                }
                renderRipple();
            }
        };
        rippleTimer.start();
    }

    private void renderRipple() {
        javafx.scene.canvas.GraphicsContext g = rippleCanvas.getGraphicsContext2D();
        double w = rippleCanvas.getWidth();
        double h = rippleCanvas.getHeight();

        g.setFill(Color.web("#0a1730"));
        g.fillRect(0, 0, w, h);
        g.setStroke(Color.web("#12234a"));
        g.setLineWidth(1);
        for (int i = 1; i < 5; i++) {
            g.strokeLine(0, i * h / 5.0, w, i * h / 5.0);
        }

        Theme th = themeController.getCurrentTheme();
        String accentHex = th == null ? "#22d3ee" : hexOf(th.getAccentColor());
        for (aura.activity.RipplePondGame.Ring r : rippleGame.rings()) {
            double fade = Math.max(0.12, 1.0 - r.r / r.maxR);
            g.setStroke(r.player ? Color.web("#e2e8f0", fade) : Color.web(accentHex, fade));
            g.setLineWidth(r.player ? 2.5 : 1.8);
            g.strokeOval(r.x - r.r, r.y - r.r, r.r * 2, r.r * 2);
        }

        if (System.currentTimeMillis() < rippleFeedbackUntilMs) {
            g.setFill(Color.WHITE);
            g.setFont(Font.font("Segoe UI", FontWeight.BOLD, 17));
            g.setTextAlign(javafx.scene.text.TextAlignment.CENTER);
            g.fillText(rippleFeedback, w / 2, 32);
            g.setTextAlign(javafx.scene.text.TextAlignment.LEFT);
        }

        String summary = String.format("Resonances %d · Rings live %d — tap to send your ripple",
                rippleGame.getResonances(), rippleGame.activeRings());
        if (!summary.equals(lastRippleSummary)) {
            lastRippleSummary = summary;
            rippleHud.setText(summary);
        }
    }

    // --------------------------------------------------------- Mood Garden

    private static final int GARDEN_PER_ROW = 6;
    private static final double GARDEN_CELL_W = 760.0 / GARDEN_PER_ROW;
    private static final int GARDEN_MAX_VISIBLE = 12;

    private static double gardenCx(int idx) {
        return (idx % GARDEN_PER_ROW + 0.5) * GARDEN_CELL_W;
    }

    private static double gardenBaseY(int idx) {
        return 130 + (idx / GARDEN_PER_ROW) * 150;
    }

    private void showGarden() {
        stopBreathing();
        stopAlong();
        stopGames();
        sketchVisible = false;
        gardenVisible = true;
        activityTitle.setText("Mood Garden — grow a plant with your listening (Classical)");
        if (!gardenUiBuilt) {
            gardenUiBuilt = true;
            gardenHud.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 13));
            gardenHud.setTextFill(Color.web("#e2e8f0"));
            gardenHud.setWrapText(true);
            gardenCanvas.setOnMouseClicked(e -> waterAt(e.getX(), e.getY()));
        }
        Song cur = service.getCurrentSong();
        if (cur != null) {
            // The song you are listening to right now gets its seed (idempotent).
            garden().plant(cur.getId(), cur.getThemeKey(), cur.getTitle(), java.time.LocalDate.now());
        }
        lastGardenSummary = "";
        activityArea.getChildren().setAll(
                smallLabel("Every song you play plants a seed; it grows with real listening time. Tap a plant the instant the music peaks to water it (+4%)."),
                gardenCanvas, gardenHud);
        startGardenTimer();
    }

    private void startGardenTimer() {
        if (gardenTimer != null) return;
        gameLastNanos = -1;
        gardenTimer = new javafx.animation.AnimationTimer() {
            @Override
            public void handle(long now) {
                tickClock(now);
                renderGarden();
            }
        };
        gardenTimer.start();
    }

    private int plantIndexAt(double x, double y, int count) {
        int visible = Math.min(count, GARDEN_MAX_VISIBLE);
        for (int i = 0; i < visible; i++) {
            double cx = gardenCx(i);
            double base = gardenBaseY(i);
            if (x >= cx - GARDEN_CELL_W / 2 && x <= cx + GARDEN_CELL_W / 2
                    && y >= base - 125 && y <= base + 16) {
                return i;
            }
        }
        return -1;
    }

    private String gardenFeedback = "";
    private long gardenFeedbackUntilMs;

    private void waterAt(double x, double y) {
        aura.store.MoodGarden g = garden();
        List<aura.store.MoodGarden.Plant> plants = g.plants();
        int idx = plantIndexAt(x, y, plants.size());
        if (idx < 0) return;
        aura.store.MoodGarden.Plant p = plants.get(idx);
        long nowMs = System.currentTimeMillis();
        if (p.growth() >= aura.store.MoodGarden.MAX_GROWTH) {
            gardenFeedback = p.title() + " has fully bloomed — beautiful!";
            gardenFeedbackUntilMs = nowMs + 1400;
            return;
        }
        if (gameNow - lastGardenPeakSec <= 0.55) {
            g.water(p.songId());
            aura.store.MoodGarden.Plant after = g.get(p.songId());
            double growth = after == null ? p.growth() : after.growth();
            gardenFeedback = String.format("Watered %s on the beat → %s · %.0f%%",
                    p.title(), aura.store.MoodGarden.stageName(growth), growth);
            gardenFeedbackUntilMs = nowMs + 1600;
        } else {
            gardenFeedback = "Wait for a beat — tap the plant the instant the music peaks.";
            gardenFeedbackUntilMs = nowMs + 1600;
        }
    }

    private void renderGarden() {
        javafx.scene.canvas.GraphicsContext g = gardenCanvas.getGraphicsContext2D();
        double w = gardenCanvas.getWidth();
        double h = gardenCanvas.getHeight();

        g.setFill(Color.web("#0c1a2e"));
        g.fillRect(0, 0, w, h);
        // two terraces of soil
        g.setFill(Color.web("#241811"));
        g.fillRoundRect(10, 128, w - 20, 20, 8, 8);
        g.fillRoundRect(10, 278, w - 20, 20, 8, 8);

        aura.store.MoodGarden gdn = garden();
        List<aura.store.MoodGarden.Plant> plants = gdn.plants();
        Song cur = service.getCurrentSong();

        if (plants.isEmpty()) {
            g.setFill(Color.web("#94a3b8"));
            g.setFont(Font.font("Segoe UI", 14));
            g.setTextAlign(javafx.scene.text.TextAlignment.CENTER);
            g.fillText("No plants yet — press Play on a song; every song plants a seed.", w / 2, h / 2);
            g.setTextAlign(javafx.scene.text.TextAlignment.LEFT);
        }

        int visible = Math.min(plants.size(), GARDEN_MAX_VISIBLE);
        for (int i = 0; i < visible; i++) {
            aura.store.MoodGarden.Plant p = plants.get(i);
            double cx = gardenCx(i);
            double base = gardenBaseY(i);
            double growth = p.growth();
            int stage = aura.store.MoodGarden.stage(growth);
            boolean isCurrent = cur != null && cur.getId() != null && cur.getId().equals(p.songId());

            if (isCurrent) {
                g.setFill(Color.web("#22d3ee", 0.08));
                g.fillRoundRect(cx - GARDEN_CELL_W / 2 + 6, base - 125, GARDEN_CELL_W - 12, 141, 12, 12);
            }

            double stemH = 14 + growth * 0.95;
            double topY = base - stemH;
            if (stage == 0) {
                g.setFill(Color.web("#78716c"));
                g.fillOval(cx - 5, base - 7, 10, 7);
            } else {
                g.setStroke(Color.web("#4ade80"));
                g.setLineWidth(2.5);
                g.strokeLine(cx, base, cx, topY);
                if (stage >= 1) {
                    g.setFill(Color.web("#4ade80"));
                    double leafY = base - stemH * 0.55;
                    g.fillOval(cx - 17, leafY - 4, 17, 8);
                    g.fillOval(cx, leafY + 3, 17, 8);
                }
                if (stage == 3) {
                    g.setFill(Color.web(moodColor(p.mood())));
                    g.fillOval(cx - 6, topY - 7, 12, 12);
                } else if (stage == 4) {
                    g.setFill(Color.web(moodColor(p.mood())));
                    for (int k = 0; k < 6; k++) {
                        double a = k * Math.PI / 3.0;
                        g.fillOval(cx + Math.cos(a) * 7 - 5, topY + Math.sin(a) * 7 - 5, 10, 10);
                    }
                    g.setFill(Color.web("#fde68a"));
                    g.fillOval(cx - 4, topY - 4, 8, 8);
                }
            }

            g.setFill(Color.web("#94a3b8"));
            g.setFont(Font.font("Segoe UI", 10));
            g.setTextAlign(javafx.scene.text.TextAlignment.CENTER);
            g.fillText((int) Math.round(growth) + "%", cx, base + 14);
            if (isCurrent) {
                g.setFill(Color.web("#22d3ee"));
                g.setFont(Font.font("Segoe UI", FontWeight.BOLD, 11));
                g.fillText("♪ now playing", cx, Math.max(14, base - 132));
            }
            g.setTextAlign(javafx.scene.text.TextAlignment.LEFT);
            g.setTextAlign(javafx.scene.text.TextAlignment.LEFT);
        }

        if (System.currentTimeMillis() < gardenFeedbackUntilMs) {
            g.setFill(Color.WHITE);
            g.setFont(Font.font("Segoe UI", FontWeight.BOLD, 15));
            g.setTextAlign(javafx.scene.text.TextAlignment.CENTER);
            g.fillText(gardenFeedback, w / 2, 30);
            g.setTextAlign(javafx.scene.text.TextAlignment.LEFT);
        }

        String summary = String.format("%d plants · overall %.0f%% · %d bloomed%s",
                plants.size(), gdn.overallGrowth(), gdn.matureCount(),
                plants.size() > GARDEN_MAX_VISIBLE
                        ? " · " + (plants.size() - GARDEN_MAX_VISIBLE) + " older off-screen"
                        : "");
        if (!summary.equals(lastGardenSummary)) {
            lastGardenSummary = summary;
            gardenHud.setText(summary);
        }
    }

    private static String moodColor(String mood) {
        if (mood == null || mood.isBlank()) return "#22d3ee";
        return switch (mood.toLowerCase(java.util.Locale.ROOT)) {
            case "calm" -> "#38bdf8";
            case "classical" -> "#a78bfa";
            case "focus" -> "#34d399";
            case "happy", "pop" -> "#fbbf24";
            case "energetic" -> "#f43f5e";
            default -> "#22d3ee";
        };
    }

    private static String hexOf(Color c) {
        return String.format("#%02x%02x%02x",
                (int) Math.round(c.getRed() * 255),
                (int) Math.round(c.getGreen() * 255),
                (int) Math.round(c.getBlue() * 255));
    }
}
