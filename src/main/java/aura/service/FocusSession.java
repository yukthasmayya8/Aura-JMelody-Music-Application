package aura.service;

/**
 * Focus Session timer: study block → break block → study block … (pure logic,
 * no JavaFX, no player access).
 *
 * <p>The view ticks this with wall-clock deltas and applies
 * {@link #volumeScale()} to the shared {@code PlaybackService}: the music
 * never stops, it simply eases down while you are on a break and comes back
 * when study resumes. Stopping the session restores full volume.
 */
public final class FocusSession {

    public enum Phase { IDLE, STUDY, BREAK }

    /** Gentle fade-down at break time, in milliseconds. */
    public static final long BREAK_FADE_MS = 8_000;
    /** Fade back up when study resumes, in milliseconds. */
    public static final long STUDY_FADE_MS = 5_000;
    /** Volume floor during a break (music becomes background). */
    public static final double BREAK_VOLUME = 0.2;

    private final long studyMs;
    private final long breakMs;

    private Phase phase = Phase.IDLE;
    private long phaseElapsed;
    private boolean afterBreak;      // study block that follows a break fades back in
    private int completedCycles;

    public FocusSession(int studyMinutes, int breakMinutes) {
        this.studyMs = Math.max(1, studyMinutes) * 60_000L;
        this.breakMs = Math.max(1, breakMinutes) * 60_000L;
    }

    public void start() {
        phase = Phase.STUDY;
        phaseElapsed = 0;
        afterBreak = false;
        completedCycles = 0;
    }

    public void stop() {
        phase = Phase.IDLE;
        phaseElapsed = 0;
        afterBreak = false;
    }

    /**
     * Advance by {@code deltaMs}; returns true when the phase flipped
     * (study ↔ break). Overshooting time carries into the next phase instead
     * of being lost.
     */
    public boolean tick(long deltaMs) {
        if (phase == Phase.IDLE || deltaMs <= 0) return false;
        phaseElapsed += deltaMs;
        boolean flipped = false;
        long boundary = phase == Phase.STUDY ? studyMs : breakMs;
        while (phaseElapsed >= boundary) {
            phaseElapsed -= boundary;
            if (phase == Phase.STUDY) {
                phase = Phase.BREAK;
                completedCycles++;
            } else {
                phase = Phase.STUDY;
                afterBreak = true;
            }
            boundary = phase == Phase.STUDY ? studyMs : breakMs;
            flipped = true;
        }
        return flipped;
    }

    public Phase phase() { return phase; }

    public boolean isRunning() { return phase != Phase.IDLE; }

    public int completedCycles() { return completedCycles; }

    /** Milliseconds left in the current phase. */
    public long remainingMs() {
        if (phase == Phase.IDLE) return 0;
        long boundary = phase == Phase.STUDY ? studyMs : breakMs;
        return Math.max(0, boundary - phaseElapsed);
    }

    /** Progress through the current phase, 0..1. */
    public double phaseProgress() {
        if (phase == Phase.IDLE) return 0;
        long boundary = phase == Phase.STUDY ? studyMs : breakMs;
        return Math.max(0, Math.min(1, phaseElapsed / (double) boundary));
    }

    /**
     * Volume multiplier for the shared player: 1.0 through study, easing to
     * {@link #BREAK_VOLUME} over {@link #BREAK_FADE_MS} at break time, and
     * easing back to 1.0 when study resumes. Never pauses anything.
     */
    public double volumeScale() {
        return switch (phase) {
            case IDLE -> 1.0;
            case STUDY -> afterBreak
                    ? BREAK_VOLUME + (1 - BREAK_VOLUME) * ramp(phaseElapsed, STUDY_FADE_MS)
                    : 1.0;
            case BREAK -> 1.0 - (1 - BREAK_VOLUME) * ramp(phaseElapsed, BREAK_FADE_MS);
        };
    }

    private static double ramp(long elapsed, long span) {
        if (span <= 0) return 1;
        return Math.max(0, Math.min(1, elapsed / (double) span));
    }

    /** "24:59" style read-out for the countdown label. */
    public static String format(long millis) {
        long total = Math.max(0, millis) / 1000;
        return (total / 60) + ":" + String.format("%02d", total % 60);
    }
}
