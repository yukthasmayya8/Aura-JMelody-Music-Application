package aura;

import aura.activity.StressBusterGame;
import aura.service.BreathingPatterns;
import aura.service.BreathingPatterns.Pattern;
import aura.service.BreathingPatterns.Phase;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Companion Edition — Item 2 (Relax Mode): pure-logic tests for the breathing
 * patterns that swell the shared volume and the Stress Buster pond. No JavaFX,
 * no player — the views only render what these classes compute.
 */
class RelaxTests {

    // ------------------------------------------------------- BreathingPatterns

    @Test void patternCycleLengthsAreCorrect() {
        assertEquals(8.0, BreathingPatterns.fourFour().cycleSeconds());
        assertEquals(16.0, BreathingPatterns.box().cycleSeconds());
        assertEquals(19.0, BreathingPatterns.fourSevenEight().cycleSeconds());
    }

    @Test void allThreePatternsAreOffered() {
        List<Pattern> all = BreathingPatterns.all();
        assertEquals(3, all.size());
        assertEquals("4-4", all.get(0).key());
        assertEquals("box", all.get(1).key());
        assertEquals("4-7-8", all.get(2).key());
    }

    @Test void byKeyIsCaseInsensitiveAndFallsBackToFourFour() {
        assertEquals("box", BreathingPatterns.byKey("BOX").key());
        assertEquals("box", BreathingPatterns.byKey("box").key());
        assertEquals("4-7-8", BreathingPatterns.byKey("4-7-8").key());
        assertEquals("4-4", BreathingPatterns.byKey("nonsense").key());
        assertEquals("4-4", BreathingPatterns.byKey(null).key());
    }

    @Test void phaseAtWalksTheCycleInOrder() {
        Pattern p = BreathingPatterns.fourFour();
        assertEquals("Inhale", BreathingPatterns.phaseAt(p, 0).name());
        assertEquals("Inhale", BreathingPatterns.phaseAt(p, 3.9).name());
        assertEquals("Exhale", BreathingPatterns.phaseAt(p, 4).name());
        assertEquals("Exhale", BreathingPatterns.phaseAt(p, 7.9).name());
        assertEquals("Inhale", BreathingPatterns.phaseAt(p, 8).name()); // loops
        assertEquals("Inhale", BreathingPatterns.phaseAt(p, 80.5).name()); // 10 cycles in
    }

    @Test void phaseAtCoversBoxAndFourSevenEightHolds() {
        Pattern box = BreathingPatterns.box();
        assertEquals("Inhale", BreathingPatterns.phaseAt(box, 2).name());
        assertEquals("Hold", BreathingPatterns.phaseAt(box, 5).name());
        assertEquals("Exhale", BreathingPatterns.phaseAt(box, 9).name());
        assertEquals("Hold", BreathingPatterns.phaseAt(box, 14).name());

        Pattern f478 = BreathingPatterns.fourSevenEight();
        assertEquals("Inhale", BreathingPatterns.phaseAt(f478, 1).name());
        assertEquals("Hold", BreathingPatterns.phaseAt(f478, 5).name());
        assertEquals("Exhale", BreathingPatterns.phaseAt(f478, 12).name());
    }

    @Test void phaseProgressRunsFromZeroToOneWithinEachPhase() {
        Pattern p = BreathingPatterns.fourFour();
        assertEquals(0.0, BreathingPatterns.phaseProgress(p, 0), 1e-9);
        assertEquals(0.5, BreathingPatterns.phaseProgress(p, 2), 1e-9);
        assertEquals(0.75, BreathingPatterns.phaseProgress(p, 7), 1e-9); // 3s into exhale
        assertEquals(0.0, BreathingPatterns.phaseProgress(p, 8), 1e-9);  // next cycle
        // Negative / NaN elapsed never produce negative progress.
        assertTrue(BreathingPatterns.phaseProgress(p, -5) >= 0);
        assertTrue(BreathingPatterns.phaseProgress(p, Double.NaN) >= 0);
    }

