package aura.activity;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.util.List;

/**
 * Replays {@link SketchOp} lists onto any {@link Graphics2D} (pure java.awt —
 * no JavaFX), used both for the on-screen canvas document and for PNG export.
 * The same code path guarantees the saved artwork matches what you drew.
 */
public final class SketchRenderer {

    /** Grid spacing in pixels (guide lines drawn on top when enabled). */
    public static final int GRID_STEP = 40;

    private SketchRenderer() {}

    /**
     * Draw {@code ops} (and optionally the grid overlay) onto {@code g}.
     * The caller owns the surface: it decides whether to clear first, so an
     * eraser op can punch transparency into an ARGB document.
     */
    public static void render(Graphics2D g, List<SketchOp> ops, int width, int height, boolean grid) {
        g = (Graphics2D) g.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            if (ops != null) {
                for (SketchOp op : ops) drawOp(g, op);
            }
            if (grid) drawGrid(g, width, height);
        } finally {
            g.dispose();
        }
    }

    /** Draw a single op (used for previews too). */
    public static void drawOp(Graphics2D g, SketchOp op) {
        if (op == null) return;
        float alpha = (float) clamp01(op.getOpacity());
        switch (op.getTool()) {
            case ERASER -> {
                g.setComposite(AlphaComposite.Clear);
                strokePolyline(g, op, new Color(0, 0, 0, 0));
                g.setComposite(AlphaComposite.SrcOver);
            }
            case PEN -> strokePolyline(g, op, withAlpha(op.getArgb(), alpha));
            case AURA -> drawAura(g, op, alpha);
            case LINE -> {
                g.setComposite(AlphaComposite.SrcOver.derive(alpha));
                g.setColor(new Color(op.getArgb(), true));
                g.setStroke(new BasicStroke((float) Math.max(1, op.getSize()),
                        BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.drawLine((int) Math.round(op.x1()), (int) Math.round(op.y1()),
                        (int) Math.round(op.x2()), (int) Math.round(op.y2()));
                g.setComposite(AlphaComposite.SrcOver);
            }
            case RECT -> {
                g.setComposite(AlphaComposite.SrcOver.derive(alpha));
                g.setColor(new Color(op.getArgb(), true));
                g.setStroke(new BasicStroke((float) Math.max(1, op.getSize()),
                        BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                int x = (int) Math.round(Math.min(op.x1(), op.x2()));
                int y = (int) Math.round(Math.min(op.y1(), op.y2()));
                int w = (int) Math.round(Math.abs(op.x2() - op.x1()));
                int h = (int) Math.round(Math.abs(op.y2() - op.y1()));
                g.drawRect(x, y, w, h);
                g.setComposite(AlphaComposite.SrcOver);
            }
            case ELLIPSE -> {
                g.setComposite(AlphaComposite.SrcOver.derive(alpha));
                g.setColor(new Color(op.getArgb(), true));
                g.setStroke(new BasicStroke((float) Math.max(1, op.getSize()),
                        BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                int x = (int) Math.round(Math.min(op.x1(), op.x2()));
                int y = (int) Math.round(Math.min(op.y1(), op.y2()));
                int w = (int) Math.round(Math.abs(op.x2() - op.x1()));
                int h = (int) Math.round(Math.abs(op.y2() - op.y1()));
                g.drawOval(x, y, w, h);
                g.setComposite(AlphaComposite.SrcOver);
            }
        }
    }

    private static void strokePolyline(Graphics2D g, SketchOp op, Color color) {
        double[] xs = op.getXs();
        double[] ys = op.getYs();
        g.setColor(color);
        g.setStroke(new BasicStroke((float) Math.max(1, op.getSize()),
                BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        if (xs.length == 1) {
            // A single click: render a dot (round cap of a zero-length line).
            g.drawLine((int) Math.round(xs[0]), (int) Math.round(ys[0]),
                    (int) Math.round(xs[0]) + 1, (int) Math.round(ys[0]) + 1);
            return;
        }
        Path2D path = new Path2D.Double();
        path.moveTo(xs[0], ys[0]);
        for (int i = 1; i < xs.length; i++) path.lineTo(xs[i], ys[i]);
        g.draw(path);
    }

    /**
     * Aura Brush: soft radial dots whose colour cycles through the mood
     * palette, layered with low alpha for a glowing trail.
     */
    private static void drawAura(Graphics2D g, SketchOp op, float alpha) {
        double[] xs = op.getXs();
        double[] ys = op.getYs();
        int[] palette = op.getPalette();
        double radius = Math.max(4, op.getSize() * 2.2);
        for (int i = 0; i < xs.length; i++) {
            int argb = palette.length > 0 ? palette[i % palette.length] : op.getArgb();
            Color base = new Color(argb, true);
            float dotAlpha = (float) (alpha * 0.22);
            Color c = new Color(base.getRed(), base.getGreen(), base.getBlue(),
                    (int) clamp255(dotAlpha * 255));
            g.setComposite(AlphaComposite.SrcOver);
            g.setColor(c);
            g.fill(new Ellipse2D.Double(xs[i] - radius, ys[i] - radius, radius * 2, radius * 2));
        }
        g.setComposite(AlphaComposite.SrcOver);
    }

    private static void drawGrid(Graphics2D g, int width, int height) {
        g.setComposite(AlphaComposite.SrcOver);
        g.setColor(new Color(255, 255, 255, 40));
        g.setStroke(new BasicStroke(1f));
        for (int x = GRID_STEP; x < width; x += GRID_STEP) g.drawLine(x, 0, x, height);
        for (int y = GRID_STEP; y < height; y += GRID_STEP) g.drawLine(0, y, width, y);
    }

    private static Color withAlpha(int argb, float multiplier) {
        int a = (int) clamp255(((argb >>> 24) & 0xFF) * multiplier);
        return new Color((argb >> 16) & 0xFF, (argb >> 8) & 0xFF, argb & 0xFF, a);
    }

    private static double clamp01(double v) {
        if (Double.isNaN(v)) return 1.0;
        return Math.max(0.0, Math.min(1.0, v));
    }

    private static double clamp255(double v) {
        return Math.max(0.0, Math.min(255.0, v));
    }
}
