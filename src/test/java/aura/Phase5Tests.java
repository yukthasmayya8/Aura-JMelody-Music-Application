package aura;

import aura.activity.BeatCatcherGame;
import aura.activity.PeakDetector;
import aura.activity.RipplePondGame;
import aura.store.MoodGarden;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// ------------------------------------------------------------ PeakDetector

class PeakDetectorTest {

    /** Linear 0..1 test level → the dB value JavaFX would deliver for it. */
    private static float db(float linear) {
        return (float) (-60.0 + 60.0 * linear);
    }

    private static float[] flat(float linear, int bands) {
        float[] m = new float[bands];
        java.util.Arrays.fill(m, db(linear));
        return m;
    }

    @Test
    void dbToLinearNormalisesTheJavaFxScale() {
        assertEquals(1.0, PeakDetector.dbToLinear(0f), 1e-9);      // 0 dB ceiling
        assertEquals(0.5, PeakDetector.dbToLinear(-30f), 1e-9);    // mid scale
        assertEquals(0.0, PeakDetector.dbToLinear(-60f), 1e-9);    // floor
        assertEquals(0.0, PeakDetector.dbToLinear(-100f), 1e-9);   // digital silence
        assertEquals(0.0, PeakDetector.dbToLinear(Float.NaN), 1e-9);
    }

    @Test
    void firstFrameNeverFires() {
        PeakDetector d = new PeakDetector();
        assertEquals(-1, d.detect(flat(0.05f, 8), 0.0));
    }

    @Test
    void silenceNeverFires() {
        PeakDetector d = new PeakDetector();
        float[] silence = new float[8];
        java.util.Arrays.fill(silence, -100f); // real digital silence from JavaFX
        for (int t = 0; t < 10; t++) {
            assertEquals(-1, d.detect(silence, t * 0.1), "frame " + t);
        }
    }

    @Test
    void onsetFiresWithStrongestBand() {
        PeakDetector d = new PeakDetector();
        assertEquals(-1, d.detect(flat(0.05f, 8), 0.0));   // baseline
        float[] burst = flat(0.10f, 8);
        burst[6] = db(0.90f);                               // strongest band is 6
        assertEquals(6, d.detect(burst, 0.1));              // sharp rise → fire
        assertEquals(-1, d.detect(flat(0.10f, 8), 0.2));    // steady → no fire
    }

    @Test
    void refractorySuppressesDoubleFire() {
        PeakDetector d = new PeakDetector();
        d.detect(flat(0.05f, 8), 0.0);
        d.detect(flat(0.20f, 8), 0.1);                      // fires at 0.1s
        assertEquals(-1, d.detect(flat(0.40f, 8), 0.15));   // inside refractory
        assertEquals(0, d.detect(flat(0.80f, 8), 0.30));    // after refractory, rise again
    }
}

// --------------------------------------------------------- BeatCatcherGame

class BeatCatcherGameTest {

    /** Linear 0..1 test level → the dB value JavaFX would deliver for it. */
    private static float db(float linear) {
        return (float) (-60.0 + 60.0 * linear);
    }

    private static float[] flat(float linear, int bands) {
        float[] m = new float[bands];
        java.util.Arrays.fill(m, db(linear));
        return m;
    }

    /** Baseline frame then a burst, so the detector fires at {@code t}. */
    private static int spawn(BeatCatcherGame g, int bands, double baselineT, double burstT) {
        g.onSpectrum(flat(0.05f, bands), baselineT);
        g.onSpectrum(flat(0.25f, bands), burstT);
        return g.activeNotes().size();
    }

    @Test
    void peakSpawnsNoteInStrongestBandLane() {
        BeatCatcherGame g = new BeatCatcherGame();
        g.onSpectrum(flat(0.05f, 8), 0.0);
        float[] burst = flat(0.25f, 8);
        burst[6] = db(1.0f);
        g.onSpectrum(burst, 0.1);
        List<BeatCatcherGame.Note> notes = g.activeNotes();
        assertEquals(1, notes.size());
        // band 6 of 8 → lane 6*4/8 = 3
        assertEquals(3, notes.get(0).lane);
        assertEquals(0.1 + BeatCatcherGame.TRAVEL_SEC, notes.get(0).hitTimeSec, 1e-9);
    }