    @Test void volumeScaleRampsUpOnInhaleAndDownOnExhale() {
        Pattern p = BreathingPatterns.fourFour();
        double min = BreathingTimerScale.MIN;
        assertEquals(min, BreathingPatterns.volumeScale(p, 0, min), 1e-9);
        assertEquals(1.0, BreathingPatterns.volumeScale(p, 4, min), 1e-9);   // full at end of inhale
        assertEquals((min + 1) / 2, BreathingPatterns.volumeScale(p, 2, min), 1e-9);
        assertEquals(1.0, BreathingPatterns.volumeScale(p, 4, min), 1e-9);   // start of exhale
        assertEquals((min + 1) / 2, BreathingPatterns.volumeScale(p, 6, min), 1e-9); // halfway down
        assertEquals(min, BreathingPatterns.volumeScale(p, 8, min), 1e-9);   // empty at end of exhale
    }

    @Test void volumeScaleHoldsStayPinnedToTheRightLevel() {
        Pattern box = BreathingPatterns.box();
        double min = BreathingTimerScale.MIN;
        assertEquals(1.0, BreathingPatterns.volumeScale(box, 6, min), 1e-9);  // hold after inhale → full
        assertEquals(min, BreathingPatterns.volumeScale(box, 14, min), 1e-9); // hold after exhale → floor
        // Result always stays within [min, 1] anywhere in the cycle.
        for (double t = 0; t <= 16; t += 0.25) {
            double s = BreathingPatterns.volumeScale(box, t, min);
            assertTrue(s >= min - 1e-9 && s <= 1.0 + 1e-9, "scale out of range at t=" + t + ": " + s);
        }
    }

    @Test void volumeScaleNeverDipsBelowTheFloor() {
        Pattern f478 = BreathingPatterns.fourSevenEight();
        double min = BreathingTimerScale.MIN;
        for (double t = 0; t <= 19; t += 0.1) {
            double s = BreathingPatterns.volumeScale(f478, t, min);
            assertTrue(s >= min - 1e-9, "below floor at t=" + t);
            assertTrue(s <= 1.0 + 1e-9, "above ceiling at t=" + t);
        }
        assertEquals(min, BreathingPatterns.volumeScale(f478, 19.0, min), 1e-9); // exact cycle end
    }

    @Test void patternNeedsAtLeastOnePhase() {
        assertTrue(catchIae(() -> new Pattern("bad", "Bad", List.of())) instanceof IllegalArgumentException);
        assertTrue(catchIae(() -> new Phase("Inhale", 0)) instanceof IllegalArgumentException);
        // Defensive copy: mutating the source list can't corrupt a pattern.
        java.util.ArrayList<Phase> src = new java.util.ArrayList<>(List.of(new Phase("Inhale", 4)));
        Pattern p = new Pattern("k", "K", src);
        src.clear();
        assertEquals(1, p.phases().size());
        assertEquals(4.0, p.cycleSeconds());
    }

    @Test void unknownPatternNeverThrows() {
        assertNotNull(BreathingPatterns.byKey(""));
        assertNotNull(BreathingPatterns.byKey("4 4"));
        assertEquals(8.0, BreathingPatterns.byKey("whatever").cycleSeconds());
    }

    // -------------------------------------------------------- StressBusterGame

    @Test void pondSpawnsOnCadenceWhileUpdating() {
        StressBusterGame game = new StressBusterGame();
        game.update(StressBusterGame.SPAWN_EVERY_SEC);
        assertEquals(1, game.getLive());
        game.update(StressBusterGame.SPAWN_EVERY_SEC);
        assertEquals(2, game.getLive());
        assertEquals(2 * StressBusterGame.SPAWN_EVERY_SEC, game.getElapsed(), 1e-9);
        // Non-positive dt is ignored (a paused clock never advances).
        game.update(0);
        game.update(-1);
        assertEquals(2, game.getLive());
        assertEquals(2 * StressBusterGame.SPAWN_EVERY_SEC, game.getElapsed(), 1e-9);
    }

    @Test void liveBubblesAreCappedAtMax() {
        StressBusterGame game = new StressBusterGame();
        // 10 spawns over 9s — before the earliest bubble can float off.
        for (int i = 0; i < 10; i++) game.update(0.9);
        assertEquals(StressBusterGame.MAX_LIVE, game.getLive());
        assertTrue(game.getLive() <= StressBusterGame.MAX_LIVE);
    }

