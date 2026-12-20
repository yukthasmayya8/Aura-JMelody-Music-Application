package aura.service;

import javafx.animation.AnimationTimer;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;

/**
 * Relax's Breathing Volume driver (Item 2): owns the ONE ticker that breathes
 * the shared {@link PlaybackService}'s volume up and down with a
 * {@link BreathingPatterns} cycle — the music itself guides the breath.
 *
 * <p>Volume ownership rules (there is never a second writer):
 * <ul>
 *   <li>the focus session owns the volume — starting one stops breathing, and
 *       breathing refuses to start while a focus session runs;</li>
 *   <li>a wind-down (sleep timer) owns the fade — it stops breathing from any
 *       page, and breathing refuses to start while one is active;</li>
 *   <li>a manual volume change while breathing re-bases the reference, so the
 *       user's new level becomes the breath's ceiling (same contract as
 *       {@link FocusTimer}).</li>
 * </ul>
 *
 * <p>Stopped when the window closes ({@link #dispose()}); the ticker only ever
 * exists while a breath is actually running. Views bind to the properties.
 */
public final class BreathingTimer {

    /** Volume floor of the exhale: the swell runs between this and 1.0. */
    public static final double MIN_SCALE = 0.55;

    private final PlaybackService service;
    private final FocusTimer focusTimer;

    private BreathingPatterns.Pattern pattern = BreathingPatterns.fourFour();
    private double elapsedSec;
    private long lastNanos = -1;
    private double baseVolume = -1;
    private boolean applyingVolume;

    private final BooleanProperty running = new SimpleBooleanProperty(false);
    private final StringProperty phaseLabel = new SimpleStringProperty("");
    private final StringProperty readout = new SimpleStringProperty("");
    private final StringProperty blockedReason = new SimpleStringProperty("");
    private final DoubleProperty phaseProgress = new SimpleDoubleProperty(0);
    private final DoubleProperty scale = new SimpleDoubleProperty(1);

    /** Per-frame ticker: advances the cycle and swells the shared volume. */
    private final AnimationTimer ticker = new AnimationTimer() {
        @Override public void handle(long now) {
            if (!isRunning()) { stop(); return; }
            long deltaMs = (now - lastNanos) / 1_000_000L;
            lastNanos = now;
            if (deltaMs <= 0) return;
            elapsedSec += deltaMs / 1000.0;
            double s = BreathingPatterns.volumeScale(pattern, elapsedSec, MIN_SCALE);
            applyingVolume = true;
            try {
                service.setVolume(Math.max(0, Math.min(1, baseVolume * s)));
            } finally {
                applyingVolume = false;
            }
            refresh(s);
        }
    };

    public BreathingTimer(PlaybackService service, FocusTimer focusTimer) {
        this.service = service;
        this.focusTimer = focusTimer;
        // A manual volume change re-bases the breath's ceiling (FocusTimer's contract).
        service.volumeProperty().addListener((obs, o, n) -> {
            if (applyingVolume || !isRunning() || baseVolume < 0) return;
            double s = scale.get();
            baseVolume = s > 0.001 ? n.doubleValue() / s : n.doubleValue();
        });
        // The focus session owns the volume: stop breathing the moment it starts.
        focusTimer.runningProperty().addListener((obs, o, n) -> {
            if (Boolean.TRUE.equals(n)) stopWith("Focus session started — it owns the volume now.");
        });
        // A wind-down owns the fade (it can start from the Player page too).
        service.sleepRemainingProperty().addListener((obs, o, n) -> {
            if (isRunning() && n != null && n.longValue() > 0) {
                stopWith("Wind-down started — the fade owns the volume now.");
            }
        });
    }

    /**
     * Start breathing with the given pattern key (unknown → 4-4). Returns
     * false and sets {@link #blockedReasonProperty()} when a focus session or
     * wind-down currently owns the volume. Switching patterns while running
     * restarts the cycle without touching the volume reference.
     */
    public boolean start(String patternKey) {
        if (focusTimer.isRunning()) {
            blockedReason.set("Stop the focus session first — it eases the volume.");
            return false;
        }
        if (service.isSleepActive()) {
            blockedReason.set("Cancel the wind-down first — it owns the fade.");
            return false;
        }
        BreathingPatterns.Pattern wanted = BreathingPatterns.byKey(patternKey);
        blockedReason.set("");
        if (isRunning()) {
            pattern = wanted;
            elapsedSec = 0;
            refresh(BreathingPatterns.volumeScale(pattern, 0, MIN_SCALE));
            return true;
        }
        pattern = wanted;
        elapsedSec = 0;
        lastNanos = System.nanoTime();
        baseVolume = service.getVolume();
        running.set(true);
        refresh(BreathingPatterns.volumeScale(pattern, 0, MIN_SCALE));
        ticker.start();
        return true;
    }

    /** Start with the pattern the user picked last (the overlay's one call). */
    public boolean start() { return start(pattern.key()); }

    /** Stop breathing and restore the user's volume (clears any stop reason). */
    public void stop() { stopWith(""); }

    private void stopWith(String reason) {
        ticker.stop();
        if (baseVolume >= 0) {
            applyingVolume = true;
            try {
                service.setVolume(baseVolume);
            } finally {
                applyingVolume = false;
            }
            baseVolume = -1;
        }
        running.set(false);
        blockedReason.set(reason == null ? "" : reason);
        refresh(1);
    }

    /** Start with {@code patternKey}, or stop if that pattern is already running. */
    public void toggle(String patternKey) {
        if (isRunning() && pattern.key().equalsIgnoreCase(String.valueOf(patternKey))) stop();
        else start(patternKey);
    }

    public boolean isRunning() { return running.get(); }

    /** Stop everything; the window is closing. Safe to call twice. */
    public void dispose() {
        ticker.stop();
        if (isRunning()) stop();
    }

    private void refresh(double s) {
        if (!isRunning()) {
            phaseLabel.set("");
            readout.set("");
            phaseProgress.set(0);
            scale.set(1);
            return;
        }
        BreathingPatterns.Phase phase = BreathingPatterns.phaseAt(pattern, elapsedSec);
        phaseLabel.set(phase.name());
        phaseProgress.set(BreathingPatterns.phaseProgress(pattern, elapsedSec));
        scale.set(s);
        int cycle = (int) (elapsedSec / pattern.cycleSeconds()) + 1;
        readout.set(pattern.key() + " · cycle " + cycle);
    }

    // ------------------------------------------------------------ observable API

    public BooleanProperty runningProperty() { return running; }
    public StringProperty phaseLabelProperty() { return phaseLabel; }
    public StringProperty readoutProperty() { return readout; }
    public StringProperty blockedReasonProperty() { return blockedReason; }
    public DoubleProperty phaseProgressProperty() { return phaseProgress; }
    /** Live volume multiplier — the circle's radius follows this. */
    public DoubleProperty scaleProperty() { return scale; }

    public String getPhaseLabel() { return phaseLabel.get(); }
    public String getReadout() { return readout.get(); }
    public String getBlockedReason() { return blockedReason.get(); }
    public String getPatternKey() { return pattern.key(); }
}