    @Test
    void perfectTapScoresAndBuildsCombo() {
        BeatCatcherGame g = new BeatCatcherGame();
        spawn(g, 8, 0.0, 0.1);
        double hit = 0.1 + BeatCatcherGame.TRAVEL_SEC;
        assertEquals(BeatCatcherGame.Judgement.PERFECT, g.tap(0, hit));
        assertEquals(100, g.getScore());
        assertEquals(1, g.getCombo());
        assertEquals(1, g.getMaxCombo());
        assertEquals(100.0, g.accuracy(), 1e-9);
    }

    @Test
    void goodWindowScoresHalf() {
        BeatCatcherGame g = new BeatCatcherGame();
        spawn(g, 8, 0.0, 0.1);
        double hit = 0.1 + BeatCatcherGame.TRAVEL_SEC;
        assertEquals(BeatCatcherGame.Judgement.GOOD, g.tap(0, hit + 0.10));
        assertEquals(50, g.getScore());
        assertEquals(1, g.getCombo());
    }

    @Test
    void lateTapIsNoneAndMissBreaksCombo() {
        BeatCatcherGame g = new BeatCatcherGame();
        g.onSpectrum(flat(0.05f, 8), 0.0);
        g.onSpectrum(flat(0.25f, 8), 0.1);                   // note 1 → hit 1.7
        g.onSpectrum(flat(0.05f, 8), 0.4);                   // dip so the detector re-arms
        g.onSpectrum(flat(0.25f, 8), 0.5);                   // note 2 → hit 2.1
        assertEquals(2, g.activeNotes().size());

        double hit1 = 0.1 + BeatCatcherGame.TRAVEL_SEC;
        double hit2 = 0.5 + BeatCatcherGame.TRAVEL_SEC;
        assertEquals(BeatCatcherGame.Judgement.PERFECT, g.tap(0, hit1));    // combo 1
        assertEquals(BeatCatcherGame.Judgement.NONE, g.tap(1, hit1));       // empty lane
        assertEquals(BeatCatcherGame.Judgement.NONE, g.tap(0, hit2 + 1.0)); // nothing near
        g.tick(hit2 + 0.2);                                               // note 2 passes late
        assertEquals(0, g.getCombo());                                    // miss breaks it
        assertEquals(1, g.getMaxCombo());                                 // best remembered
        assertEquals(1, g.getMisses());
        assertEquals(50.0, g.accuracy(), 1e-9);                           // 1 hit / 2 judged
    }

    @Test
    void sameNoteCannotBeJudgedTwice() {
        BeatCatcherGame g = new BeatCatcherGame();
        spawn(g, 8, 0.0, 0.1);
        double hit = 0.1 + BeatCatcherGame.TRAVEL_SEC;
        assertEquals(BeatCatcherGame.Judgement.PERFECT, g.tap(0, hit));
        assertEquals(BeatCatcherGame.Judgement.NONE, g.tap(0, hit)); // already judged
        assertEquals(100, g.getScore());
    }

    @Test
    void laneGapPreventsNoteWalls() {
        BeatCatcherGame g = new BeatCatcherGame();
        g.onSpectrum(flat(0.05f, 8), 0.0);
        g.onSpectrum(flat(0.25f, 8), 0.1);                   // note 1 (lane 0)
        g.onSpectrum(flat(0.10f, 8), 0.2);                   // steady, no fire
        g.onSpectrum(flat(0.25f, 8), 0.3);                   // note 2 candidate
        // hit times differ by 0.2s < 0.35s lane gap → second note suppressed
        assertEquals(1, g.activeNotes().size());
    }