    @Test void bubblesRiseAndFloatOffTheTopCountedNotPenalised() {
        StressBusterGame game = new StressBusterGame();
        game.update(StressBusterGame.SPAWN_EVERY_SEC); // one bubble at the bottom
        StressBusterGame.Bubble first = game.bubbles().get(0);
        // Long enough for even the slowest bubble (26 px/s) to clear 300+41 px.
        game.update(20);
        assertTrue(game.getFloated() >= 1, "the first bubble should have floated off");
        assertEquals(0, game.getPopped());
        assertTrue(game.bubbles().stream().noneMatch(b -> b.y() == first.y()));
    }

    @Test void tapPopsTheBubbleUnderTheFinger() {
        StressBusterGame game = new StressBusterGame();
        game.update(StressBusterGame.SPAWN_EVERY_SEC);
        StressBusterGame.Bubble b = game.bubbles().get(0);
        assertTrue(game.tap(b.x(), b.y()));
        assertEquals(1, game.getPopped());
        assertEquals(0, game.getLive());
        // A tap on open water pops nothing and counts nothing.
        assertFalse(game.tap(b.x(), b.y() + 200));
        assertEquals(1, game.getPopped());
    }

    @Test void tapRadiusIsForgivingButNotLoose() {
        StressBusterGame game = new StressBusterGame();
        game.update(StressBusterGame.SPAWN_EVERY_SEC);
        StressBusterGame.Bubble b = game.bubbles().get(0);
        // Just inside the 1.15× tolerance pops…
        assertTrue(game.tap(b.x() + b.radius() * 1.1, b.y()));
        game.reset();
        game.update(StressBusterGame.SPAWN_EVERY_SEC);
        StressBusterGame.Bubble b2 = game.bubbles().get(0);
        // …clearly outside it does not.
        assertFalse(game.tap(b2.x() + b2.radius() * 2, b2.y()));
    }

    @Test void resetClearsEveryCounterAndThePond() {
        StressBusterGame game = new StressBusterGame();
        game.update(StressBusterGame.SPAWN_EVERY_SEC * 4);
        StressBusterGame.Bubble b = game.bubbles().get(0);
        game.tap(b.x(), b.y());
        game.update(30); // some float away too
        assertTrue(game.getPopped() > 0 || game.getFloated() > 0);

        game.reset();
        assertEquals(0, game.getLive());
        assertEquals(0, game.getPopped());
        assertEquals(0, game.getFloated());
        assertEquals(0.0, game.getElapsed(), 1e-9);
        assertTrue(game.bubbles().isEmpty());
    }

    @Test void bubblesSpawnBelowTheCanvasAndRiseUpwards() {
        StressBusterGame game = new StressBusterGame();
        game.update(StressBusterGame.SPAWN_EVERY_SEC);
        StressBusterGame.Bubble b = game.bubbles().get(0);
        // Born below the waterline (bottom edge at/below the canvas floor)…
        assertTrue(b.y() + b.radius() >= StressBusterGame.HEIGHT);
        assertTrue(b.y() <= StressBusterGame.HEIGHT + b.radius());
        double y0 = b.y();
        game.update(0.5);
        StressBusterGame.Bubble moved = game.bubbles().stream()
                .filter(x -> x.x() == b.x()).findFirst().orElseThrow();
        assertTrue(moved.y() < y0, "bubbles must rise");
        // Deterministic x spread stays inside the canvas width.
        assertTrue(moved.x() >= 60 && moved.x() < StressBusterGame.WIDTH - 60);
    }

    /** Small helper so the constructor-rejection tests read cleanly. */
    private static Throwable catchIae(Runnable r) {
        try {
            r.run();
            return null;
        } catch (RuntimeException e) {
            return e;
        }
    }

    /** Mirror of BreathingTimer.MIN_SCALE (the service class needs JavaFX). */
    private static final class BreathingTimerScale {
        static final double MIN = 0.55;
    }
}
