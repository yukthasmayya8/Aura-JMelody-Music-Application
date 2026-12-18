package aura.service;

/**
 * Sleep-timer math (pure logic): total duration and the fade-out ramp used by
 * PlaybackService to lower the volume gently before pausing at zero.
 */
public final class SleepTimer {

    /** Fade window before the timer ends, in milliseconds. */
    public static final double FADE_MS = 10_000.0;

    private SleepTimer() {}

    /** Milliseconds for a whole number of minutes; non-positive → 0. */
    public static long totalMillis(int minutes) {
        return minutes <= 0 ? 0L : minutes * 60_000L;
    }

    /**
     * Volume multiplier for the remaining time: 1.0 while more than
     * {@code fadeMs} remains, linearly ramping to 0.0 at the end.
     */
    public static double fadeScale(long remainingMs, double fadeMs) {
        if (fadeMs <= 0) return remainingMs <= 0 ? 0.0 : 1.0;
        if (remainingMs >= fadeMs) return 1.0;
        if (remainingMs <= 0) return 0.0;
        return remainingMs / fadeMs;
    }

    /** "29:59" style countdown label; 0 or less → "0:00". */
    public static String formatRemaining(long remainingMs) {
        long totalSeconds = Math.max(0, remainingMs) / 1000;
        long m = totalSeconds / 60;
        long s = totalSeconds % 60;
        return m + ":" + (s < 10 ? "0" : "") + s;
    }

    /** True when the elapsed time has reached the full duration. */
    public static boolean isDone(long elapsedMs, int minutes) {
        long total = totalMillis(minutes);
        return total > 0 && elapsedMs >= total;
    }
}
