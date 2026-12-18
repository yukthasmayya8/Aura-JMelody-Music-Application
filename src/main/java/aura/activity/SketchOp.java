package aura.activity;

import java.util.Arrays;
import java.util.Objects;

/**
 * One immutable drawing operation in Sketch Studio (pure logic).
 * History stores these records (never pixels), so undo/redo is unlimited and
 * memory stays tiny; {@link SketchRenderer} replays them onto any Graphics2D.
 *
 * <p>Geometry: freehand tools (PEN/ERASER/AURA) carry every sampled point;
 * shape tools (LINE/RECT/ELLIPSE) carry exactly two points (start, current).
 * {@code palette} is only used by the AURA brush (mood colours to cycle).
 */
public final class SketchOp {

    public enum Tool { PEN, ERASER, LINE, RECT, ELLIPSE, AURA }

    private final Tool tool;
    private final int argb;          // colour incl. alpha channel (0xAARRGGBB)
    private final double size;       // brush/line width in px
    private final double opacity;    // 0..1 multiplier applied on top of argb alpha
    private final double[] xs;
    private final double[] ys;
    private final int[] palette;     // AURA brush only; may be empty

    private SketchOp(Tool tool, int argb, double size, double opacity,
                     double[] xs, double[] ys, int[] palette) {
        this.tool = Objects.requireNonNull(tool, "tool");
        this.argb = argb;
        this.size = size;
        this.opacity = opacity;
        this.xs = xs;
        this.ys = ys;
        this.palette = palette;
    }

    /** Freehand polyline (PEN/ERASER/AURA). Defensive copies are taken. */
    public static SketchOp polyline(Tool tool, int argb, double size, double opacity,
                                    double[] xs, double[] ys) {
        if (xs == null || ys == null || xs.length == 0 || xs.length != ys.length) {
            throw new IllegalArgumentException("polyline needs equal, non-empty point arrays");
        }
        return new SketchOp(tool, argb, size, opacity,
                Arrays.copyOf(xs, xs.length), Arrays.copyOf(ys, ys.length), new int[0]);
    }

    /** Two-point shape op (LINE/RECT/ELLIPSE). */
    public static SketchOp shape(Tool tool, int argb, double size, double opacity,
                                 double x1, double y1, double x2, double y2) {
        if (tool != Tool.LINE && tool != Tool.RECT && tool != Tool.ELLIPSE) {
            throw new IllegalArgumentException("shape() requires LINE/RECT/ELLIPSE, got " + tool);
        }
        return new SketchOp(tool, argb, size, opacity,
                new double[]{x1, x2}, new double[]{y1, y2}, new int[0]);
    }

    /** AURA brush stroke: soft glow dots cycling through the mood palette. */
    public static SketchOp aura(double size, double opacity, double[] xs, double[] ys, int[] palette) {
        SketchOp base = polyline(Tool.AURA, 0xFFFFFFFF, size, opacity, xs, ys);
        return new SketchOp(Tool.AURA, base.argb, size, opacity,
                Arrays.copyOf(base.xs, base.xs.length), Arrays.copyOf(base.ys, base.ys.length),
                palette == null ? new int[0] : Arrays.copyOf(palette, palette.length));
    }

    public Tool getTool() { return tool; }
    public int getArgb() { return argb; }
    public double getSize() { return size; }
    public double getOpacity() { return opacity; }
    public double[] getXs() { return Arrays.copyOf(xs, xs.length); }
    public double[] getYs() { return Arrays.copyOf(ys, ys.length); }
    public int[] getPalette() { return Arrays.copyOf(palette, palette.length); }
    public int pointCount() { return xs.length; }

    public double x1() { return xs[0]; }
    public double y1() { return ys[0]; }
    public double x2() { return xs[xs.length - 1]; }
    public double y2() { return ys[ys.length - 1]; }

    @Override public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof SketchOp other)) return false;
        return tool == other.tool && argb == other.argb
                && Double.compare(size, other.size) == 0
                && Double.compare(opacity, other.opacity) == 0
                && Arrays.equals(xs, other.xs) && Arrays.equals(ys, other.ys)
                && Arrays.equals(palette, other.palette);
    }

    @Override public int hashCode() {
        return Objects.hash(tool, argb, size, opacity, Arrays.hashCode(xs), Arrays.hashCode(ys),
                Arrays.hashCode(palette));
    }
}
