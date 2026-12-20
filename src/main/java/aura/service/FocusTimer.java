package aura.service;

import javafx.animation.AnimationTimer;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;

/**
 * The app's ONE focus timer (Companion Edition, Item 1). Owns the
 * {@link FocusSession} state machine and the per-frame ticker that eases the
 * shared {@link PlaybackService}'s volume down at break time and back up when
 * study resumes — the music never pauses.
 *
 * <p>Previously this logic lived inside {@code PlayerView}; it now lives here
 * so the Companion page, the always-on-top Companion Dock and the player all
 * drive the <b>same</b> session (never two timers fighting over volume).
 * Views only bind to the observable properties below.
 *
 * <p>Stopped when the window closes ({@link #dispose()}); a running ticker
 * only ever exists while a session is actually running.
 */
public final class FocusTimer {

    /**
     * Live counts of what the user did while a session runs (Item 3). The app
     * supplies a supplier over the real local stores; the timer snapshots it
     * at start and diffs it at stop, so a summary can only ever report
     * changes that actually happened on this device.
     */
    public interface Ledger {
        int notes();
        int tasksDone();
    }

    private final PlaybackService service;
    private final Runnable onFocusStart;

    private java.util.function.Supplier<Ledger> ledger;
    private Ledger ledgerStart;

    private FocusSession session;
    private double baseVolume = -1;
    private boolean applyingVolume;
    private long lastNanos = -1;
    private int studyMinutes = 25;
    private int breakMinutes = 5;

    // Observable state the Companion page and the Dock bind their labels to.
    private final BooleanProperty running = new SimpleBooleanProperty(false);
    private final StringProperty readout = new SimpleStringProperty("");
    private final StringProperty summary = new SimpleStringProperty("");
    private final ObjectProperty<FocusSession.Phase> phase =
            new SimpleObjectProperty<>(FocusSession.Phase.IDLE);
    private final IntegerProperty cycles = new SimpleIntegerProperty(0);
    private final DoubleProperty progress = new SimpleDoubleProperty(0);

    /** Per-frame ticker: ticks the pure-logic session and eases the shared volume. */
    private final AnimationTimer ticker = new AnimationTimer() {
        @Override public void handle(long now) {
            if (session == null || !session.isRunning()) { stop(); return; }
            long deltaMs = (now - lastNanos) / 1_000_000L;
            lastNanos = now;
            if (deltaMs <= 0) return;
            session.tick(deltaMs);
            applyingVolume = true;
            try {
                service.setVolume(Math.max(0, Math.min(1, baseVolume * session.volumeScale())));
            } finally {
                applyingVolume = false;
            }
            refresh();
        }
    };

    /**
     * @param onFocusStart invoked once when a session starts (the player
     *                      resumes/starts mood-matched music, exactly as the
     *                      old Player button did)
     */
    public FocusTimer(PlaybackService service, Runnable onFocusStart) {
        this.service = service;
        this.onFocusStart = onFocusStart == null ? () -> { } : onFocusStart;
        // The session owns the volume while it runs; a manual change re-bases
        // it so the user's new level becomes the session's reference volume.
        service.volumeProperty().addListener((obs, o, n) -> {
            if (applyingVolume || session == null || !session.isRunning() || baseVolume < 0) return;
            double scale = session.volumeScale();
            baseVolume = scale > 0.001 ? n.doubleValue() / scale : n.doubleValue();
        });
    }

    /**
     * Supply the live note/task counts (Item 3). Snapshotted when a session
     * starts and diffed when it stops; null (or a throwing supplier) simply
     * means no note/task part in the summary — never a made-up number.
     */
    public void setLedger(java.util.function.Supplier<Ledger> ledger) {
        this.ledger = ledger;
    }

