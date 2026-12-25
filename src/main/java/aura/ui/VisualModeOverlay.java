package aura.ui;

import aura.service.AmbientScenes;
import aura.service.PlaybackService;
import aura.service.PlaybackService.PlaybackState;
import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.event.EventHandler;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.stage.Stage;
import javafx.util.Duration;

/**
 * Item 4 — Visual Mode: a fullscreen overlay whose whole surface is one
 * ambient {@link AmbientSceneCanvas}, with a scene picker in the chrome.
 *
 * <p>Same discipline as {@link RelaxOverlay}: chrome auto-hides after 4
 * seconds of stillness, moving the mouse wakes it, Esc or the exit button
 * leaves. The overlay never touches playback or volume — it only reads the
 * shared {@link PlaybackService} for the song line. The stage goes
 * fullscreen on show and returns to its previous state on hide; leaving
 * stops the scene timer, so no timer outlives the mode. Reduce motion
 * (Settings) draws a still frame and drops the fades.
 */
public class VisualModeOverlay extends StackPane {

    private final PlaybackService service;
    private final Stage stage;
    private final AmbientSceneCanvas canvas = new AmbientSceneCanvas();

    private final Region bg = new Region();
    private final VBox chrome = new VBox(12);
    private final Label sceneLabel = new Label("—");
    private final Label songLabel = new Label("");
    private final HBox picker = new HBox(8);
    private final Button exitBtn = new Button("Exit Visual Mode · Esc");
    private final java.util.List<Button> sceneButtons = new java.util.ArrayList<>();

    private final PauseTransition autoHide = new PauseTransition(Duration.seconds(4));
    private EventHandler<MouseEvent> wakeHandler;
    private EventHandler<KeyEvent> escHandler;
    private boolean shown;
    private boolean wasFullScreen;
    private java.util.function.BooleanSupplier reduceMotion = () -> false;
    private Runnable onHidden = () -> { };

    public VisualModeOverlay(PlaybackService service, Stage stage) {
        this.service = service;
        this.stage = stage;

        bg.setStyle("-fx-background-color: #05070d;");
        StackPane.setAlignment(bg, Pos.CENTER);

        canvas.setMinSize(0, 0);
        StackPane.setAlignment(canvas, Pos.CENTER);

        sceneLabel.setFont(Font.font("Segoe UI", FontWeight.EXTRA_BOLD, 20));
        sceneLabel.setTextFill(Color.WHITE);
        songLabel.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 13));
        songLabel.setTextFill(Color.web("#e2e8f0"));

        for (AmbientScenes.Scene s : AmbientScenes.ALL) {
            Button b = new Button(s.name());
            b.setOnAction(e -> selectScene(s.id()));
            b.setStyle(sceneChipStyle(false));
            b.setFont(Font.font("Segoe UI", FontWeight.BOLD, 12));
            picker.getChildren().add(b);
            sceneButtons.add(b);
        }
        picker.setAlignment(Pos.CENTER);

        exitBtn.setStyle("-fx-background-color: rgba(255,255,255,0.10); -fx-text-fill: #cbd5e1;"
                + " -fx-background-radius: 12; -fx-padding: 8 18 8 18; -fx-cursor: hand;");
        exitBtn.setOnAction(e -> hide());

        HBox top = new HBox(16, sceneLabel, songLabel);
        top.setAlignment(Pos.CENTER);

        chrome.getChildren().addAll(top, picker, exitBtn);
        chrome.setAlignment(Pos.CENTER);
        StackPane.setAlignment(chrome, Pos.CENTER);

        getChildren().addAll(bg, canvas, chrome);
        setMinSize(0, 0);
        setPrefSize(0, 0);
        setVisible(false);
        setMouseTransparent(true);

        service.currentSongProperty().addListener((obs, o, n) -> refreshSong());
        service.stateProperty().addListener((obs, o, n) -> refreshSong());
        refreshSong();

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

    /** Open Visual Mode fullscreen on the given scene (unknown → first). */
    public void show() {
        show(AmbientScenes.ALL.get(0).id());
    }

    /** Open Visual Mode fullscreen on the given scene id. */
    public void show(String sceneId) {
        if (shown) {
            selectScene(sceneId);
            return;
        }
        shown = true;
        setVisible(true);
        setMouseTransparent(false);
        selectScene(sceneId);
        wasFullScreen = stage.isFullScreen();
        stage.setFullScreen(true);
        showChrome();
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

    /** Leave Visual Mode: stop the scene timer, restore fullscreen, drop handlers. */
    public void hide() {
        if (!shown) return;
        shown = false;
        autoHide.stop();
        canvas.deactivate();
        chrome.setOpacity(1);
        chrome.setMouseTransparent(false);
        javafx.scene.Scene scene = getScene();
        if (scene != null && escHandler != null) {
            scene.removeEventFilter(KeyEvent.KEY_PRESSED, escHandler);
            escHandler = null;
        }
        if (!wasFullScreen) stage.setFullScreen(false);
        setVisible(false);
        setMouseTransparent(true);
        onHidden.run();
    }

    public boolean isShown() {
        return shown;
    }

    /** Window is closing: stop the timer and any fade; safe to call twice. */
    public void dispose() {
        autoHide.stop();
        canvas.deactivate();
        if (shown) hide();
    }

    /** Called when the mode closes (the Relax preview resumes). */
    public void setOnHidden(Runnable onHidden) {
        this.onHidden = onHidden == null ? () -> { } : onHidden;
    }

    /** Settings › Accessibility — Reduce motion (still frame, no fades). */
    public void setReduceMotion(java.util.function.BooleanSupplier supplier) {
        reduceMotion = supplier == null ? () -> false : supplier;
        canvas.setReduceMotion(supplier);
        canvas.refreshMotion();
    }

    /** Settings changed while open: re-evaluate animate-vs-still. */
    public void refreshMotion() {
        canvas.refreshMotion();
    }

    private void selectScene(String id) {
        canvas.setScene(id);
        if (shown) canvas.activate(); // still frame when reduce motion is on
        sceneLabel.setText(AmbientScenes.byId(id).name());
        String current = canvas.sceneId();
        for (int i = 0; i < sceneButtons.size(); i++) {
            sceneButtons.get(i).setStyle(sceneChipStyle(
                    AmbientScenes.ALL.get(i).id().equals(current)));
        }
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

    private void refreshSong() {
        var song = service.getCurrentSong();
        PlaybackState st = service.getState();
        songLabel.setText(song == null
                ? "Nothing playing — the scene keeps moving on its own."
                : "♪ " + song.getTitle() + (song.getArtist() == null || song.getArtist().isBlank()
                        ? "" : " — " + song.getArtist()) + "  ·  " + st);
    }

    private static String sceneChipStyle(boolean selected) {
        return "-fx-background-radius: 14; -fx-padding: 7 14 7 14; -fx-cursor: hand;"
                + " -fx-background-color: " + (selected ? "#a78bfa" : "rgba(255,255,255,0.14)") + ";"
                + " -fx-text-fill: " + (selected ? "#120d22" : "#e2e8f0") + ";";
    }
}

