package aura.ui;

import aura.service.BreathingTimer;
import aura.service.PlaybackService;
import aura.service.PlaybackService.PlaybackState;
import aura.service.SleepTimer;
import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.event.EventHandler;
import javafx.geometry.Pos;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.util.Duration;

/**
 * Near-black Relax mode (Item 2): a full-window overlay that hides all
 * chrome. The breathing circle follows the shared {@link BreathingTimer} —
 * the music itself guides the breath while the screen stays almost black.
 *
 * <p>Auto-hide: any mouse movement reveals the controls, which fade out
 * again after 4 seconds of stillness (a hidden control is mouse-transparent,
 * so a click just reveals it again). Esc or the exit button leaves; leaving
 * stops breathing and restores the volume. Every handler is added on show
 * and removed on hide — nothing outlives the mode.
 */
public class RelaxOverlay extends StackPane {

    private final PlaybackService service;
    private final BreathingTimer breathing;

    private final Region bg = new Region();
    private final VBox chrome = new VBox(14);
    private final Circle circle = new Circle(70);
    private final javafx.scene.control.Label phaseLabel = new javafx.scene.control.Label("—");
    private final javafx.scene.control.Label readoutLabel = new javafx.scene.control.Label("");
    private final javafx.scene.control.Label songLabel = new javafx.scene.control.Label("");
    private final javafx.scene.control.Label windLabel = new javafx.scene.control.Label("");
    private final javafx.scene.control.Label statusLabel = new javafx.scene.control.Label("");
    private final javafx.scene.control.Label hintLabel = new javafx.scene.control.Label("");
    private final javafx.scene.control.Button exitBtn = new javafx.scene.control.Button("Exit Relax mode · Esc");

    private final PauseTransition autoHide = new PauseTransition(Duration.seconds(4));
    private EventHandler<MouseEvent> wakeHandler;
    private EventHandler<KeyEvent> escHandler;
    private boolean shown;
    private java.util.function.BooleanSupplier reduceMotion = () -> false;

