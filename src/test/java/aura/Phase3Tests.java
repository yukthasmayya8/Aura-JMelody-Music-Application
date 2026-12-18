package aura;

import aura.activity.GuidePath;
import aura.activity.Pacing;
import aura.activity.SobelFilter;
import aura.activity.StrokeScorer;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// ---------------------------------------------------------------- GuidePath

class GuidePathTest {

    @Test void builtInGuidesAreNormalisedAndOrdered() {
        for (GuidePath g : List.of(GuidePath.wave(), GuidePath.spiral(),
                GuidePath.heart(), GuidePath.star())) {
            assertEquals(GuidePath.SAMPLES, g.size(), g.getName() + " sample count");
            double[] xs = g.getXs();
            double[] ys = g.getYs();
            for (int i = 0; i < xs.length; i++) {
                assertTrue(xs[i] >= -0.001 && xs[i] <= 1.001, g.getName() + " x out of range: " + xs[i]);
                assertTrue(ys[i] >= -0.001 && ys[i] <= 1.001, g.getName() + " y out of range: " + ys[i]);
            }
        }
    }

    @Test void pointAtIsClampedAndInterpolates() {
        GuidePath g = GuidePath.wave();
        double[] first = g.pointAt(0);
        double[] last = g.pointAt(1);
        assertEquals(g.getXs()[0], first[0], 1e-9);
        assertEquals(g.getYs()[0], first[1], 1e-9);
        assertEquals(g.getXs()[g.size() - 1], last[0], 1e-9);
        // Out-of-range progress clamps instead of throwing.
        assertArrayEquals(first, g.pointAt(-5), 1e-9);
        assertArrayEquals(last, g.pointAt(99), 1e-9);
        assertArrayEquals(first, g.pointAt(Double.NaN), 1e-9);

        double[] mid = g.pointAt(0.5);
        assertTrue(mid[0] > 0.4 && mid[0] < 0.6, "mid progress lands mid-path");
    }

    @Test void scaledMapsOntoTheCanvas() {
        GuidePath g = GuidePath.star();
        List<double[]> pts = g.scaled(760, 320);
        assertEquals(g.size(), pts.size());
        for (double[] p : pts) {
            assertTrue(p[0] >= -1 && p[0] <= 761, "x=" + p[0]);
            assertTrue(p[1] >= -1 && p[1] <= 321, "y=" + p[1]);
        }
        // The star has real extent: it must not collapse to a point.
        double minX = pts.stream().mapToDouble(p -> p[0]).min().orElse(0);
        double maxX = pts.stream().mapToDouble(p -> p[0]).max().orElse(0);
        assertTrue(maxX - minX > 200, "star spans a good part of the width");
    }

    @Test void heartIsUprightWithTipAtTheBottom() {
        GuidePath heart = GuidePath.heart();
        double lowestY = -1, highestY = 2;
        double lowestXAtTip = -1;
        for (int i = 0; i < heart.size(); i++) {
            double y = heart.getYs()[i];
            if (y > lowestY) { lowestY = y; lowestXAtTip = heart.getXs()[i]; }
            highestY = Math.min(highestY, y);
        }
        assertTrue(lowestY > 0.85, "the pointy tip sits at the bottom of the canvas");
        assertTrue(highestY < 0.2, "the lobes sit at the top");
        assertTrue(Math.abs(lowestXAtTip - 0.5) < 0.1, "the tip is horizontally centred");
    }

    @Test void spiralStartsAtTheCentreAndGrowsOutwards() {
        GuidePath s = GuidePath.spiral();
        double[] start = s.pointAt(0);
        double[] end = s.pointAt(1);
        double rStart = Math.hypot(start[0] - 0.5, start[1] - 0.5);
        double rEnd = Math.hypot(end[0] - 0.5, end[1] - 0.5);
        assertTrue(rStart < 0.1, "starts near the centre");
        assertTrue(rEnd > rStart + 0.3, "ends far from the centre");
    }
}

// ------------------------------------------------------------------- Pacing

class PacingTest {

