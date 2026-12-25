package aura.ui;

import aura.activity.StressBusterGame;
import aura.activity.UnwindView;
import aura.service.BreathingPatterns;
import aura.service.BreathingTimer;
import aura.service.PlaybackService;
import aura.service.PlaybackService.PlaybackState;
import aura.service.SleepTimer;
import javafx.animation.AnimationTimer;
import javafx.animation.PauseTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.util.Duration;

import java.util.List;
import java.util.Locale;

/**
 * Relax page (Item 2): Mood Journey, Breathing Volume, Wind-down timer,
 * Stress Buster and Unwind (the music games), switched by section chips so
 * only one section is on screen — and only that section's timers run.
 *
 * <p>All music interaction goes through the ONE shared {@link PlaybackService}
 * (breathing swells its volume, wind-down fades it, the games only read it).
 * {@link #stopTransient()} runs whenever the page is left: breathing stops and
 * restores the volume, game timers stop. The wind-down deliberately continues
 * — it is a property of the music, not of this page.
 */
public class RelaxView extends VBox {

    private static final String[] KEYS = {"journey", "breathe", "wind", "stress", "unwind", "scenes"};

    private final PlaybackService service;
    private final BreathingTimer breathing;
    private final MoodJourneyView journey;
    private final UnwindView unwind;
    private final Runnable openRelaxMode;
    private final Runnable openVisualMode;
    private final aura.ui.AmbientSceneCanvas scenesCanvas = new aura.ui.AmbientSceneCanvas();

    private String section = "journey";
    private final Button chipJourney = chip("Mood Journey", "journey");
    private final Button chipBreathe = chip("Breathe", "breathe");
    private final Button chipWind = chip("Wind down", "wind");
    private final Button chipStress = chip("Stress Buster", "stress");
    private final Button chipUnwind = chip("Unwind", "unwind");
    private final Button chipScenes = chip("Scenes", "scenes");
    private final VBox content = new VBox(4);

    // ---- Breathe section
    private final ComboBox<String> patternBox = new ComboBox<>();
    private final Button breatheBtn = new Button("Start breathing");
    private final Label breathePhase = new Label("Not breathing yet — pick a pattern and press Start.");
    private final Label breatheReadout = new Label("");
    private final Label breatheStatus = new Label("");
    private final ProgressBar breatheBar = new ProgressBar(0);
    private final Circle breathCircle = new Circle(70);
    private final List<String> patternKeys = List.of(
            BreathingPatterns.fourFour().key(), BreathingPatterns.box().key(),
            BreathingPatterns.fourSevenEight().key());

    // ---- Wind-down section
    private final ComboBox<String> windBox = new ComboBox<>();
    private final Button windBtn = new Button("Start wind-down");
    private final Label windReadout = new Label("");
    private final Label windStatus = new Label("");

    // ---- Stress Buster section
    private final javafx.scene.canvas.Canvas stressCanvas = new javafx.scene.canvas.Canvas(760, 300);
    private final StressBusterGame stressGame = new StressBusterGame();
    private final Label stressHud = new Label("");
    private AnimationTimer stressTimer;
    private long stressLastNanos = -1;
    private String lastStressHud = "";

    private final Label statusLabel = new Label("");
    private PauseTransition statusHide = new PauseTransition(Duration.millis(3200));

    private static final String FIELD =
            "-fx-background-color: rgba(255,255,255,0.10); -fx-background-radius: 12;"
            + " -fx-text-fill: #e2e8f0; -fx-padding: 6 10 6 10;";
    private static final String BTN =
            "-fx-background-color: rgba(255,255,255,0.12); -fx-text-fill: #e2e8f0;"
            + " -fx-background-radius: 10; -fx-cursor: hand; -fx-padding: 6 12 6 12;";

    public RelaxView(PlaybackService service, BreathingTimer breathing,
                     MoodJourneyView journey, UnwindView unwind, Runnable openRelaxMode,
                     Runnable openVisualMode) {
        this.service = service;
        this.breathing = breathing;
        this.journey = journey;
        this.unwind = unwind;
        this.openRelaxMode = openRelaxMode == null ? () -> { } : openRelaxMode;
        this.openVisualMode = openVisualMode == null ? () -> { } : openVisualMode;
        build();
        showSection("journey");
    }

