package aura.activity;

import java.util.ArrayList;
import java.util.List;

/**
 * Demo pen maths for Draw Along 2.0 (pure logic — no JavaFX): an animated
 * pen that laps the selected guide on <b>wall-clock</b> time at the chosen
 * tempo, laying an ink trail so the user can watch the stroke before trying
 * it. The demo never touches playback — it only borrows the BPM — so it runs
 * whether or not music is playing, and it dies with the activity timer.
 */
public final class DemoPen {

    private DemoPen() {}

    /**
     * Demo progress after {@code elapsedMs}, wrapped into [0, 1) — one lap
     * per {@code lapMs}. Non-positive lap times or elapsed times return 0
     * (never divide by zero, never go backwards).
     */
    public static double progressAt(double elapsedMs, double lapMs) {
        if (!(lapMs > 0) || Double.isNaN(lapMs) || !(elapsedMs > 0)) return 0;
        double laps = elapsedMs / lapMs;
        return laps - Math.floor(laps);
    }

    /**
     * Ink laid so far: the scaled guide points from the start up to
     * {@code progress} (inclusive). Empty before the pen moves; at least two
     * points once it has, so a stroke can always be painted. A wrap back to
     * 0 empties the trail — each lap the pen writes on clean paper again.
     */
    public static List<double[]> trail(List<double[]> scaledGuide, double progress) {
        if (scaledGuide == null || scaledGuide.isEmpty() || !(progress > 0)) return List.of();
        double pos = progress * (scaledGuide.size() - 1);
        int upTo = Math.min(scaledGuide.size() - 1, (int) Math.ceil(pos));
        List<double[]> out = new ArrayList<>(upTo + 1);
        for (int i = 0; i <= upTo; i++) out.add(scaledGuide.get(i));
        return out;
    }

    /** Canvas position of the pen nib at {@code progress} (clamped 0..1). */
    public static double[] nibAt(List<double[]> scaledGuide, double progress) {
        if (scaledGuide == null || scaledGuide.isEmpty()) return new double[]{0, 0};
        double p = Math.max(0, Math.min(1, progress));
        double pos = p * (scaledGuide.size() - 1);
        int i = (int) Math.floor(pos);
        int j = Math.min(scaledGuide.size() - 1, i + 1);
        double f = pos - i;
        double[] a = scaledGuide.get(i);
        double[] b = scaledGuide.get(j);
        return new double[]{a[0] + f * (b[0] - a[0]), a[1] + f * (b[1] - a[1])};
    }
}