    private static Ledger snapshot(java.util.function.Supplier<Ledger> supplier) {
        if (supplier == null) return null;
        try {
            Ledger l = supplier.get();
            return l == null ? null : new Ledger() {
                @Override public int notes() { return Math.max(0, l.notes()); }
                @Override public int tasksDone() { return Math.max(0, l.tasksDone()); }
            };
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /** Start a session with the given block lengths (minutes, minimum 1). */
    public void start(int studyMin, int breakMin) {
        if (isRunning()) return;
        studyMinutes = Math.max(1, studyMin);
        breakMinutes = Math.max(1, breakMin);
        session = new FocusSession(studyMinutes, breakMinutes);
        session.start();
        summary.set("");
        ledgerStart = snapshot(ledger);
        baseVolume = service.getVolume();
        lastNanos = System.nanoTime();
        onFocusStart.run();
        running.set(true);
        refresh();
        ticker.start();
    }

    /** Start with the most recently chosen block lengths (the Dock's one-click start). */
    public void start() { start(studyMinutes, breakMinutes); }

    /**
     * End the session: the ticker stops and the user's original volume is
     * restored. Leaves an honest summary of what actually ran.
     */
    public void stop() {
        ticker.stop();
        if (session != null) {
            int cyclesDone = session.completedCycles();
            // Full minutes actually focused: completed cycles plus the partial
            // study block in progress (a break contributes no focus minutes).
            int mins = cyclesDone * studyMinutes
                    + (session.phase() == FocusSession.Phase.STUDY
                            ? (int) Math.round(studyMinutes * session.phaseProgress()) : 0);
            // Item 3: honest extras — only deltas that happened during THIS
            // session (clamped at 0; deleting notes mid-session never yields
            // a negative count).
            int notesDelta = 0;
            int tasksDelta = 0;
            Ledger now = snapshot(ledger);
            if (ledgerStart != null && now != null) {
                notesDelta = Math.max(0, now.notes() - ledgerStart.notes());
                tasksDelta = Math.max(0, now.tasksDone() - ledgerStart.tasksDone());
            }
            ledgerStart = null;
            summary.set(SessionPlanner.summaryLine(cyclesDone, mins, notesDelta, tasksDelta));
            session.stop();
            session = null;
        }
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
        refresh();
    }

    /** Start with the last block lengths, or stop the running session. */
    public void toggle(int studyMin, int breakMin) {
        if (isRunning()) stop(); else start(studyMin, breakMin);
    }

    /** Start with the last block lengths, or stop the running session. */
    public void toggle() {
        if (isRunning()) stop(); else start();
    }

    public boolean isRunning() { return session != null && session.isRunning(); }

    /** Stop everything; the window is closing. Safe to call twice. */
    public void dispose() {
        ticker.stop();
        if (isRunning()) stop();
    }

    private void refresh() {
        if (session == null) {
            readout.set("");
            phase.set(FocusSession.Phase.IDLE);
            cycles.set(0);
            progress.set(0);
            return;
        }
        boolean onBreak = session.phase() == FocusSession.Phase.BREAK;
        readout.set((onBreak ? "☕ Break " : "Study ") + FocusSession.format(session.remainingMs())
                + (session.completedCycles() > 0 ? " · cycle " + session.completedCycles() : ""));
        phase.set(session.phase());
        cycles.set(session.completedCycles());
        progress.set(session.phaseProgress());
    }

    // ------------------------------------------------------------ observable API

    public BooleanProperty runningProperty() { return running; }
    public StringProperty readoutProperty() { return readout; }
    public StringProperty summaryProperty() { return summary; }
    public ObjectProperty<FocusSession.Phase> phaseProperty() { return phase; }
    public IntegerProperty cyclesProperty() { return cycles; }
    public DoubleProperty progressProperty() { return progress; }

    public String getReadout() { return readout.get(); }
    public String getSummary() { return summary.get(); }
    public int getStudyMinutes() { return studyMinutes; }
    public int getBreakMinutes() { return breakMinutes; }
}