    // --------------------------------------------------------------- layout

    private void build() {
        Label title = new Label("Relax");
        title.setFont(Font.font("Segoe UI", FontWeight.EXTRA_BOLD, 26));
        title.setTextFill(Color.WHITE);

        Label intro = new Label("Eyes on: pick a flow. Eyes closed: the screen goes near-black and the "
                + "music itself guides your breath. Everything here reads the one shared playback — "
                + "nothing ever starts a second player.");
        intro.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 13));
        intro.setTextFill(Color.web("#6ee7b7"));
        intro.setWrapText(true);
        intro.setMaxWidth(820);

        Button relaxModeBtn = new Button("◐ Near-black Relax mode");
        relaxModeBtn.setStyle("-fx-background-color: #a78bfa; -fx-text-fill: #120d22;"
                + " -fx-background-radius: 12; -fx-font-weight: bold; -fx-padding: 8 16 8 16; -fx-cursor: hand;");
        relaxModeBtn.setOnAction(e -> openRelaxMode.run());

        statusLabel.setFont(Font.font("Segoe UI", 12));
        statusLabel.setTextFill(Color.web("#6ee7b7"));
        statusHide.setOnFinished(e -> statusLabel.setText(""));

        HBox head = new HBox(14, relaxModeBtn, statusLabel);
        head.setAlignment(Pos.CENTER_LEFT);

        HBox chips = new HBox(8, chipJourney, chipBreathe, chipWind, chipStress, chipUnwind, chipScenes);
        chips.setAlignment(Pos.CENTER_LEFT);

        buildBreathe();
        buildWind();
        buildStress();
        buildScenes();

        content.getChildren().setAll(journey, breatheSection, windSection, stressSection, unwind, scenesSection);
        content.setMaxWidth(900);

        getChildren().addAll(title, intro, head, chips, content);
        setSpacing(12);
        setPadding(new Insets(20, 26, 22, 26));
        setMaxWidth(940);
        setAlignment(Pos.TOP_CENTER);
    }

    private Button chip(String text, String key) {
        Button b = new Button(text);
        b.setOnAction(e -> showSection(key));
        styleChip(b, false);
        return b;
    }

    private void styleChip(Button b, boolean selected) {
        b.setFont(Font.font("Segoe UI", FontWeight.BOLD, 13));
        b.setStyle("-fx-background-radius: 14; -fx-padding: 8 15 8 15; -fx-cursor: hand;"
                + " -fx-background-color: " + (selected ? "#a78bfa" : "rgba(255,255,255,0.12)") + ";"
                + " -fx-text-fill: " + (selected ? "#120d22" : "#e2e8f0") + ";");
    }

    private static Label sectionTitle(String text) {
        Label l = new Label(text);
        l.setFont(Font.font("Segoe UI", FontWeight.EXTRA_BOLD, 17));
        l.setTextFill(Color.WHITE);
        return l;
    }

    /** Light-on-dark button cell (the default cell keeps the theme's dark text). */
    private static javafx.scene.control.ListCell<String> comboCell() {
        return new javafx.scene.control.ListCell<>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item);
                setTextFill(Color.web("#e2e8f0"));
            }
        };
    }

    private static Label hint(String text) {
        Label l = new Label(text);
        l.setFont(Font.font("Segoe UI", 12.5));
        l.setTextFill(Color.web("#94a3b8"));
        l.setWrapText(true);
        l.setMaxWidth(780);
        return l;
    }

    // ------------------------------------------------------------ Breathe

    private VBox breatheSection;

    private void buildBreathe() {
        for (BreathingPatterns.Pattern p : BreathingPatterns.all()) patternBox.getItems().add(p.label());
        patternBox.setValue(BreathingPatterns.fourFour().label());
        patternBox.setStyle(FIELD);
        patternBox.setButtonCell(comboCell());
        patternBox.setPrefWidth(210);

        breatheBtn.setStyle(BTN);
        breatheBtn.setOnAction(e -> {
            if (breathing.isRunning()) {
                breathing.stop();
            } else {
                int idx = Math.max(0, patternBox.getSelectionModel().getSelectedIndex());
                breathing.start(patternKeys.get(idx));
                // a refused start leaves blockedReason, which the status label shows
            }
        });
        breathing.runningProperty().addListener((obs, o, n) ->
                breatheBtn.setText(Boolean.TRUE.equals(n) ? "Stop breathing" : "Start breathing"));
        breatheBtn.setText(breathing.isRunning() ? "Stop breathing" : "Start breathing");

        breathePhase.setFont(Font.font("Segoe UI", FontWeight.BOLD, 18));
        breathePhase.setTextFill(Color.WHITE);
        breatheReadout.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 12));
        breatheReadout.setTextFill(Color.web("#a5b4fc"));
        breathing.phaseLabelProperty().addListener((obs, o, n) -> breathePhase.setText(
                n == null || n.isBlank() ? "Not breathing yet — pick a pattern and press Start." : phaseCopy(n)));
        breathing.readoutProperty().addListener((obs, o, n) -> breatheReadout.setText(n == null ? "" : n));
        breathePhase.setText(breathing.isRunning() ? phaseCopy(breathing.getPhaseLabel())
                : "Not breathing yet — pick a pattern and press Start.");
        breatheReadout.setText(breathing.getReadout());

        breatheBar.setMaxWidth(420);
        breatheBar.progressProperty().bind(breathing.phaseProgressProperty());

        breatheStatus.setFont(Font.font("Segoe UI", 12));
        breatheStatus.setTextFill(Color.web("#fbbf24"));
        breatheStatus.setWrapText(true);
        breathing.blockedReasonProperty().addListener((obs, o, n) -> {
            breatheStatus.setText(n == null ? "" : n);
            if (n != null && !n.isBlank()) flash(n); // visible even from another section
        });
        breatheStatus.setText(breathing.getBlockedReason());

        // The circle follows the live volume swell: floor → small, peak → big.
        breathCircle.setFill(Color.web("#1f83d8"));
        breathCircle.setStroke(Color.web("#7dd3fc"));
        breathCircle.setStrokeWidth(2);
        breathing.scaleProperty().addListener((obs, o, n) -> updateBreathCircle());
        breathing.runningProperty().addListener((obs, o, n) -> updateBreathCircle());
        updateBreathCircle();

        Label circleCap = hint("The circle grows as the volume swells and eases as it fades — "
                + "breathe with it (floor " + (int) Math.round(BreathingTimer.MIN_SCALE * 100) + "%).");
        StackPane circleBox = new StackPane(breathCircle);
        circleBox.setMinHeight(170);
        circleBox.setMaxWidth(240);

        VBox controls = new VBox(8,
                new HBox(10, new Caption("Pattern"), patternBox),
                new HBox(10, breatheBtn, breathePhase),
                breatheBar, breatheReadout, breatheStatus, circleCap);
        controls.setAlignment(Pos.CENTER_LEFT);

        HBox row = new HBox(24, circleBox, controls);
        row.setAlignment(Pos.CENTER_LEFT);

        breatheSection = new VBox(10, sectionTitle("Breathing Volume — 4-4, box, 4-7-8"), row,
                hint("The music's own volume guides the breath. A focus session or a wind-down owns "
                        + "the volume, so starting either stops breathing (and says so)."));
        breatheSection.setPadding(new Insets(6));
    }

    private static String phaseCopy(String phase) {
        return switch (phase) {
            case "Inhale" -> "Breathe in…";
            case "Exhale" -> "Breathe out…";
            default -> "Hold…";
        };
    }

    private void updateBreathCircle() {
        if (breathing.isRunning()) {
            double s = breathing.scaleProperty().get();
            double t = (s - BreathingTimer.MIN_SCALE) / (1.0 - BreathingTimer.MIN_SCALE);
            breathCircle.setRadius(55 + 75 * Math.max(0, Math.min(1, t)));
            breathCircle.setFill(Color.web("#2563eb"));
        } else {
            breathCircle.setRadius(70);
            breathCircle.setFill(Color.web("#1f83d8"));
        }
    }

    // ------------------------------------------------------- Wind-down

    private VBox windSection;

    private void buildWind() {
        windBox.getItems().addAll("15 min", "30 min", "45 min", "60 min");
        windBox.setValue("30 min");
        windBox.setStyle(FIELD);
        windBox.setButtonCell(comboCell());
        windBox.setPrefWidth(110);

        windBtn.setStyle(BTN);
        windBtn.setOnAction(e -> {
            if (service.isSleepActive()) {
                service.cancelSleepTimer();
                windStatus.setText("Wind-down cancelled — your volume is back.");
            } else {
                int minutes = parseMinutes(windBox.getValue(), 30);
                service.startSleepTimer(minutes);
                windStatus.setText("Wind-down started — enjoy the music; it fades at the end.");
            }
        });

        windReadout.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 13));
        windReadout.setTextFill(Color.web("#a5b4fc"));
        windReadout.setWrapText(true);
        service.sleepRemainingProperty().addListener((obs, o, n) -> {
            long ms = n == null ? 0 : n.longValue();
            boolean active = ms > 0;
            windBtn.setText(active ? "Cancel wind-down" : "Start wind-down");
            windReadout.setText(active
                    ? "Fading out in " + SleepTimer.formatRemaining(ms)
                            + " — the volume eases down over the last 10 seconds, then playback pauses."
                    : "Not active — pick how long you'd like to listen.");
        });
        long ms = service.sleepRemainingProperty().get();
        windBtn.setText(ms > 0 ? "Cancel wind-down" : "Start wind-down");
        windReadout.setText(ms > 0
                ? "Fading out in " + SleepTimer.formatRemaining(ms) + " — the volume eases down over the last 10 seconds, then playback pauses."
                : "Not active — pick how long you'd like to listen.");

        windStatus.setFont(Font.font("Segoe UI", 12));
        windStatus.setTextFill(Color.web("#6ee7b7"));
        windStatus.setWrapText(true);

        windSection = new VBox(10, sectionTitle("Wind-down timer"),
                new HBox(10, new Caption("Listen for"), windBox, windBtn),
                windReadout, windStatus,
                hint("Same sleep timer as the Player: the fade is a real volume ramp on the one shared "
                        + "service, and cancelling restores your level. It keeps running if you leave this page."));
        windSection.setPadding(new Insets(6));
    }

    // ---------------------------------------------------- Stress Buster

    private VBox stressSection;

    private void buildStress() {
        stressCanvas.setStyle("-fx-background-color: transparent;");
        stressCanvas.setOnMouseClicked(e -> stressGame.tap(e.getX(), e.getY()));

        stressHud.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 13));
        stressHud.setTextFill(Color.web("#e2e8f0"));
        stressHud.setWrapText(true);

        StackPane backdrop = new StackPane(stressCanvas);
        backdrop.setStyle("-fx-background-color: rgba(255,255,255,0.06); -fx-background-radius: 16;"
                + " -fx-border-color: rgba(255,255,255,0.22); -fx-border-radius: 16; -fx-border-width: 1;");
        backdrop.setPadding(new Insets(6));
        backdrop.setMaxWidth(790);

        stressSection = new VBox(10, sectionTitle("Stress Buster — pop the bubbles"),
                hint("Bubbles rise while the music plays — tap to pop one. If one floats away it just "
                        + "floats away; there is no fail state. The pond waits with the music."),
                backdrop, stressHud);
        stressSection.setPadding(new Insets(6));
    }

    private void startStress() {
        if (stressTimer != null) return;
        stressLastNanos = -1;
        stressTimer = new AnimationTimer() {
            @Override
            public void handle(long now) {
                if (stressLastNanos < 0) {
                    stressLastNanos = now;
                    return;
                }
                double dt = (now - stressLastNanos) / 1_000_000_000.0;
                stressLastNanos = now;
                if (dt > 0 && dt < 0.5 && service.getState() == PlaybackState.PLAYING) {
                    stressGame.update(dt);
                }
                renderStress();
            }
        };
        stressTimer.start();
        renderStress();
    }

    private void stopStress() {
        if (stressTimer != null) {
            stressTimer.stop();
            stressTimer = null;
        }
        stressLastNanos = -1;
    }

    private void renderStress() {
        javafx.scene.canvas.GraphicsContext g = stressCanvas.getGraphicsContext2D();
        double w = stressCanvas.getWidth();
        double h = stressCanvas.getHeight();
        g.setFill(Color.web("#0c1a2e"));
        g.fillRect(0, 0, w, h);
        g.setStroke(Color.web("#12234a"));
        g.setLineWidth(1);
        for (int i = 1; i < 5; i++) g.strokeLine(0, i * h / 5.0, w, i * h / 5.0);

        for (StressBusterGame.Bubble b : stressGame.bubbles()) {
            g.setFill(Color.web("#a78bfa", 0.28));
            g.setStroke(Color.web("#c4b5fd", 0.9));
            g.setLineWidth(2);
            g.fillOval(b.x() - b.radius(), b.y() - b.radius(), b.radius() * 2, b.radius() * 2);
            g.strokeOval(b.x() - b.radius(), b.y() - b.radius(), b.radius() * 2, b.radius() * 2);
            g.setFill(Color.web("#ffffff", 0.35));
            g.fillOval(b.x() - b.radius() * 0.35, b.y() - b.radius() * 0.55,
                    b.radius() * 0.35, b.radius() * 0.25);
        }

        String hud = String.format("Popped %d · floated away %d · %s",
                stressGame.getPopped(), stressGame.getFloated(),
                SleepTimer.formatRemaining((long) (stressGame.getElapsed() * 1000)));
        if (!hud.equals(lastStressHud)) {
            lastStressHud = hud;
            stressHud.setText(hud);
        }
    }

    // -------------------------------------------------------------- Scenes

    private VBox scenesSection;
    private final Label scenesName = new Label("");
    private final java.util.List<Button> sceneChips = new java.util.ArrayList<>();

    private void buildScenes() {
        for (aura.service.AmbientScenes.Scene s : aura.service.AmbientScenes.all()) {
            Button b = new Button(s.name());
            b.setFont(Font.font("Segoe UI", FontWeight.BOLD, 12.5));
            b.setOnAction(e -> {
                scenesCanvas.setScene(s.id());
                refreshSceneChips();
                scenesName.setText(s.hint());
            });
            sceneChips.add(b);
        }
        HBox picker = new HBox(8, sceneChips.toArray(new Button[0]));
        picker.setAlignment(Pos.CENTER_LEFT);

        scenesCanvas.setPrefHeight(240);
        scenesCanvas.setMinHeight(240);
        StackPane backdrop = new StackPane(scenesCanvas);
        backdrop.setStyle("-fx-background-color: rgba(255,255,255,0.06); -fx-background-radius: 16;"
                + " -fx-border-color: rgba(255,255,255,0.22); -fx-border-radius: 16; -fx-border-width: 1;");
        backdrop.setPadding(new Insets(6));
        backdrop.setMaxWidth(900);

        Button visualBtn = new Button("▣ Open Visual Mode (fullscreen)");
        visualBtn.setStyle("-fx-background-color: #a78bfa; -fx-text-fill: #120d22;"
                + " -fx-background-radius: 12; -fx-font-weight: bold; -fx-padding: 8 16 8 16; -fx-cursor: hand;");
        visualBtn.setOnAction(e -> openVisualMode.run());

        scenesName.setFont(Font.font("Segoe UI", 12.5));
        scenesName.setTextFill(Color.web("#94a3b8"));
        scenesName.setWrapText(true);
        scenesName.setMaxWidth(780);
        scenesName.setText(aura.service.AmbientScenes.ALL.get(0).hint());

        scenesSection = new VBox(10, sectionTitle("Ambient scenes — six Canvas visuals"),
                hint("Pure decoration over the music: scenes never touch playback or volume. "
                        + "With Reduce motion on (Settings), each scene draws one still frame instead of moving."),
                picker, backdrop, new HBox(10, visualBtn, scenesName));
        scenesSection.setPadding(new Insets(6));
        refreshSceneChips();
    }

    private void refreshSceneChips() {
        String current = scenesCanvas.sceneId();
        for (int i = 0; i < sceneChips.size(); i++) {
            boolean selected = aura.service.AmbientScenes.ALL.get(i).id().equals(current);
            styleChip(sceneChips.get(i), selected);
        }
    }

    /** Settings › Accessibility — Reduce motion reaches the scene renderer. */
    public void setSceneMotion(java.util.function.BooleanSupplier supplier) {
        scenesCanvas.setReduceMotion(supplier);
        scenesCanvas.refreshMotion();
    }

    /**
     * The fullscreen Visual Mode opened: pause the preview behind it so only
     * one scene timer runs (the mode's own). The preview resumes when the
     * mode closes (visualMode.setOnHidden → refresh()).
     */
    public void suspendScenes() {
        scenesCanvas.deactivate();
    }

    /** The scene the preview is on — Visual Mode opens on the same one. */
    public String sceneId() {
        return scenesCanvas.sceneId();
    }

    // -------------------------------------------------------------- misc

    private static final class Caption extends Label {
        Caption(String text) {
            super(text);
            setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 13));
            setTextFill(Color.web("#e2e8f0"));
        }
    }

    /**
     * Show one section (chips, {@code --section=} flag). Switching away stops
     * the leaving section's timers: breathing restores the volume, the stress
     * pond stops, Unwind's games stop. The wind-down is service state and
     * deliberately keeps running.
     */
    public void showSection(String key) {
        String k = key == null ? "" : key.toLowerCase(Locale.ROOT).strip();
        if (!List.of(KEYS).contains(k)) k = "journey";
        if (k.equals(section)) {
            applySection();
            return;
        }
        if ("breathe".equals(section)) breathing.stop();
        if ("stress".equals(section)) stopStress();
        if ("unwind".equals(section)) unwind.stopActivities();
        if ("scenes".equals(section)) scenesCanvas.deactivate();
        section = k;
        if ("stress".equals(section)) {
            stressGame.reset();
            lastStressHud = "";
            stressHud.setText("");
            startStress();
        }
        if ("scenes".equals(section)) scenesCanvas.activate();
        applySection();
    }

    private void applySection() {
        int idx = List.of(KEYS).indexOf(section);
        for (int i = 0; i < content.getChildren().size(); i++) {
            boolean on = i == idx;
            content.getChildren().get(i).setVisible(on);
            content.getChildren().get(i).setManaged(on);
        }
        styleChip(chipJourney, "journey".equals(section));
        styleChip(chipBreathe, "breathe".equals(section));
        styleChip(chipWind, "wind".equals(section));
        styleChip(chipStress, "stress".equals(section));
        styleChip(chipUnwind, "unwind".equals(section));
        styleChip(chipScenes, "scenes".equals(section));
    }

    /**
     * Called every time the page is shown — and when Visual Mode closes, so
     * the scenes preview (suspended behind the mode) starts again.
     */
    public void refresh() {
        applySection();
        if ("scenes".equals(section)) scenesCanvas.activate(); // idempotent
    }

    /**
     * Leaving the Relax page (or closing the window): stop everything that
     * belongs to this page. The wind-down stays — it belongs to the music.
     */
    public void stopTransient() {
        breathing.stop();
        stopStress();
        unwind.stopActivities();
        scenesCanvas.deactivate();
    }

    private void flash(String message) {
        statusLabel.setText(message);
        statusHide.playFromStart();
    }

    private static int parseMinutes(String text, int fallback) {
        if (text == null) return fallback;
        String digits = text.replaceAll("[^0-9]", "");
        try {
            return digits.isEmpty() ? fallback : Integer.parseInt(digits);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}

