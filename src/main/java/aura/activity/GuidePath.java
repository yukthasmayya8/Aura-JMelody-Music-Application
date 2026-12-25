package aura.activity;

import java.util.ArrayList;
import java.util.List;

/**
 * A guided drawing path for Draw Along (pure logic — no JavaFX).
 *
 * <p>Guides are stored as an ordered polyline in <b>normalised</b> coordinates
 * (0..1 on both axes) so the same guide scales to any canvas size. The point
 * order matters: the pace dot walks {@link #pointAt(double)} while the music
 * plays, and {@link #scaled(int, int)} feeds the scorer evenly-spaced samples
 * along the whole outline.
 */
public final class GuidePath {

    /** Number of evenly spaced samples every built-in guide is resampled to. */
    public static final int SAMPLES = 400;

    private final String name;
    private final double[] xs;
    private final double[] ys;

    private GuidePath(String name, double[] xs, double[] ys) {
        this.name = name;
        this.xs = xs;
        this.ys = ys;
    }

    // ------------------------------------------------------------ built-ins

    /** Two full sine cycles across the canvas. */
    public static GuidePath wave() {
        double[] xs = new double[SAMPLES];
        double[] ys = new double[SAMPLES];
        for (int i = 0; i < SAMPLES; i++) {
            double t = i / (double) (SAMPLES - 1);
            xs[i] = t;
            ys[i] = 0.5 + 0.30 * Math.sin(2 * Math.PI * 2 * t);
        }
        return new GuidePath("Wave", xs, ys);
    }

    /** Archimedean spiral, 2 turns from the centre outwards. */
    public static GuidePath spiral() {
        double[] xs = new double[SAMPLES];
        double[] ys = new double[SAMPLES];
        for (int i = 0; i < SAMPLES; i++) {
            double t = i / (double) (SAMPLES - 1);
            double theta = t * 4 * Math.PI;
            double r = 0.04 + 0.44 * t;
            xs[i] = 0.5 + r * Math.cos(theta);
            ys[i] = 0.5 + r * Math.sin(theta);
        }
        return new GuidePath("Spiral", xs, ys);
    }

    /** Classic parametric heart, upright on screen. */
    public static GuidePath heart() {
        double[] rx = new double[SAMPLES];
        double[] ry = new double[SAMPLES];
        for (int i = 0; i < SAMPLES; i++) {
            double th = (i / (double) (SAMPLES - 1)) * 2 * Math.PI;
            rx[i] = 16 * Math.pow(Math.sin(th), 3);
            ry[i] = 13 * Math.cos(th) - 5 * Math.cos(2 * th)
                    - 2 * Math.cos(3 * th) - Math.cos(4 * th);
        }
        return fromRaw("Heart", rx, ry, true);
    }

    /** Five-point star walked around its perimeter. */
    public static GuidePath star() {
        double[][] verts = new double[10][];
        for (int i = 0; i < 10; i++) {
            double angle = -Math.PI / 2 + i * Math.PI / 5;
            double r = (i % 2 == 0) ? 0.44 : 0.19;
            verts[i] = new double[]{0.5 + r * Math.cos(angle), 0.5 + r * Math.sin(angle)};
        }
        return fromVertices("Star", verts, true);
    }

    /**
     * Item 8 — three cursive loops in a row (a prolate trochoid: the pen
     * travels right while looping back on itself, so the outline genuinely
     * crosses, unlike a plain sine wave).
     */
    public static GuidePath loops() {
        double[] rx = new double[SAMPLES];
        double[] ry = new double[SAMPLES];
        for (int i = 0; i < SAMPLES; i++) {
            double theta = (i / (double) (SAMPLES - 1)) * 6 * Math.PI; // 3 loops
            rx[i] = theta - 1.6 * Math.sin(theta);
            ry[i] = 1.0 - 1.6 * Math.cos(theta);
        }
        return fromRaw("Loops", rx, ry, true);
    }