    @Test
    void accuracyIsHonestOverAllJudgements() {
        BeatCatcherGame g = new BeatCatcherGame();
        spawn(g, 8, 0.0, 0.1);
        double hit = 0.1 + BeatCatcherGame.TRAVEL_SEC;
        g.tap(0, hit);                                       // perfect
        g.tick(hit + 0.2);                                   // note 1 done
        spawn(g, 8, 1.0, 1.1);
        double hit2 = 1.1 + BeatCatcherGame.TRAVEL_SEC;
        g.tap(0, hit2 + 0.10);                               // good
        g.tick(hit2 + 0.2);
        spawn(g, 8, 2.0, 2.1);
        double hit3 = 2.1 + BeatCatcherGame.TRAVEL_SEC;
        g.tick(hit3 + 0.2);                                  // missed
        // 2 hits + 1 miss → 66.67%
        assertEquals(200.0 / 3.0, g.accuracy(), 1e-9);
        assertEquals(0, g.getCombo());
    }

    @Test
    void resetStartsFresh() {
        BeatCatcherGame g = new BeatCatcherGame();
        spawn(g, 8, 0.0, 0.1);
        g.tap(0, 0.1 + BeatCatcherGame.TRAVEL_SEC);
        g.reset();
        assertEquals(0, g.getScore());
        assertEquals(0, g.getCombo());
        assertEquals(0, g.getPerfect());
        assertEquals(0, g.activeNotes().size());
        assertEquals(0.0, g.accuracy(), 1e-9);
    }
}

// ------------------------------------------------------------ RipplePondGame

class RipplePondGameTest {

    /** Linear 0..1 test level → the dB value JavaFX would deliver for it. */
    private static float db(float linear) {
        return (float) (-60.0 + 60.0 * linear);
    }

    private static float[] flat(float linear, int bands) {
        float[] m = new float[bands];
        java.util.Arrays.fill(m, db(linear));
        return m;
    }

    private static void musicPeak(RipplePondGame g, int bands, double t) {
        g.onSpectrum(flat(0.05f, bands), t - 0.1);
        g.onSpectrum(flat(0.25f, bands), t);
    }

    @Test
    void tapSpawnsPlayerRing() {
        RipplePondGame g = new RipplePondGame(760, 320);
        g.tap(100, 100);
        assertEquals(1, g.activeRings());
        assertTrue(g.rings().get(0).player);
    }

    @Test
    void musicPeakSpawnsMusicRing() {
        RipplePondGame g = new RipplePondGame(760, 320);
        musicPeak(g, 4, 0.1);
        assertEquals(1, g.activeRings());
        assertFalse(g.rings().get(0).player);
    }

    @Test
    void tapOnTheDropPointFiresExactlyOneResonance() {
        RipplePondGame g = new RipplePondGame(760, 320);
        musicPeak(g, 4, 0.1);                                // band 0 → (95, 96)
        g.tap(95, 96);                                       // same spot: fronts meet at once
        int fresh = g.update(0.05);
        assertEquals(1, fresh);
        assertEquals(1, g.getResonances());
        // the pair can never resonate twice
        for (int i = 0; i < 50; i++) g.update(0.1);
        assertEquals(1, g.getResonances());
    }

    @Test
    void farApartRingsNeverResonateAndThenFade() {
        RipplePondGame g = new RipplePondGame(760, 320);
        g.tap(0, 0);
        // band 3 of 4 → x = (3+0.5)/4*760 = 665: farther than both max radii
        g.onSpectrum(flat(0.05f, 4), 0.0);
        float[] burst = flat(0.25f, 4);
        burst[3] = db(1.0f);
        g.onSpectrum(burst, 0.1);
        for (int i = 0; i < 100; i++) g.update(0.1);         // 10s: everything expires
        assertEquals(0, g.getResonances());
        assertEquals(0, g.activeRings());
    }

    @Test
    void nonPositiveDeltaDoesNothing() {
        RipplePondGame g = new RipplePondGame(760, 320);
        g.tap(10, 10);
        assertEquals(0, g.update(0));
        assertEquals(0, g.update(-1));
        assertEquals(1, g.activeRings());
    }

    @Test
    void resetClearsEverything() {
        RipplePondGame g = new RipplePondGame(760, 320);
        musicPeak(g, 4, 0.1);
        g.tap(95, 96);
        g.update(0.05);
        assertEquals(1, g.getResonances());
        g.reset();
        assertEquals(0, g.getResonances());
        assertEquals(0, g.activeRings());
    }
}