    @Test void secondsPerLapScalesWithTempo() {
        double slow = Pacing.secondsPerLap(60);
        double fast = Pacing.secondsPerLap(120);
        assertEquals(8.0, slow, 1e-9, "8 beats at 60 BPM = 8 seconds");
        assertEquals(4.0, fast, 1e-9, "doubling the tempo halves the lap");
        assertEquals(Pacing.secondsPerLap(100), Pacing.secondsPerLap(-3), 1e-9,
                "bogus BPM falls back instead of dividing by zero");
        assertTrue(Double.isFinite(Pacing.secondsPerLap(Double.NaN)));
    }

    @Test void progressWrapsAndIsMonotonicWithinALap() {
        double lap = Pacing.secondsPerLap(120); // 4 s
        assertEquals(0, Pacing.progressAt(0, lap), 1e-9);
        assertEquals(0, Pacing.progressAt(-100, lap), 1e-9, "no negative progress");
        assertEquals(0.25, Pacing.progressAt(1000, lap), 1e-9);
        assertEquals(0.50, Pacing.progressAt(2000, lap), 1e-9);
        assertEquals(0.75, Pacing.progressAt(3000, lap), 1e-9);
        assertEquals(0.0, Pacing.progressAt(4000, lap), 1e-9, "exactly one lap wraps to 0");
        assertTrue(Pacing.progressAt(5000, lap) < 0.3, "second lap keeps counting");

        double previous = 0;
        for (int ms = 0; ms < 3900; ms += 100) {
            double p = Pacing.progressAt(ms, lap);
            assertTrue(p >= previous, "progress never goes backwards");
            previous = p;
        }
        assertEquals(0, Pacing.progressAt(1000, 0), 1e-9, "zero lap time is safe");
    }

    @Test void pointAtFollowsTheGuideOnTheCanvas() {
        GuidePath g = GuidePath.wave();
        double lapMs = Pacing.secondsPerLap(120) * 1000;
        double[] a = Pacing.pointAt(g, 0, 120, 760, 320);
        double[] b = Pacing.pointAt(g, lapMs / 2, 120, 760, 320);
        double[] again = Pacing.pointAt(g, lapMs, 120, 760, 320);
        assertArrayEquals(a, again, 1e-6, "one full lap lands back on the start");
        assertNotEquals(a[0] + "," + a[1], b[0] + "," + b[1], "half a lap moved the dot");
        // Faster tempo reaches a further point in the same wall-clock time.
        double[] fast = Pacing.pointAt(g, lapMs / 4, 240, 760, 320);
        assertArrayEquals(Pacing.pointAt(g, lapMs / 2, 120, 760, 320), fast, 1e-6);
        for (double[] p : List.of(a, b, fast)) {
            assertTrue(p[0] >= 0 && p[0] <= 760 && p[1] >= 0 && p[1] <= 320, "on canvas");
        }
    }
}

// --------------------------------------------------------------- SobelFilter

class SobelTest {

    private static int[] flatImage(int w, int h, int argb) {
        int[] px = new int[w * h];
        java.util.Arrays.fill(px, argb);
        return px;
    }

    @Test void flatImageHasNoEdges() {
        int[] px = flatImage(40, 30, 0xFFFFFFFF);
        float[] mag = SobelFilter.magnitudes(px, 40, 30);
        assertEquals(0, SobelFilter.count(SobelFilter.edges(mag, SobelFilter.EDGE_THRESHOLD)),
                "a uniform field produces no edges");
        assertEquals(40 * 30, mag.length);
        assertEquals(0f, mag[0], 1e-6, "border pixels stay 0");
    }

    @Test void verticalLineIsDetectedAtItsColumns() {
        int w = 40, h = 30;
        int[] px = flatImage(w, h, 0xFFFFFFFF);
        for (int y = 0; y < h; y++) {
            for (int x = 18; x <= 21; x++) px[y * w + x] = 0xFF000000; // 4px black bar
        }
        boolean[] edges = SobelFilter.edges(px, w, h);
        assertTrue(edges[10 * w + 17], "left boundary of the bar");
        assertTrue(edges[10 * w + 22], "right boundary of the bar");
        assertFalse(edges[10 * w + 19], "inside a solid bar the gradient is flat");
        assertFalse(edges[10 * w + 5], "empty background stays quiet");
        assertTrue(SobelFilter.count(edges) > 0);
    }