    /**
     * Item 8 — open zigzag chain: alternating peaks with hard turns, already
     * in canvas-normalised coordinates ({@code fromVertices} does not rescale).
     */
    public static GuidePath zigzag() {
        int segments = 8;
        double[][] verts = new double[segments + 1][];
        for (int i = 0; i <= segments; i++) {
            double x = 0.06 + 0.88 * (i / (double) segments);
            double y = (i % 2 == 0) ? 0.72 : 0.28;
            verts[i] = new double[]{x, y};
        }
        return fromVertices("Zigzag", verts, false);
    }

    // ------------------------------------------------------------ factories

    /** Scale raw coordinates into [pad, 1-pad] per axis (flipY for screen space). */
    private static GuidePath fromRaw(String name, double[] rx, double[] ry, boolean flipY) {
        double minX = Double.POSITIVE_INFINITY, maxX = Double.NEGATIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < rx.length; i++) {
            minX = Math.min(minX, rx[i]); maxX = Math.max(maxX, rx[i]);
            minY = Math.min(minY, ry[i]); maxY = Math.max(maxY, ry[i]);
        }
        double spanX = maxX - minX, spanY = maxY - minY;
        double pad = 0.08, room = 1 - 2 * pad;
        double[] xs = new double[rx.length];
        double[] ys = new double[ry.length];
        for (int i = 0; i < rx.length; i++) {
            double nx = spanX == 0 ? 0.5 : pad + room * (rx[i] - minX) / spanX;
            double ny = spanY == 0 ? 0.5 : pad + room * (ry[i] - minY) / spanY;
            xs[i] = nx;
            ys[i] = flipY ? 1 - ny : ny;
        }
        return new GuidePath(name, xs, ys);
    }

    /**
     * Walk a vertex loop (or chain) and resample {@code SAMPLES} points that
     * are evenly spaced by arc length, so scoring treats every part of the
     * outline equally.
     */
    private static GuidePath fromVertices(String name, double[][] verts, boolean closed) {
        int segs = closed ? verts.length : verts.length - 1;
        double[] segLen = new double[segs];
        double total = 0;
        for (int i = 0; i < segs; i++) {
            double[] a = verts[i];
            double[] b = verts[(i + 1) % verts.length];
            segLen[i] = Math.hypot(b[0] - a[0], b[1] - a[1]);
            total += segLen[i];
        }
        double[] xs = new double[SAMPLES];
        double[] ys = new double[SAMPLES];
        int seg = 0;
        double segStart = 0;
        for (int k = 0; k < SAMPLES; k++) {
            double d = (k / (double) (SAMPLES - 1)) * total;
            while (seg < segs - 1 && d > segStart + segLen[seg]) {
                segStart += segLen[seg];
                seg++;
            }
            double f = segLen[seg] == 0 ? 0 : (d - segStart) / segLen[seg];
            f = Math.max(0, Math.min(1, f));
            double[] a = verts[seg];
            double[] b = verts[(seg + 1) % verts.length];
            xs[k] = a[0] + f * (b[0] - a[0]);
            ys[k] = a[1] + f * (b[1] - a[1]);
        }
        return new GuidePath(name, xs, ys);
    }

    // ------------------------------------------------------------ accessors

    public String getName() { return name; }

    public int size() { return xs.length; }

    public double[] getXs() { return xs.clone(); }

    public double[] getYs() { return ys.clone(); }

    /** Normalised point at progress {@code t} (0..1, clamped). */
    public double[] pointAt(double t) {
        if (Double.isNaN(t)) t = 0;
        t = Math.max(0, Math.min(1, t));
        double pos = t * (xs.length - 1);
        int i = (int) Math.floor(pos);
        int j = Math.min(xs.length - 1, i + 1);
        double f = pos - i;
        return new double[]{xs[i] + f * (xs[j] - xs[i]), ys[i] + f * (ys[j] - ys[i])};
    }

    /** All guide samples scaled to a {@code width × height} canvas. */
    public List<double[]> scaled(int width, int height) {
        List<double[]> out = new ArrayList<>(xs.length);
        for (int i = 0; i < xs.length; i++) {
            out.add(new double[]{xs[i] * width, ys[i] * height});
        }
        return out;
    }
}
