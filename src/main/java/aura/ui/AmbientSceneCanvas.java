package aura.ui;

import aura.service.AmbientScenes;
import aura.service.AmbientScenes.Scene;
import javafx.animation.AnimationTimer;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;

/**
 * Item 4 — the Canvas that draws one ambient scene (Relax › Scenes preview
 * and the fullscreen Visual Mode use the same renderer).
 *
 * <p><b>Timer discipline:</b> the {@link AnimationTimer} runs only between
 * {@link #activate()} and {@link #deactivate()} — leaving the Relax page or
 * closing Visual Mode stops it, so no timer ever outlives its view.
 * Reduce motion (Settings) draws one still frame and the timer never starts;
 * toggling the setting while visible is picked up by {@link #refreshMotion()}.
 */
public class AmbientSceneCanvas extends StackPane {

    private final Canvas canvas = new Canvas();
    private java.util.function.BooleanSupplier reduceMotion = () -> false;
    private Scene scene = AmbientScenes.ALL.get(0);
    private AnimationTimer timer;
    private boolean active;
    private long startNanos = -1;
    private double time; // seconds of animation drawn so far (kept across restarts)

    public AmbientSceneCanvas() {
        getChildren().add(canvas);
        setMinSize(0, 0);
    }

    /** Keep the canvas glued to the pane; a still scene redraws on resize. */
    @Override
    protected void layoutChildren() {
        double w = getWidth(), h = getHeight();
        // Canvas takes its size from its OWN width/height properties:
        // Node.resize() (what resizeRelocate calls) does not reach them, so a
        // resizeRelocate here leaves the canvas at 0x0 and drawFrame would
        // early-return forever (the backdrop showing through a blank canvas).
        canvas.relocate(0, 0);
        if (canvas.getWidth() != w || canvas.getHeight() != h) {
            canvas.setWidth(w); // resizing clears the canvas; redraw below/next pulse
            canvas.setHeight(h);
        }
        if (timer == null && w > 0 && h > 0) drawFrame(time);
    }

    /** Settings › Accessibility — Reduce motion supplier (read every frame). */
    public void setReduceMotion(java.util.function.BooleanSupplier supplier) {
        reduceMotion = supplier == null ? () -> false : supplier;
    }

    /** Switch scenes (unknown ids fall back to the first scene). */
    public void setScene(String id) {
        scene = AmbientScenes.byId(id);
        time = 0;
        startNanos = -1;
        drawFrame(time);
    }

    public String sceneId() {
        return scene.id();
    }

    /** This view is on screen: animate, or draw one still frame. */
    public void activate() {
        if (active) {
            refreshMotion(); // already running: just re-check the motion setting
            return;
        }
        active = true;
        startOrFreeze();
    }

    /** This view is gone: stop the timer immediately. */
    public void deactivate() {
        active = false;
        stopTimer();
    }

    /** Settings changed while visible: start moving or freeze to a still. */
    public void refreshMotion() {
        if (active) startOrFreeze();
    }

    private void startOrFreeze() {
        if (!AmbientScenes.animate(reduceMotion.getAsBoolean())) {
            stopTimer();
            drawFrame(time);
            return;
        }
        if (timer != null) return; // already animating
        // Resume from the current time, so a motion toggle does not rewind.
        startNanos = -1;
        timer = new AnimationTimer() {
            @Override
            public void handle(long now) {
                if (!AmbientScenes.animate(reduceMotion.getAsBoolean())) {
                    // Settings flipped to Reduce motion mid-flight: freeze now.
                    stopTimer();
                    drawFrame(time);
                    return;
                }
                if (startNanos < 0) startNanos = now - (long) (time * 1_000_000_000L);
                time = (now - startNanos) / 1_000_000_000.0;
                drawFrame(time);
            }
        };
        timer.start();
        drawFrame(time);
    }

    private void stopTimer() {
        if (timer != null) {
            timer.stop();
            timer = null;
        }
        startNanos = -1;
    }

    // ------------------------------------------------------------- rendering

    private void drawFrame(double t) {
        double w = canvas.getWidth();
        double h = canvas.getHeight();
        if (w <= 0 || h <= 0) return; // not laid out yet; layoutChildren redraws
        GraphicsContext g = canvas.getGraphicsContext2D();
        var p = scene.palette();
        g.setFill(Color.web(p.get(0)));
        g.fillRect(0, 0, w, h);
        switch (scene.id()) {
            case "rain" -> drawRain(g, w, h, t, p);
            case "ocean" -> drawOcean(g, w, h, t, p);
            case "stars" -> drawStars(g, w, h, t, p);
            case "embers" -> drawEmbers(g, w, h, t, p);
            case "mist" -> drawMist(g, w, h, t, p);
            default -> drawAurora(g, w, h, t, p);
        }
    }

