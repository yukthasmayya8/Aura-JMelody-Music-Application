package aura.activity;

import aura.model.Song;
import aura.service.PlaybackService;
import aura.service.PlaybackService.PlaybackState;
import aura.theme.ThemeService.Theme;
import aura.theme.ThemeService.ThemeController;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;

import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Create page activities (Item 2): Sketch Studio + Draw Along. Split out of
 * the old {@code PlayDoView} when the navigation restructured — creation
 * tools live under <b>Create</b>, the music games moved to Relax › Unwind
 * ({@link UnwindView}), and the old breathing circle was superseded by
 * Relax's Breathing Volume.
 *
 * <p>Music keeps playing throughout: this view never touches playback except
 * reading state/theme, and its only timer (the Draw Along pace dot) stops when
 * the page or section is left.
 */
public class StudioView extends VBox {

    private final PlaybackService service;
    private final ThemeController themeController;
    private final Label nowPlaying = new Label("Nothing playing — press Play on Home or Player first.");
    private final Label activityTitle = new Label("Pick a studio tool");
    private final VBox activityArea = new VBox(12);
    private final javafx.scene.canvas.Canvas sketchCanvas = new javafx.scene.canvas.Canvas(760, 320);
    private boolean sketching;

    // ---- Sketch Studio ---------------------------------------------------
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

    // ---- Draw Along ------------------------------------------------------
    private final javafx.scene.canvas.Canvas alongCanvas = new javafx.scene.canvas.Canvas(760, 300);
    private GuidePath alongGuide = GuidePath.wave();
    /** Item 8 — the selected lesson drives the guide, hint and thumbnails. */
    private Lesson alongLesson = Lesson.all().get(0);
    /** Item 8 — three-state guide (Solid → Ghost → Off) replaces On/Off. */
    private GuideMode alongGuideMode = GuideMode.SOLID;
    /** Item 8 — scoring band + starting guide mode. */
    private Difficulty alongDifficulty = Difficulty.NORMAL;
    /** Item 8 — demo pen state (wall-clock; dies with the activity timer). */
    private boolean alongDemoOn;
    private double alongDemoMs;
    private boolean alongUiBuilt;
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
    private final Label alongLessonHint = new Label("");
    private int alongLastPct = -1;

    /** 28-colour palette (24+ required by the spec). */
    private static final int[] PALETTE = {
            0xFF000000, 0xFFFFFFFF, 0xFFEF4444, 0xFFF97316, 0xFFFBBF24, 0xFFEAB308,
            0xFF84CC16, 0xFF22C55E, 0xFF14B8A6, 0xFF06B6D4, 0xFF22D3EE, 0xFF0EA5E9,
            0xFF3B82F6, 0xFF6366F1, 0xFF8B5CF6, 0xFFA855F7, 0xFFD946EF, 0xFFEC4899,
            0xFFF43F5E, 0xFF94A3B8, 0xFF64748B, 0xFF475569, 0xFF78350F, 0xFF166534,
            0xFF0F766E, 0xFF1E3A8A, 0xFF7F1D1D, 0xFF312E81
    };

    public StudioView(PlaybackService service, ThemeController themeController) {
        this.service = service;
        this.themeController = themeController;
        build();
    }