    @Test void opaqueStrokeOnTransparentCanvasIsDetectedByAlphaAlone() {
        // White pen on a fully transparent background: luminance alone would
        // miss it (both sides are "white-ish"), alpha must carry the edge.
        int w = 30, h = 20;
        int[] px = new int[w * h];
        for (int y = 5; y < 15; y++) {
            for (int x = 10; x < 14; x++) px[y * w + x] = 0xFFFFFFFF;
        }
        boolean[] edges = SobelFilter.edges(px, w, h);
        assertTrue(edges[10 * w + 9], "alpha step at the stroke boundary");
        assertTrue(edges[10 * w + 14], "alpha step on the other side");
        assertTrue(SobelFilter.count(edges) > 20, "the whole stroke outline is found");
    }

    @Test void rejectsMismatchedBuffers() {
        assertThrows(IllegalArgumentException.class, () -> SobelFilter.magnitudes(new int[5], 10, 10));
        assertThrows(IllegalArgumentException.class, () -> SobelFilter.magnitudes(new int[100], 0, 10));
    }
}

// -------------------------------------------------------------- StrokeScorer

class StrokeScorerTest {

    private static List<double[]> trace(GuidePath g, double jitter, long seed) {
        java.util.Random rnd = new java.util.Random(seed);
        List<double[]> pts = g.scaled(760, 320);
        List<double[]> out = new ArrayList<>();
        for (double[] p : pts) {
            out.add(new double[]{p[0] + (rnd.nextDouble() - 0.5) * 2 * jitter,
                    p[1] + (rnd.nextDouble() - 0.5) * 2 * jitter});
        }
        return out;
    }

    @Test void perfectTraceScoresVeryHigh() {
        GuidePath g = GuidePath.wave();
        StrokeScorer.Score s = StrokeScorer.pointScore(g.scaled(760, 320), trace(g, 0.5, 1), 10);
        assertEquals(1.0, s.coverage(), 0.02);
        assertEquals(1.0, s.precision(), 0.02);
        assertTrue(s.percent() >= 95, "score was " + s.percent());
        assertEquals("Excellent trace!", StrokeScorer.Score.grade(s.score()));
    }

    @Test void emptyAttemptScoresZeroAndNeverThrows() {
        GuidePath g = GuidePath.heart();
        List<double[]> guide = g.scaled(760, 320);
        StrokeScorer.Score none = StrokeScorer.pointScore(guide, List.of(), 10);
        assertEquals(0, none.percent());
        assertEquals(0, StrokeScorer.pointScore(List.of(), trace(g, 0, 1), 10).percent());
        assertEquals(0, StrokeScorer.pointScore(null, null, 10).percent());
        assertEquals("No trace detected yet.", StrokeScorer.Score.grade(none.score()));
    }

    @Test void traceOfADifferentGuideScoresPoorly() {
        GuidePath wave = GuidePath.wave();
        GuidePath star = GuidePath.star();
        StrokeScorer.Score s = StrokeScorer.pointScore(wave.scaled(760, 320),
                star.scaled(760, 320), 8);
        assertTrue(s.percent() < 40, "star points are mostly off the wave, got " + s.percent());
    }

