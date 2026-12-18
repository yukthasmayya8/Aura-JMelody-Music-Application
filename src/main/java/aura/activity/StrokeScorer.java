package aura.activity;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.List;

/**
 * Trace scoring for Draw Along (pure logic — no JavaFX).
 *
 * <p>Two honest measurements of the same attempt, both reported to the user:
 * <ul>
 *   <li><b>path match</b> — point based: how much of the guide the traced
 *       points cover, and how much of the trace stays on the guide
 *       (precision/recall over sample points);</li>
 *   <li><b>edge match</b> — pixel based: the drawn canvas is run through the
 *       {@link SobelFilter} and compared against a dilated guide mask, so the
 *       outline of the drawing is what counts.</li>
 * </ul>
 * Each returns a {@link Score} with coverage, precision and a 0..100 F1 score.
 * Empty input always scores 0 — nothing is ever invented.
 */
public final class StrokeScorer {

    private StrokeScorer() {}

    /** coverage = guide points reached, precision = traced points on guide. */
    public record Score(double coverage, double precision, double score) {

        /** Rounded 0..100 display value. */
        public int percent() { return (int) Math.round(Math.max(0, Math.min(1, score)) * 100); }

        /** Honest grade for the combined score (0..1). */
        public static String grade(double score01) {
            if (score01 >= 0.90) return "Excellent trace!";
            if (score01 >= 0.75) return "Great trace.";
            if (score01 >= 0.55) return "Good — keep following the guide.";
            if (score01 > 0.0) return "Keep practising.";
            return "No trace detected yet.";
        }
    }

    private static final Score ZERO = new Score(0, 0, 0);

    /**
     * F1 over sample points: every guide sample must lie within
     * {@code tolerancePx} of a traced point (coverage) and every traced point
     * within {@code tolerancePx} of the guide (precision).
     */
    public static Score pointScore(List<double[]> guide, List<double[]> user, double tolerancePx) {
        if (guide == null || user == null || guide.isEmpty() || user.isEmpty()) return ZERO;
        double tol2 = tolerancePx * tolerancePx;

        int guideHit = 0;
        for (double[] g : guide) {
            if (nearestSquared(g, user) <= tol2) guideHit++;
        }
        int userHit = 0;
        for (double[] u : user) {
            if (nearestSquared(u, guide) <= tol2) userHit++;
        }
        return fromHits(guideHit, guide.size(), userHit, user.size());
    }

    /**
     * Pixel score: Sobel edges of the drawn canvas vs a dilated guide mask.
     *
     * @param guideMask guide centre-line rasterised as true pixels
     * @param userArgb  the drawn canvas (transparent where nothing was drawn)
     * @param tolerancePx how far an outline may sit from the guide, in pixels
     */
    public static Score edgeScore(boolean[] guideMask, int[] userArgb, int w, int h,
                                  double tolerancePx) {
        if (guideMask == null || userArgb == null || w <= 0 || h <= 0
                || guideMask.length < w * h || userArgb.length < w * h) return ZERO;
        int guideCore = SobelFilter.count(guideMask);
        if (guideCore == 0) return ZERO;

        boolean[] userEdges = SobelFilter.edges(userArgb, w, h);
        int userCore = SobelFilter.count(userEdges);
        if (userCore == 0) return ZERO;

        int radius = (int) Math.max(0, Math.round(tolerancePx));
        boolean[] guideBand = dilate(guideMask, w, h, radius);
        boolean[] userBand = dilate(userEdges, w, h, radius);

        int guideCovered = 0;
        for (int i = 0; i < guideMask.length; i++) {
            if (guideMask[i] && userBand[i]) guideCovered++;
        }
        int userOnGuide = 0;
        for (int i = 0; i < userEdges.length; i++) {
            if (userEdges[i] && guideBand[i]) userOnGuide++;
        }
        return fromHits(guideCovered, guideCore, userOnGuide, userCore);
    }

    /**
     * Rasterise a guide polyline into a boolean mask with a thin stroke, so it
     * can be compared against detected edges.
     */
    public static boolean[] rasterizeGuide(List<double[]> guide, int w, int h, double strokeWidth) {
        if (guide == null || guide.isEmpty() || w <= 0 || h <= 0) return new boolean[Math.max(0, w * h)];
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        try {
            g.setColor(Color.WHITE);
            g.setStroke(new BasicStroke((float) Math.max(1, strokeWidth),
                    BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            double[] xs = new double[guide.size()];
            double[] ys = new double[guide.size()];
            for (int i = 0; i < guide.size(); i++) {
                xs[i] = guide.get(i)[0];
                ys[i] = guide.get(i)[1];
            }
            g.drawPolyline(toInt(xs), toInt(ys), xs.length);
        } finally {
            g.dispose();
        }
        int[] px = img.getRGB(0, 0, w, h, null, 0, w);
        boolean[] mask = new boolean[w * h];
        for (int i = 0; i < mask.length; i++) mask[i] = (px[i] >>> 24) > 0;
        return mask;
    }

    // ------------------------------------------------------------- internals

    private static Score fromHits(int guideHit, int guideTotal, int userHit, int userTotal) {
        double coverage = guideTotal == 0 ? 0 : guideHit / (double) guideTotal;
        double precision = userTotal == 0 ? 0 : userHit / (double) userTotal;
        double f1 = (coverage + precision) == 0 ? 0
                : 2 * coverage * precision / (coverage + precision);
        return new Score(coverage, precision, f1);
    }

    private static double nearestSquared(double[] p, List<double[]> points) {
        double best = Double.POSITIVE_INFINITY;
        for (double[] q : points) {
            double dx = p[0] - q[0];
            double dy = p[1] - q[1];
            double d2 = dx * dx + dy * dy;
            if (d2 < best) best = d2;
        }
        return best;
    }

    /** Square dilation (separable: horizontal pass then vertical pass). */
    public static boolean[] dilate(boolean[] mask, int w, int h, int radius) {
        if (radius <= 0) return mask.clone();
        boolean[] tmp = new boolean[mask.length];
        for (int y = 0; y < h; y++) {
            int row = y * w;
            for (int x = 0; x < w; x++) {
                boolean hit = false;
                for (int k = -radius; k <= radius && !hit; k++) {
                    int xx = x + k;
                    if (xx >= 0 && xx < w && mask[row + xx]) hit = true;
                }
                tmp[row + x] = hit;
            }
        }
        boolean[] out = new boolean[mask.length];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                boolean hit = false;
                for (int k = -radius; k <= radius && !hit; k++) {
                    int yy = y + k;
                    if (yy >= 0 && yy < h && tmp[yy * w + x]) hit = true;
                }
                out[y * w + x] = hit;
            }
        }
        return out;
    }

    private static int[] toInt(double[] values) {
        int[] out = new int[values.length];
        for (int i = 0; i < values.length; i++) out[i] = (int) Math.round(values[i]);
        return out;
    }
}