    private void build() {
        nowPlaying.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 14));
        nowPlaying.setTextFill(Color.web("#e2e8f0"));
        nowPlaying.setWrapText(true);
        activityTitle.setFont(Font.font("Segoe UI", FontWeight.EXTRA_BOLD, 18));
        activityTitle.setTextFill(Color.WHITE);
        activityArea.setMinHeight(340);

        getChildren().addAll(nowPlaying, activityTitle, activityArea);
        setSpacing(12);
        setPadding(new Insets(4, 4, 4, 4));
        setMaxWidth(860);
        setAlignment(Pos.TOP_CENTER);

        service.stateProperty().addListener((obs, o, n) -> refreshNowPlaying());
        service.currentSongProperty().addListener((obs, o, n) -> refreshNowPlaying());
        themeController.currentThemeProperty().addListener((obs, o, n) -> {
            refreshNowPlaying();
            if (sketchVisible) updateMoodPalette(); // mood palette follows the playing song
        });
        refreshNowPlaying();
        showSketch();
    }

    private void refreshNowPlaying() {
        Song s = service.getCurrentSong();
        PlaybackState st = service.getState();
        Theme th = themeController.getCurrentTheme();
        String themeName = th == null ? "Default" : th.getDisplayName();
        if (s == null) {
            nowPlaying.setText("Nothing playing — press Play on Home or Player, then create with the music on.");
        } else {
            nowPlaying.setText("♪ Now playing: " + s + "  ·  " + st + "  ·  " + themeName + " mood");
        }
    }

    // --------------------------------------------------------- Sketch Studio

    public void showSketch() {
        stopAlong();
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
            // Seed the stroke with the press point: without it the first drag
            // would read livePoints.get(-1) (empty list) and throw.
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
                if (!livePoints.isEmpty()) {
                    double[] last = livePoints.get(livePoints.size() - 1);
                    if (Math.hypot(e.getX() - last[0], e.getY() - last[1]) >= 1.5) {
                        livePoints.add(new double[]{e.getX(), e.getY()});
                    }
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
                + "-fx-background-color: " + (selected ? "#a78bfa" : "rgba(255,255,255,0.12)") + ";"
                + "-fx-text-fill: " + (selected ? "#120d22" : "#e2e8f0") + ";"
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

    // ------------------------------------------------------- Draw Along

    public void showDrawAlong() {
        stopAlong();
        sketchVisible = false;
        activityTitle.setText("Draw Along 2.0 — pick a lesson, watch the demo pen, trace at the tempo of your music");
        if (!alongUiBuilt) {
            alongUiBuilt = true;
            buildAlongUi();
        }
        updateAlongPaceLabel();
        renderAlong();
        activityArea.getChildren().setAll(alongWorkspace());
        startAlongTimer();
    }

    /** Public opener for the --activity=along / --section=along launch flags. */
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
        Label hint = smallLabel("Pick a lesson thumbnail, watch the demo pen draw it once, then trace with your "
                + "mouse. The pace dot only moves while the music is playing — set the tempo and difficulty, "
                + "then press “Score my trace”.");

        // ---- Item 8: lesson thumbnails — a rendered preview of every guide ----
        List<Lesson> lessonList = Lesson.all();
        List<VBox> cards = new ArrayList<>();
        FlowPane lessonFlow = new FlowPane(8, 8);
        lessonFlow.setAlignment(Pos.CENTER_LEFT);
        alongLessonHint.setText(alongLesson.hint());
        alongLessonHint.setFont(Font.font("Segoe UI", 12));
        alongLessonHint.setTextFill(Color.web("#94a3b8"));
        alongLessonHint.setWrapText(true);
        for (Lesson lesson : lessonList) {
            final Lesson chosen = lesson;
            VBox card = lessonCard(lesson, lesson == alongLesson);
            card.setOnMouseClicked(e -> {
                alongLesson = chosen;
                alongGuide = chosen.path();
                alongScoreLabel.setText("");          // a different lesson invalidates the score
                alongLessonHint.setText(chosen.hint());
                for (int i = 0; i < cards.size(); i++) {
                    styleLessonCard(cards.get(i), lessonList.get(i) == alongLesson);
                }
                renderAlong();
            });
            cards.add(card);
            lessonFlow.getChildren().add(card);
        }

        Button guideBtn = new Button(alongGuideMode.buttonText());
        styleAlongButton(guideBtn, alongGuideMode != GuideMode.OFF);
        guideBtn.setOnAction(e -> {
            alongGuideMode = alongGuideMode.next();
            guideBtn.setText(alongGuideMode.buttonText());
            styleAlongButton(guideBtn, alongGuideMode != GuideMode.OFF);
            renderAlong();
        });

        // ---- Item 8: demo pen — wall-clock demonstration at the chosen tempo ----
        Button demoBtn = new Button(alongDemoOn ? "■ Stop demo pen" : "▶ Watch demo pen");
        styleAlongButton(demoBtn, alongDemoOn);
        demoBtn.setOnAction(e -> {
            alongDemoOn = !alongDemoOn;
            alongDemoMs = 0;                         // every run starts on clean paper
            demoBtn.setText(alongDemoOn ? "■ Stop demo pen" : "▶ Watch demo pen");
            styleAlongButton(demoBtn, alongDemoOn);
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
        scoreBtn.setStyle("-fx-background-color: #a78bfa; -fx-text-fill: #120d22; -fx-background-radius: 12;"
                + " -fx-padding: 7 14 7 14; -fx-cursor: hand; -fx-font-weight: bold;");
        scoreBtn.setOnAction(e -> scoreAlongTrace());

        HBox tools = new HBox(6, guideBtn, demoBtn, clearBtn, scoreBtn);
        tools.setAlignment(Pos.CENTER_LEFT);

        // ---- Item 8: difficulty — the tolerance below is what the scorer uses ----
        Label diffCap = smallLabel("Difficulty");
        HBox diffRow = new HBox(6, diffCap);
        diffRow.setAlignment(Pos.CENTER_LEFT);
        Label diffHint = smallLabel(alongDifficulty.hint());
        for (Difficulty d : Difficulty.values()) {
            final Difficulty chosen = d;
            Button b = new Button(d.label());
            styleAlongButton(b, d == alongDifficulty);
            b.setOnAction(e -> {
                alongDifficulty = chosen;
                alongTolerance = chosen.tolerancePx();
                alongGuideMode = chosen.initialMode();   // a fresh attempt starts where the difficulty says
                alongScoreLabel.setText("");             // a different band invalidates the score
                guideBtn.setText(alongGuideMode.buttonText());
                styleAlongButton(guideBtn, alongGuideMode != GuideMode.OFF);
                diffHint.setText(chosen.hint());
                for (javafx.scene.Node n : diffRow.getChildren()) {
                    if (n instanceof Button bb) styleAlongButton(bb, bb.getText().equals(chosen.label()));
                }
                renderAlong();
            });
            diffRow.getChildren().add(b);
        }
        diffRow.getChildren().add(diffHint);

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

        VBox box = new VBox(8, hint, lessonFlow, alongLessonHint, tools, diffRow, paceRow,
                alongScoreLabel, backdrop);
        box.setMaxWidth(800);
        return box;
    }

    /**
     * Item 8 — one lesson card: the guide rendered small (a real preview of
     * the trace, not an icon) above its name. Pure JavaFX drawing on a tiny
     * Canvas; the selected card gets the accent border.
     */
    private VBox lessonCard(Lesson lesson, boolean selected) {
        javafx.scene.canvas.Canvas thumb = new javafx.scene.canvas.Canvas(112, 64);
        var gc = thumb.getGraphicsContext2D();
        gc.clearRect(0, 0, 112, 64);
        Theme th = themeController.getCurrentTheme();
        Color accent = th == null ? Color.web("#a78bfa") : th.getAccentColor();
        List<double[]> pts = lesson.path().scaled(112, 64);
        double[][] a = toArrays(pts);
        gc.save();
        gc.setLineCap(javafx.scene.shape.StrokeLineCap.ROUND);
        gc.setLineJoin(javafx.scene.shape.StrokeLineJoin.ROUND);
        gc.setStroke(accent);
        gc.setLineWidth(2.5);
        gc.strokePolyline(a[0], a[1], a[0].length);
        gc.restore();
        Label name = new Label(lesson.name());
        name.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 11));
        name.setTextFill(Color.web("#e2e8f0"));
        VBox card = new VBox(3, thumb, name);
        card.setAlignment(Pos.CENTER);
        card.setPadding(new Insets(5));
        styleLessonCard(card, selected);
        return card;
    }

    /** Selected vs plain lesson card (accent border marks the live lesson). */
    private static void styleLessonCard(VBox card, boolean selected) {
        card.setStyle("-fx-background-radius: 10; -fx-border-radius: 10; -fx-border-width: 2;"
                + " -fx-cursor: hand;"
                + " -fx-background-color: " + (selected ? "rgba(34,211,238,0.22)" : "rgba(255,255,255,0.06)") + ";"
                + " -fx-border-color: " + (selected ? "#a78bfa" : "rgba(255,255,255,0.18)") + ";");
    }

    private static void styleAlongButton(Button b, boolean selected) {
        b.setFont(Font.font("Segoe UI", FontWeight.BOLD, 12));
        b.setStyle("-fx-background-radius: 10; -fx-padding: 7 12 7 12; -fx-cursor: hand;"
                + "-fx-background-color: " + (selected ? "#a78bfa" : "rgba(255,255,255,0.12)") + ";"
                + "-fx-text-fill: " + (selected ? "#120d22" : "#e2e8f0") + ";"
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

    /** Repaint guide, trace, demo pen and pace dot. */
    private void renderAlong() {
        int w = (int) alongCanvas.getWidth();
        int h = (int) alongCanvas.getHeight();
        if (w <= 0 || h <= 0) return;
        var gc = alongCanvas.getGraphicsContext2D();
        gc.clearRect(0, 0, w, h);
        Theme th = themeController.getCurrentTheme();
        Color accent = th == null ? Color.web("#a78bfa") : th.getAccentColor();

        List<double[]> guidePts = alongGuide.scaled(w, h);
        if (alongGuideMode.visible()) {
            double[][] pts = toArrays(guidePts);
            gc.save();
            if (alongGuideMode == GuideMode.SOLID) {
                gc.setLineDashes(7, 7);
                gc.setStroke(accent.deriveColor(0, 1, 1, 0.5));
                gc.setLineWidth(4);
            } else { // GHOST — a faint wash that stays out of the way
                gc.setStroke(accent.deriveColor(0, 1, 1, 0.16));
                gc.setLineWidth(6);
            }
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

        // Item 8 — demo pen: wall-clock ink trail + nib, drawn over the guide.
        if (alongDemoOn) {
            double progress = DemoPen.progressAt(alongDemoMs,
                    Pacing.secondsPerLap(alongBpm) * 1000);
            List<double[]> trail = DemoPen.trail(guidePts, progress);
            if (trail.size() >= 2) {
                gc.save();
                gc.setGlobalAlpha(0.85);
                gc.setStroke(Color.web("#fbbf24"));
                gc.setLineWidth(4);
                double[][] t = toArrays(trail);
                gc.strokePolyline(t[0], t[1], t[0].length);
                gc.restore();
            }
            double[] nib = DemoPen.nibAt(guidePts, progress);
            gc.setFill(Color.web("#fbbf24"));
            gc.fillOval(nib[0] - 7, nib[1] - 7, 14, 14);
            gc.setStroke(Color.WHITE);
            gc.setLineWidth(2);
            gc.strokeOval(nib[0] - 7, nib[1] - 7, 14, 14);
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
                // Item 8 — the demo pen runs on wall-clock time (music optional),
                // and stops being fed the moment the activity is left.
                if (alongDemoOn && dtMs > 0 && dtMs < 500) {
                    alongDemoMs += dtMs;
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
        alongDemoOn = false;   // the pen never survives leaving the activity
        alongDemoMs = 0;
    }

    /** Called by the app when the Create page hides or the window closes. */
    public void stopActivities() {
        stopAlong();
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
}

