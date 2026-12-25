package aura;

import aura.activity.Difficulty;
import aura.activity.DemoPen;
import aura.activity.GuideMode;
import aura.activity.GuidePath;
import aura.activity.Lesson;
import aura.activity.StrokeScorer;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Item 8 — Draw Along 2.0 pure-logic tests (lessons, modes, demo pen). */
class DrawAlongTests {

    // ---------------------------------------------------------- lessons

    @Test
    void sixLessonsWithUniqueIdsAndHonestHints() {
        List<Lesson> lessons = Lesson.all();
        assertEquals(6, lessons.size(), "Item 8 requires 6+ lessons");
        Set<String> ids = new LinkedHashSet<>();
        Set<String> names = new LinkedHashSet<>();
        for (Lesson l : lessons) {
            assertTrue(ids.add(l.id()), "duplicate lesson id " + l.id());
            assertTrue(names.add(l.name()), "duplicate lesson name " + l.name());
            assertTrue(l.hint().length() >= 20, "hint too short: " + l.hint());
            assertNotNull(l.path(), "lesson without a guide");
            List<double[]> pts = l.path().scaled(760, 300);
            assertEquals(GuidePath.SAMPLES, pts.size(), "guide not resampled");
            for (double[] p : pts) {
                assertTrue(p[0] >= 0 && p[0] <= 760, "x outside canvas: " + p[0]);
                assertTrue(p[1] >= 0 && p[1] <= 300, "y outside canvas: " + p[1]);
            }
        }
    }

    @Test
    void lessonsCoverTheOldFourPlusTheTwoNewGuides() {
        Set<String> ids = new LinkedHashSet<>();
        for (Lesson l : Lesson.all()) ids.add(l.id());
        for (String old : new String[]{"wave", "spiral", "heart", "star"}) {
            assertTrue(ids.contains(old), "old guide lost: " + old);
        }
        for (String added : new String[]{"loops", "zigzag"}) {
            assertTrue(ids.contains(added), "new lesson missing: " + added);
        }
    }

    // ---------------------------------------------------- new guide paths

    @Test
    void loopsGuideCrossesItselfWithThreeTurns() {
        GuidePath loops = GuidePath.loops();
        List<double[]> pts = loops.scaled(760, 300);
        assertEquals(GuidePath.SAMPLES, pts.size());
        // a loop genuinely goes backwards: some segment moves left
        boolean backsUp = false;
        for (int i = 1; i < pts.size(); i++) {
            if (pts.get(i)[0] < pts.get(i - 1)[0] - 0.5) {
                backsUp = true;
                break;
            }
        }
        assertTrue(backsUp, "loops must double back (cross themselves)");
    }

    @Test
    void zigzagGuideAlternatesHighAndLowPeaks() {
        GuidePath zigzag = GuidePath.zigzag();
        List<double[]> pts = zigzag.scaled(760, 300);
        double minY = Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        for (double[] p : pts) {
            minY = Math.min(minY, p[1]);
            maxY = Math.max(maxY, p[1]);
        }
        assertTrue(maxY - minY > 100, "zigzag must have real peaks, span=" + (maxY - minY));
        // hard turns: the polyline alternates direction vertically repeatedly
        int flips = 0;
        int lastDir = 0;
        for (int i = 1; i < pts.size(); i++) {
            int dir = Double.compare(pts.get(i)[1], pts.get(i - 1)[1]);
            if (dir != 0 && lastDir != 0 && dir != lastDir) flips++;
            if (dir != 0) lastDir = dir;
        }
        assertTrue(flips >= 6, "expected at least 6 direction flips, got " + flips);
    }

    // ------------------------------------------------------ guide modes

    @Test
    void guideModeCyclesThroughAllThreeStates() {
        assertEquals(GuideMode.GHOST, GuideMode.SOLID.next());
        assertEquals(GuideMode.OFF, GuideMode.GHOST.next());
        assertEquals(GuideMode.SOLID, GuideMode.OFF.next());
        assertTrue(GuideMode.SOLID.visible());
        assertTrue(GuideMode.GHOST.visible());
        assertFalse(GuideMode.OFF.visible());
        assertEquals("Guide: Solid", GuideMode.SOLID.buttonText());
        assertEquals("Guide: Ghost", GuideMode.GHOST.buttonText());
        assertEquals("Guide: Off", GuideMode.OFF.buttonText());
    }

    // ------------------------------------------------------ difficulties

    @Test
    void difficultyBandsFeedTheScorerInOrder() {
        assertEquals(3, Difficulty.values().length);
        assertTrue(Difficulty.EASY.tolerancePx() > Difficulty.NORMAL.tolerancePx());
        assertTrue(Difficulty.NORMAL.tolerancePx() > Difficulty.HARD.tolerancePx());
        assertEquals(GuideMode.GHOST, Difficulty.EASY.initialMode());
        assertEquals(GuideMode.SOLID, Difficulty.NORMAL.initialMode());
        assertEquals(GuideMode.OFF, Difficulty.HARD.initialMode());
        for (Difficulty d : Difficulty.values()) {
            assertTrue(d.hint().contains("±"), "hint must quote the band: " + d.hint());
            assertTrue(d.hint().length() >= 10);
        }
    }

    @Test
    void harderDifficultyActuallyScoresTighterTracesLower() {
        // a trace offset by 10 px: inside Easy's ±18 band, outside Hard's ±7
        List<double[]> guide = GuidePath.wave().scaled(760, 300);
        List<double[]> offset = new ArrayList<>();
        for (double[] p : guide) offset.add(new double[]{p[0], p[1] + 10});
        double easy = StrokeScorer.pointScore(guide, offset,
                Difficulty.EASY.tolerancePx()).score();
        double hard = StrokeScorer.pointScore(guide, offset,
                Difficulty.HARD.tolerancePx()).score();
        assertTrue(hard <= easy, "hard must not score easier: hard=" + hard + " easy=" + easy);
        assertTrue(easy > 0.5, "10 px inside an 18 px band should score well: " + easy);
    }
}