// --------------------------------------------------------------- MoodGarden

class MoodGardenTest {

    @TempDir
    Path dir;

    @Test
    void plantsOncePerSong() {
        MoodGarden garden = new MoodGarden(dir);
        assertTrue(garden.plant("s1", "Classical", "Gymnopedie", LocalDate.of(2026, 12, 19)));
        assertFalse(garden.plant("s1", "Classical", "Gymnopedie", LocalDate.of(2026, 12, 19)));
        assertEquals(1, garden.size());
    }

    @Test
    void listeningGrowsAndCapsAt100() {
        MoodGarden garden = new MoodGarden(dir);
        garden.plant("s1", "calm", "Alpha", LocalDate.now());
        assertTrue(garden.addListening("s1", 120));           // 120s of 240s → 50%
        assertEquals(50.0, garden.get("s1").growth(), 1e-6);
        assertTrue(garden.addListening("s1", 10_000));        // caps
        assertEquals(MoodGarden.MAX_GROWTH, garden.get("s1").growth(), 1e-9);
        assertFalse(garden.addListening("s1", 10));           // already mature
        assertFalse(garden.addListening("missing", 10));      // no plant, no growth
    }

    @Test
    void stageThresholds() {
        assertEquals(0, MoodGarden.stage(0));
        assertEquals(0, MoodGarden.stage(14.9));
        assertEquals(1, MoodGarden.stage(15));
        assertEquals(2, MoodGarden.stage(40));
        assertEquals(3, MoodGarden.stage(70));
        assertEquals(3, MoodGarden.stage(99.9));
        assertEquals(4, MoodGarden.stage(100));
        assertEquals("Bloom", MoodGarden.stageName(100));
        assertEquals("Seed", MoodGarden.stageName(0));
    }

    @Test
    void wateringBoostsButNeverExceedsMax() {
        MoodGarden garden = new MoodGarden(dir);
        garden.plant("s1", "classical", "Alpha", LocalDate.now());
        assertTrue(garden.water("s1"));
        assertEquals(MoodGarden.WATER_BOOST, garden.get("s1").growth(), 1e-9);
        for (int i = 0; i < 40; i++) garden.water("s1");
        assertEquals(MoodGarden.MAX_GROWTH, garden.get("s1").growth(), 1e-9);
        assertFalse(garden.water("s1"));                     // mature: no-op
    }

    @Test
    void persistsAndReloads() {
        MoodGarden garden = new MoodGarden(dir);
        garden.plant("s1", "Classical", "Gymnopedie", LocalDate.of(2026, 12, 19));
        garden.addListening("s1", 60);                       // 25%
        garden.water("s1");                                  // +4 → 29%
        assertTrue(Files.exists(dir.resolve("garden.json")));

        MoodGarden reloaded = new MoodGarden(dir);
        assertEquals(1, reloaded.size());
        MoodGarden.Plant p = reloaded.get("s1");
        assertNotNull(p);
        assertEquals("Gymnopedie", p.title());
        assertEquals("classical", p.mood());
        assertEquals("2026-12-19", p.plantedDay());
        assertEquals(29.0, p.growth(), 0.05);
    }

    @Test
    void junkFileIsSurvivable() throws java.io.IOException {
        Files.writeString(dir.resolve("garden.json"), "{not json");
        MoodGarden garden = new MoodGarden(dir);
        assertEquals(0, garden.size());
        assertNotNull(garden.getWarning());
        assertTrue(garden.plant("s1", "calm", "Alpha", LocalDate.now())); // still usable
    }

    @Test
    void overallGrowthAndMatureCountAreHonest() {
        MoodGarden garden = new MoodGarden(dir);
        garden.plant("a", "calm", "A", LocalDate.now());
        garden.plant("b", "happy", "B", LocalDate.now());
        garden.addListening("a", 240);                       // a mature
        garden.addListening("b", 120);                       // b at 50%
        assertEquals(1, garden.matureCount());
        assertEquals(75.0, garden.overallGrowth(), 1e-6);
        assertEquals(0, new MoodGarden(dir.resolve("empty-subdir")).overallGrowth());
    }
}