    public RelaxOverlay(PlaybackService service, BreathingTimer breathing) {
        this.service = service;
        this.breathing = breathing;

        bg.setStyle("-fx-background-color: #05070d;");
        StackPane.setAlignment(bg, Pos.CENTER);

        circle.setFill(Color.web("#1f83d8"));
        circle.setStroke(Color.web("#7dd3fc"));
        circle.setStrokeWidth(2);

        phaseLabel.setFont(Font.font("Segoe UI", FontWeight.BOLD, 30));
        phaseLabel.setTextFill(Color.WHITE);
        readoutLabel.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 14));
        readoutLabel.setTextFill(Color.web("#a5b4fc"));
        songLabel.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 14));
        songLabel.setTextFill(Color.web("#e2e8f0"));
        windLabel.setFont(Font.font("Segoe UI", 13));
        windLabel.setTextFill(Color.web("#94a3b8"));
        statusLabel.setFont(Font.font("Segoe UI", 13));
        statusLabel.setTextFill(Color.web("#fbbf24"));
        statusLabel.setWrapText(true);
        hintLabel.setFont(Font.font("Segoe UI", 12));
        hintLabel.setTextFill(Color.web("#475569"));

        exitBtn.setStyle("-fx-background-color: rgba(255,255,255,0.10); -fx-text-fill: #cbd5e1;"
                + " -fx-background-radius: 12; -fx-padding: 8 18 8 18; -fx-cursor: hand;");
        exitBtn.setOnAction(e -> hide());

        VBox circleBox = new VBox(circle);
        circleBox.setAlignment(Pos.CENTER);
        circleBox.setMinHeight(160);

        chrome.getChildren().addAll(circleBox, phaseLabel, readoutLabel, songLabel,
                windLabel, statusLabel, hintLabel, exitBtn);
        chrome.setAlignment(Pos.CENTER);
        StackPane.setAlignment(chrome, Pos.CENTER);

        getChildren().addAll(bg, chrome);
        setMinSize(0, 0);
        setPrefSize(0, 0);
        setVisible(false);
        setMouseTransparent(true);

        // Live bindings — registered once, harmless while hidden.
        breathing.phaseLabelProperty().addListener((obs, o, n) -> phaseLabel.setText(
                n == null || n.isBlank() ? "—" : phaseCopy(n)));
        breathing.readoutProperty().addListener((obs, o, n) -> readoutLabel.setText(n == null ? "" : n));
        breathing.blockedReasonProperty().addListener((obs, o, n) -> statusLabel.setText(n == null ? "" : n));
        breathing.scaleProperty().addListener((obs, o, n) -> updateCircle());
        breathing.runningProperty().addListener((obs, o, n) -> updateCircle());
        service.currentSongProperty().addListener((obs, o, n) -> refreshSong());
        service.stateProperty().addListener((obs, o, n) -> refreshSong());
        service.sleepRemainingProperty().addListener((obs, o, n) -> refreshWind());
        refreshSong();
        refreshWind();
        updateCircle();

        autoHide.setOnFinished(e -> {
            if (reduceMotion.getAsBoolean()) {
                // Reduce motion (Settings): hide instantly, same behaviour.
                chrome.setOpacity(0);
                chrome.setMouseTransparent(true);
                return;
            }
            FadeTransition fade = new FadeTransition(Duration.millis(700), chrome);
            fade.setFromValue(chrome.getOpacity());
            fade.setToValue(0);
            fade.setOnFinished(f -> chrome.setMouseTransparent(true));
            fade.play();
        });
    }

    /** Show the overlay and start breathing (best effort — a focus session or
     *  wind-down that owns the volume is reported in the status line). */
    public void show() {
        if (shown) return;
        shown = true;
        setVisible(true);
        setMouseTransparent(false);
        breathing.start();
        statusLabel.setText(breathing.getBlockedReason());
        hintLabel.setText("Move the mouse to wake the controls · Esc to leave");
        showChrome();
        refreshSong();
        refreshWind();
        updateCircle();
        javafx.scene.Scene scene = getScene();
        if (scene != null) {
            escHandler = e -> {
                if (e.getCode() == KeyCode.ESCAPE) {
                    hide();
                    e.consume();
                }
            };
            scene.addEventFilter(KeyEvent.KEY_PRESSED, escHandler);
        }
    }

    /** Leave Relax mode: stop breathing (volume restores) and drop handlers. */
    public void hide() {
        if (!shown) return;
        shown = false;
        autoHide.stop();
        breathing.stop();
        chrome.setOpacity(1);
        chrome.setMouseTransparent(false);
        javafx.scene.Scene scene = getScene();
        if (scene != null && escHandler != null) {
            scene.removeEventFilter(KeyEvent.KEY_PRESSED, escHandler);
            escHandler = null;
        }
        setVisible(false);
        setMouseTransparent(true);
    }

    public boolean isShown() { return shown; }

    /** Window is closing: stop every transition; safe to call twice. */
    public void dispose() {
        autoHide.stop();
        if (shown) hide();
    }

    private void showChrome() {
        if (wakeHandler == null) {
            wakeHandler = e -> showChrome();
            addEventFilter(MouseEvent.MOUSE_MOVED, wakeHandler);
            addEventFilter(MouseEvent.MOUSE_PRESSED, wakeHandler);
        }
        chrome.setMouseTransparent(false);
        if (reduceMotion.getAsBoolean()) {
            chrome.setOpacity(1); // Reduce motion (Settings): no fade in.
        } else {
            FadeTransition in = new FadeTransition(Duration.millis(350), chrome);
            in.setFromValue(chrome.getOpacity());
            in.setToValue(1);
            in.play();
        }
        autoHide.playFromStart();
    }

    /**
     * Settings › Accessibility — Reduce motion (Item 5): the chrome appears
     * and disappears instantly instead of fading. Breathing (the circle and
     * volume) is guidance the user asked for and keeps animating.
     */
    public void setReduceMotion(java.util.function.BooleanSupplier supplier) {
        reduceMotion = supplier == null ? () -> false : supplier;
    }

    private void updateCircle() {
        if (breathing.isRunning()) {
            double s = breathing.scaleProperty().get();
            double t = (s - BreathingTimer.MIN_SCALE) / (1.0 - BreathingTimer.MIN_SCALE);
            circle.setRadius(50 + 80 * Math.max(0, Math.min(1, t)));
            circle.setFill(Color.web("#2563eb"));
        } else {
            circle.setRadius(70);
            circle.setFill(Color.web("#1f83d8"));
        }
    }

    private void refreshSong() {
        var song = service.getCurrentSong();
        PlaybackState st = service.getState();
        songLabel.setText(song == null
                ? "Nothing playing — the breathing still works; the music will follow."
                : "♪ " + song.getTitle() + (song.getArtist() == null || song.getArtist().isBlank()
                        ? "" : " — " + song.getArtist()) + "  ·  " + st);
    }

    private void refreshWind() {
        long ms = service.sleepRemainingProperty().get();
        windLabel.setText(ms > 0
                ? "Wind-down: " + SleepTimer.formatRemaining(ms) + " left before the fade finishes"
                : "");
    }

    private static String phaseCopy(String phase) {
        return switch (phase) {
            case "Inhale" -> "Breathe in…";
            case "Exhale" -> "Breathe out…";
            default -> "Hold…";
        };
    }
}
