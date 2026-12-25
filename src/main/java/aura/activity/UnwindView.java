package aura.activity;

import aura.model.Song;
import aura.service.PlaybackService;
import aura.service.PlaybackService.PlaybackState;
import aura.theme.ThemeService.Theme;
import aura.theme.ThemeService.ThemeController;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;

import java.util.ArrayList;
import java.util.List;

/**
 * Relax › Unwind (Item 2): the four music games — Memory Rhythm, Beat
 * Catcher, Ripple Pond and Mood Garden — plus the mood → game suggestion.
 * Split out of the old {@code PlayDoView} when the navigation restructured;
 * creation tools moved to {@link StudioView} (Create) and the old breathing
 * circle was superseded by Relax's Breathing Volume.
 *
 * <p>The games never touch playback: they only read state and the ONE
 * spectrum feed, and their shared clock advances only while the music is
 * actually PLAYING. {@link #stopActivities()} is called whenever the Relax
 * page is left or the window closes.
 */
public class UnwindView extends VBox {

    private final PlaybackService service;
    private final ThemeController themeController;
    private final Label nowPlaying = new Label("Nothing playing — press Play on Home or Player first.");
    private final Label moodHint = new Label("");
    private final Label activityTitle = new Label("Pick a game");
    private final VBox activityArea = new VBox(12);

    // ---- Memory Rhythm (Focus) ------------------------------------------
    private final GridPane memoryGrid = new GridPane();
    private final List<Integer> memoryPattern = new ArrayList<>();
    private int memoryStep;
    private boolean memoryAccepting;
    private final Label memoryStatus = new Label("Press Start pattern, watch the pads light up, then tap them in order.");

    // ---- Games: Beat Catcher, Ripple Pond, Mood Garden -------------------
    private final javafx.scene.canvas.Canvas beatCanvas = new javafx.scene.canvas.Canvas(760, 320);
    private final javafx.scene.canvas.Canvas rippleCanvas = new javafx.scene.canvas.Canvas(760, 320);
    private final javafx.scene.canvas.Canvas gardenCanvas = new javafx.scene.canvas.Canvas(760, 300);
    private final BeatCatcherGame beatGame = new BeatCatcherGame();
    private final RipplePondGame rippleGame = new RipplePondGame(760, 320);
    private final PeakDetector gardenPeaks = new PeakDetector();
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

    public UnwindView(PlaybackService service, ThemeController themeController) {
        this.service = service;
        this.themeController = themeController;
        build();
    }

    private void build() {
        Label title = new Label("Unwind — games to the music");
        title.setFont(Font.font("Segoe UI", FontWeight.EXTRA_BOLD, 26));
        title.setTextFill(Color.WHITE);
        Label sub = new Label("The music keeps playing and the games wait with it — no fail states, "
                + "just something to do while you listen.");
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

        Button autoBtn = actButton("✦ Match my mood");
        autoBtn.setTextFill(Color.web("#120d22"));
        autoBtn.setStyle("-fx-font-weight: bold; -fx-background-radius: 14; -fx-padding: 10 16 10 16;"
                + " -fx-background-color: #a78bfa; -fx-cursor: hand;");
        autoBtn.setOnAction(e -> showForMood(currentMoodKey()));
        Button memoryBtn = actButton("♪ Memory Rhythm (Focus)");
        memoryBtn.setOnAction(e -> showMemory());
        Button rippleBtn = actButton("◎ Ripple Pond (Calm)");
        rippleBtn.setOnAction(e -> showRipple());
        Button gardenBtn = actButton("❀ Mood Garden (Classical)");
        gardenBtn.setOnAction(e -> showGarden());
        Button beatBtn = actButton("⚡ Beat Catcher (Energetic)");
        beatBtn.setOnAction(e -> showBeat());
        FlowPane row = new FlowPane(10, 10, autoBtn, memoryBtn, rippleBtn, gardenBtn, beatBtn);
        row.setPrefWrapLength(780);
        row.setMaxWidth(800);

        activityArea.setMinHeight(340);
        showMemory();

        getChildren().addAll(title, sub, nowPlaying, moodHint, row, activityTitle, activityArea);
        setSpacing(12);
        setPadding(new javafx.geometry.Insets(4, 4, 4, 4));
        setMaxWidth(860);
        setAlignment(Pos.TOP_CENTER);

        service.stateProperty().addListener((obs, o, n) -> refreshNowPlaying());
        service.currentSongProperty().addListener((obs, o, n) -> refreshNowPlaying());
        // The ONE spectrum feed — routed to whichever game is open.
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
        themeController.currentThemeProperty().addListener((obs, o, n) -> refreshNowPlaying());
        refreshNowPlaying();
    }