    private void drawAurora(GraphicsContext g, double w, double h, double t, java.util.List<String> p) {
        for (int i = 0; i < scene.particles(); i++) {
            double phase = t * scene.speed() + i * 1.7;
            g.setStroke(Color.web(p.get(1 + i % 3), 0.22));
            g.setLineWidth(h * 0.16);
            g.beginPath();
            for (int x = 0; x <= w; x += 14) {
                double y = h * (0.28 + 0.12 * i)
                        + Math.sin(x / w * 4.0 + phase) * h * 0.12;
                if (x == 0) g.moveTo(x, y);
                else g.lineTo(x, y);
            }
            g.stroke();
        }
    }

    private void drawRain(GraphicsContext g, double w, double h, double t, java.util.List<String> p) {
        // Streaks fall four times faster than the generic drift so rain reads as rain.
        double ft = t * 4;
        g.setLineWidth(1.6);
        for (int i = 0; i < scene.particles(); i++) {
            double x = AmbientScenes.xAt(scene, i, t) * w;
            double y = AmbientScenes.yAt(scene, i, ft) * h;
            double len = 12 + scene.speed() * 12;
            g.setStroke(Color.web(p.get(1 + i % 3), 0.25 + (i % 5) * 0.09));
            g.strokeLine(x, y, x - 2, y + len);
        }
    }

    private void drawOcean(GraphicsContext g, double w, double h, double t, java.util.List<String> p) {
        for (int i = 0; i < scene.particles(); i++) {
            double baseY = h * (0.42 + 0.14 * i);
            double amp = h * 0.07 / (i + 1);
            double phase = t * scene.speed() * (1 + i * 0.35) + i * 2.1;
            g.setFill(Color.web(p.get(1 + i % 3), 0.50 - i * 0.10));
            g.beginPath();
            g.moveTo(0, h);
            for (int x = 0; x <= w; x += 12) {
                double y = baseY + Math.sin(x / w * (3.0 + i) + phase) * amp;
                if (x == 0) g.moveTo(x, y);
                else g.lineTo(x, y);
            }
            g.lineTo(w, h);
            g.closePath();
            g.fill();
        }
    }

    private void drawStars(GraphicsContext g, double w, double h, double t, java.util.List<String> p) {
        for (int i = 0; i < scene.particles(); i++) {
            double x = AmbientScenes.xAt(scene, i, t) * w;
            double y = AmbientScenes.yAt(scene, i, t * 0.5) * h;
            double twinkle = 0.5 + 0.5 * Math.sin(t * 2 + i);
            g.setFill(Color.web(p.get(1 + i % 3), 0.30 + 0.55 * twinkle));
            double r = 1 + (i % 3) * 0.7;
            g.fillOval(x - r, y - r, r * 2, r * 2);
        }
    }

    private void drawEmbers(GraphicsContext g, double w, double h, double t, java.util.List<String> p) {
        // Warm motes rise: flip the vertical drift so time moves them upward.
        for (int i = 0; i < scene.particles(); i++) {
            double x = AmbientScenes.xAt(scene, i, t) * w;
            double y = (1 - AmbientScenes.yAt(scene, i, t * 2)) * h;
            double glow = 0.45 + 0.45 * (0.5 + 0.5 * Math.sin(t * 1.5 + i));
            g.setFill(Color.web(p.get(1 + i % 3), glow));
            double r = 1.5 + (i % 4) * 0.8;
            g.fillOval(x - r, y - r, r * 2, r * 2);
        }
    }

    private void drawMist(GraphicsContext g, double w, double h, double t, java.util.List<String> p) {
        for (int i = 0; i < scene.particles(); i++) {
            double x = AmbientScenes.xAt(scene, i, t * 0.5) * w;
            double y = AmbientScenes.yAt(scene, i, t * 0.25) * h;
            double r = w * 0.14 + (i % 4) * w * 0.05;
            g.setFill(Color.web(p.get(1 + i % 3), 0.05 + (i % 3) * 0.03));
            g.fillOval(x - r, y - r, r * 2, r * 2);
        }
    }
}