    @Test void sloppyTraceLowersCoverageBeforePrecision() {
        GuidePath g = GuidePath.spiral();
        List<double[]> guide = g.scaled(760, 320);
        // Only draw the first half of the spiral: coverage ~0.5, precision ~1.
        StrokeScorer.Score half = StrokeScorer.pointScore(guide,
                guide.subList(0, guide.size() / 2), 8);
        assertTrue(half.coverage() > 0.35 && half.coverage() < 0.65,
                "coverage≈ half, was " + half.coverage());
        assertTrue(half.precision() > 0.95, "everything drawn is on the guide");
        assertTrue(half.percent() >= 50 && half.percent() <= 75, "was " + half.percent());

        // Stray marks far from the guide wreck precision instead.
        List<double[]> stray = new ArrayList<>(guide.subList(0, guide.size() / 2));
        for (int i = 0; i < 400; i++) stray.add(new double[]{700 + (i % 10), 10 + (i / 10)});
        StrokeScorer.Score messy = StrokeScorer.pointScore(guide, stray, 8);
        assertTrue(messy.precision() < half.precision(), "stray ink lowers precision");
    }

    @Test void edgeScoreRewardsDrawingOnTheGuideAndPunishesAwayFromIt() {
        GuidePath g = GuidePath.wave();
        int w = 760, h = 320;
        boolean[] guideMask = StrokeScorer.rasterizeGuide(g.scaled(w, h), w, h, 3);

        BufferedImage onGuide = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D g1 = onGuide.createGraphics();
        g1.setColor(java.awt.Color.CYAN);
        g1.setStroke(new java.awt.BasicStroke(6f, java.awt.BasicStroke.CAP_ROUND,
                java.awt.BasicStroke.JOIN_ROUND));
        List<double[]> pts = g.scaled(w, h);
        int[] xs = new int[pts.size()], ys = new int[pts.size()];
        for (int i = 0; i < pts.size(); i++) { xs[i] = (int) pts.get(i)[0]; ys[i] = (int) pts.get(i)[1]; }
        g1.drawPolyline(xs, ys, xs.length);
        g1.dispose();

        BufferedImage away = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D g2 = away.createGraphics();
        g2.setColor(java.awt.Color.RED);
        g2.setStroke(new java.awt.BasicStroke(6f));
        g2.drawLine(20, 300, 740, 300); // straight line along the bottom
        g2.dispose();

        StrokeScorer.Score good = StrokeScorer.edgeScore(guideMask, onGuide.getRGB(0, 0, w, h, null, 0, w),
                w, h, 10);
        StrokeScorer.Score bad = StrokeScorer.edgeScore(guideMask, away.getRGB(0, 0, w, h, null, 0, w),
                w, h, 10);
        StrokeScorer.Score blank = StrokeScorer.edgeScore(guideMask, new int[w * h], w, h, 10);

        assertTrue(good.percent() >= 80, "on-guide trace scored " + good.percent());
        assertTrue(bad.percent() < 30, "off-guide trace scored " + bad.percent());
        assertEquals(0, blank.percent(), "an empty canvas scores 0, not a guess");
        assertTrue(good.score() > bad.score());
    }

    @Test void rasterizeGuideMarksTheGuideAndNothingElse() {
        int w = 200, h = 100;
        boolean[] mask = StrokeScorer.rasterizeGuide(
                List.of(new double[]{20, 50}, new double[]{180, 50}), w, h, 3);
        assertEquals(w * h, mask.length);
        assertTrue(mask[50 * w + 100], "guide pixel is marked");
        assertFalse(mask[10 * w + 100], "far pixel is not");

        boolean[] empty = StrokeScorer.rasterizeGuide(List.of(), w, h, 3);
        assertEquals(w * h, empty.length, "empty guide still returns a full-size mask");
        assertFalse(empty[0], "…that is entirely false");
    }

    @Test void dilationGrowsAMaskByTheRadius() {
        boolean[] mask = new boolean[21 * 21];
        mask[10 * 21 + 10] = true;
        boolean[] grown = aura.activity.StrokeScorer.dilate(mask, 21, 21, 3);
        assertTrue(grown[10 * 21 + 13], "reaches 3px to the right");
        assertTrue(grown[13 * 21 + 10], "reaches 3px down");
        assertFalse(grown[10 * 21 + 14], "does not reach 4px");
        assertEquals(1, SobelFilter.count(mask));
        assertTrue(SobelFilter.count(grown) >= 49, "grows to a 7x7 block");
    }
}