    private Button actButton(String text) {
        Button b = new Button(text);
        b.setFont(Font.font("Segoe UI", FontWeight.BOLD, 13));
        b.setStyle("-fx-background-radius: 14; -fx-padding: 10 16 10 16;"
                + " -fx-background-color: rgba(255,255,255,0.12); -fx-text-fill: #e2e8f0; -fx-cursor: hand;");
        return b;
    }

    private String currentMoodKey() {
        Song s = service.getCurrentSong();
        if (s != null && s.getThemeKey() != null && !s.getThemeKey().isBlank()) {
            return s.getThemeKey().strip().toLowerCase(java.util.Locale.ROOT);
        }
        Theme th = themeController.getCurrentTheme();
        return th == null ? "default" : th.getKey();
    }

    private void refreshNowPlaying() {
        Song s = service.getCurrentSong();
        PlaybackState st = service.getState();
        Theme th = themeController.getCurrentTheme();
        String themeName = th == null ? "Default" : th.getDisplayName();
        if (s == null) {
            nowPlaying.setText("Nothing playing — press Play on Home or Player, then come back and unwind.");
            moodHint.setText("Suggested now: Memory Rhythm");
        } else {
            nowPlaying.setText("♪ Now playing: " + s + "  ·  " + st + "  ·  " + themeName + " mood");
            moodHint.setText("Suggested for " + themeName + ": " + suggestionFor(currentMoodKey()));
        }
    }

    /** Mood → game suggestion (Song Quiz and the old circle breathing are gone). */
    static String suggestionFor(String moodKey) {
        if (moodKey == null) return "Memory Rhythm";
        return switch (moodKey.toLowerCase(java.util.Locale.ROOT)) {
            case "calm" -> "Ripple Pond (meet the music's ripples)";
            case "classical" -> "Mood Garden (grow a plant with your listening)";
            case "focus" -> "Memory Rhythm (tap the pattern back)";
            case "happy", "pop" -> "Beat Catcher (notes fall on the beat — tap to score)";
            case "energetic" -> "Beat Catcher (notes fall on the beat — tap to score)";
            default -> "Memory Rhythm";
        };
    }

    private void showForMood(String moodKey) {
        switch (moodKey == null ? "" : moodKey.toLowerCase(java.util.Locale.ROOT)) {
            case "calm" -> showRipple();
            case "classical" -> showGarden();
            case "focus" -> showMemory();
            case "energetic", "happy", "pop" -> showBeat();
            default -> showMemory();
        }
    }

    private Label smallLabel(String text) {
        Label l = new Label(text);
        l.setFont(Font.font("Segoe UI", 12.5));
        l.setTextFill(Color.web("#94a3b8"));
        l.setWrapText(true);
        l.setMaxWidth(760);
        return l;
    }

    // ------------------------------------------------------ Memory Rhythm

    private void showMemory() {
        stopGames();
        activityTitle.setText("Memory Rhythm — Focus game");
        memoryPattern.clear();
        memoryStep = 0;
        memoryAccepting = false;
        memoryStatus.setText("Press Start pattern, watch the pads light up, then tap them in order.");
        Button start = actButton("▶ Start pattern");
        start.setOnAction(e -> startMemory());
        memoryGrid.getChildren().clear();
        memoryGrid.setHgap(10);
        memoryGrid.setVgap(10);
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
        memoryStep = 0;
        memoryAccepting = false;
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
        seq.setOnFinished(e -> {
            memoryAccepting = true;
            memoryStatus.setText("Your turn — tap the 4 pads in order.");
        });
        seq.play();
    }

