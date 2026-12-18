package aura.activity;

/**
 * Pace maths for Draw Along (pure logic — no JavaFX).
 *
 * <p>The guide is traced at a musical tempo: one lap around the path equals a
 * fixed number of beats at the chosen BPM. Time only accumulates while the
 * shared {@code PlaybackService} is PLAYING, so the pace dot waits with the
 * music and resumes when playback resumes — the activity never touches the
 * player itself.
 */
public final class Pacing {

    /** Beats one full lap of the guide takes (two bars of 4/4). */
    public static final double BEATS_PER_LAP = 8;

    private Pacing() {}

    /** Seconds for one lap at {@code bpm} (must be positive). */
    public static double secondsPerLap(double bpm) {
        if (!(bpm > 0) || Double.isNaN(bpm)) bpm = 100;
        return 60.0 / bpm * BEATS_PER_LAP;
    }

    /**
     * Progress along the guide after {@code activeMs} of playing time, wrapped
     * into [0, 1) so the dot laps the path continuously. Non-positive lap
     * times return 0 instead of dividing by zero.
     */
    public static double progressAt(double activeMs, double secondsPerLap) {
        if (!(secondsPerLap > 0) || Double.isNaN(secondsPerLap)) return 0;
        if (!(activeMs > 0)) return 0;
        double laps = (activeMs / 1000.0) / secondsPerLap;
        return laps - Math.floor(laps);
    }

    /** Canvas point of the pace dot after {@code activeMs} of playback. */
    public static double[] pointAt(GuidePath guide, double activeMs, double bpm,
                                   int width, int height) {
        double t = progressAt(activeMs, secondsPerLap(bpm));
        double[] n = guide.pointAt(t);
        return new double[]{n[0] * width, n[1] * height};
    }
}