    private void flashPad(int idx, boolean on) {
        memoryGrid.getChildren().stream()
                .filter(n -> GridPane.getColumnIndex(n) == idx % 2 && GridPane.getRowIndex(n) == idx / 2)
                .findFirst().ifPresent(n -> ((Button) n).setStyle("-fx-background-radius: 18; -fx-background-color: "
                        + (on ? "#a78bfa" : "rgba(255,255,255,0.12)") + "; -fx-text-fill: "
                        + (on ? "#120d22" : "#e2e8f0") + "; -fx-cursor: hand;"));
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

    // ================================================ the three Phase 5 games

    /** Stop every game timer (called before showing any other activity). */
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
        stopGames();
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
        return beatCanvas.getWidth() / BeatCatcherGame.LANES;
    }

    private void beatLaneTap(double x) {
        int lane = (int) Math.max(0, Math.min(
                BeatCatcherGame.LANES - 1, x / laneWidth()));
        long nowMs = System.currentTimeMillis();
        switch (beatGame.tap(lane, gameNow)) {
            case PERFECT -> {
                beatFeedback = "PERFECT +" + BeatCatcherGame.SCORE_PERFECT;
                beatFeedbackUntilMs = nowMs + 550;
            }
            case GOOD -> {
                beatFeedback = "GOOD +" + BeatCatcherGame.SCORE_GOOD;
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

        g.setFill(Color.web("#120d22"));
        g.fillRect(0, 0, w, h);
        g.setFill(Color.web("#ffffff", 0.03));
        for (int i = 0; i < BeatCatcherGame.LANES; i += 2) {
            g.fillRect(i * laneW, 0, laneW, h);
        }
        g.setStroke(Color.web("#334155"));
        g.setLineWidth(1);
        for (int i = 1; i < BeatCatcherGame.LANES; i++) {
            g.strokeLine(i * laneW, 0, i * laneW, h);
        }

        Theme th = themeController.getCurrentTheme();
        Color accent = th == null ? Color.web("#a78bfa") : th.getAccentColor();

        g.setStroke(accent);
        g.setLineWidth(2);
        g.strokeLine(0, hitY, w, hitY);
        g.setFill(Color.web("#94a3b8"));
        g.setFont(Font.font("Segoe UI", FontWeight.BOLD, 13));
        String[] keys = {"A", "S", "D", "F"};
        for (int i = 0; i < BeatCatcherGame.LANES; i++) {
            g.fillText(keys[i], i * laneW + laneW / 2 - 4, h - 16);
        }

        double topY = 14;
        for (BeatCatcherGame.Note n : beatGame.activeNotes()) {
            double p = (n.hitTimeSec - gameNow) / BeatCatcherGame.TRAVEL_SEC;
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
        stopGames();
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
        String accentHex = th == null ? "#a78bfa" : hexOf(th.getAccentColor());
        for (RipplePondGame.Ring r : rippleGame.rings()) {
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
        stopGames();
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
                g.setFill(Color.web("#a78bfa", 0.08));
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
                g.setFill(Color.web("#a78bfa"));
                g.setFont(Font.font("Segoe UI", FontWeight.BOLD, 11));
                g.fillText("♪ now playing", cx, Math.max(14, base - 132));
            }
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
        if (mood == null || mood.isBlank()) return "#a78bfa";
        return switch (mood.toLowerCase(java.util.Locale.ROOT)) {
            case "calm" -> "#38bdf8";
            case "classical" -> "#a78bfa";
            case "focus" -> "#34d399";
            case "happy", "pop" -> "#fbbf24";
            case "energetic" -> "#f43f5e";
            default -> "#a78bfa";
        };
    }

    private static String hexOf(Color c) {
        return String.format("#%02x%02x%02x",
                (int) Math.round(c.getRed() * 255),
                (int) Math.round(c.getGreen() * 255),
                (int) Math.round(c.getBlue() * 255));
    }

    // --------------------------------------------------------------- public API

    /**
     * Open a game directly — used by the {@code --game=beat|ripple|garden}
     * and {@code --section=unwind} launch flags for screenshots and the demo
     * script (a real user reaches the same code through the buttons above).
     */
    public void openGame(String game) {
        switch (game == null ? "" : game.toLowerCase(java.util.Locale.ROOT)) {
            case "beat" -> showBeat();
            case "ripple" -> showRipple();
            case "garden" -> showGarden();
            case "memory" -> showMemory();
            default -> { }
        }
    }

    /** Called by the app when the Relax page hides or the window closes. */
    public void stopActivities() {
        stopGames();
        if (garden != null) garden.save(); // flush real growth, never per frame
    }
}

