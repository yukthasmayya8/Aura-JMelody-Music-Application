package aura;

import aura.activity.FingerprintPoster;
import aura.activity.GalleryStore;
import aura.model.Song;
import aura.service.FocusSession;
import aura.service.SpectrumRecorder;
import aura.service.StretchMe;
import aura.store.DailyChallenge;
import aura.store.ListeningStats;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

// ---------------------------------------------------------------- StretchMe

class StretchMeTest {

    private static List<Song> catalogue() {
        return List.of(
                Song.builder("a", "Alpha").mood("Calm").genre("Ambient").build(),
                Song.builder("b", "Beta").mood("Calm").genre("Ambient").build(),
                Song.builder("c", "Gamma").mood("Happy").genre("Pop").build(),
                Song.builder("d", "Delta").mood("Happy").genre("Pop").build(),
                Song.builder("e", "Epsilon").mood("Focus").genre("Jazz").build());
    }

    private static Map<String, Integer> plays() {
        Map<String, Integer> m = new HashMap<>();
        m.put("a", 10);
        m.put("b", 4);
        return m; // c, d, e never played
    }

    @Test void familiarEndPutsMostPlayedFirstWithRealReasons() {
        List<StretchMe.Recommendation> out = StretchMe.select(catalogue(), plays(), 0.0, 5);
        assertEquals(5, out.size());
        assertEquals("Alpha", out.get(0).song().getTitle());
        assertEquals("Beta", out.get(1).song().getTitle());
        assertTrue(out.get(0).reason().contains("10 times"), out.get(0).reason());
        assertTrue(out.get(0).reason().startsWith("Familiar"));
        assertTrue(out.get(1).reason().contains("4 times"), out.get(1).reason());
    }

    @Test void surpriseEndPutsLeastPlayedFirstAndSaysWhy() {
        List<StretchMe.Recommendation> out = StretchMe.select(catalogue(), plays(), 1.0, 5);
        Set<String> firstThree = new HashSet<>();
        for (int i = 0; i < 3; i++) firstThree.add(out.get(i).song().getTitle());
        assertEquals(Set.of("Gamma", "Delta", "Epsilon"), firstThree,
                "the three never-played tracks lead at the Surprise end");
        assertEquals("Alpha", out.get(4).song().getTitle(), "the favourite sinks to last");
        assertTrue(out.get(0).reason().startsWith("Surprise"), out.get(0).reason());
        assertTrue(out.get(0).reason().contains("haven't played"), out.get(0).reason());
        assertTrue(out.get(4).reason().contains("least-played"), out.get(4).reason());
    }

    @Test void halfwaySliderMixesFamiliarAndUnfamiliar() {
        List<StretchMe.Recommendation> out = StretchMe.select(catalogue(), plays(), 0.5, 5);
        assertEquals("Alpha", out.get(0).song().getTitle(), "most familiar first");
        assertEquals("Gamma", out.get(1).song().getTitle(), "…then straight to an unheard one");
        assertEquals("Beta", out.get(2).song().getTitle(), "…then back to a favourite");
        for (StretchMe.Recommendation r : out) {
            assertTrue(r.reason().startsWith("A gentle stretch"), r.reason());
        }
    }

    @Test void everyPickCarriesANonBlankReason() {
        for (double slider : new double[]{0, 0.2, 0.4, 0.6, 0.8, 1}) {
            List<StretchMe.Recommendation> out = StretchMe.select(catalogue(), plays(), slider, 5);
            assertEquals(5, out.size());
            for (StretchMe.Recommendation r : out) {
                assertNotNull(r.reason());
                assertFalse(r.reason().isBlank(), "blank reason at slider " + slider);
                assertNotNull(r.song());
            }
        }
    }

    @Test void selectionIsDeterministicAndRespectsTheLimit() {
        List<StretchMe.Recommendation> first = StretchMe.select(catalogue(), plays(), 0.35, 3);
        List<StretchMe.Recommendation> second = StretchMe.select(catalogue(), plays(), 0.35, 3);
        assertEquals(first.size(), second.size());
        for (int i = 0; i < first.size(); i++) {
            assertEquals(first.get(i).song().getId(), second.get(i).song().getId());
            assertEquals(first.get(i).reason(), second.get(i).reason());
        }
        assertEquals(3, first.size());
        assertEquals(0, StretchMe.select(catalogue(), plays(), 0.5, 0).size());
        assertEquals(0, StretchMe.select(List.of(), plays(), 0.5, 5).size());
        assertEquals(0, StretchMe.select(null, null, 0.5, 5).size());
        // Out-of-range sliders and missing history must not blow up.
        assertEquals(5, StretchMe.select(catalogue(), null, -3, 5).size());
        assertEquals(5, StretchMe.select(catalogue(), plays(), 42, 5).size());
    }

    @Test void sliderIsClampedAndNaNIsTreatedAsFamiliar() {
        List<StretchMe.Recommendation> nan = StretchMe.select(catalogue(), plays(), Double.NaN, 5);
        assertEquals("Alpha", nan.get(0).song().getTitle(), "NaN behaves like the Familiar end");
        List<StretchMe.Recommendation> over = StretchMe.select(catalogue(), plays(), 9, 5);
        assertEquals("Gamma", over.get(0).song().getTitle(), "slider > 1 clamps to the Surprise end");
        List<StretchMe.Recommendation> under = StretchMe.select(catalogue(), plays(), -9, 5);
        assertEquals("Alpha", under.get(0).song().getTitle(), "slider < 0 clamps to the Familiar end");
    }
}

// ------------------------------------------------------------ DailyChallenge

class DailyChallengeTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 19);

    @Test void taskIsDeterministicForADateAndVariesAcrossDays() {
        DailyChallenge.Task a = DailyChallenge.taskFor(TODAY);
        DailyChallenge.Task b = DailyChallenge.taskFor(TODAY);
        assertEquals(a, b, "the same date always yields the same challenge");
        assertNotNull(a.label());
        assertFalse(a.label().isBlank());
        assertTrue(a.target() > 0);

        Set<String> ids = new HashSet<>();
        for (int i = 0; i < 9; i++) ids.add(DailyChallenge.taskFor(TODAY.plusDays(i)).id());
        assertTrue(ids.size() >= 3, "challenges rotate across days, saw only " + ids.size());
    }

    @Test void streakCountsConsecutiveDaysAndSurvivesATodayInProgress() {
        Set<LocalDate> days = new HashSet<>();
        assertEquals(0, DailyChallenge.streakOf(days, TODAY), "nothing completed");

        days.add(TODAY);
        assertEquals(1, DailyChallenge.streakOf(days, TODAY));

        days.add(TODAY.minusDays(1));
        assertEquals(2, DailyChallenge.streakOf(days, TODAY));

        // Today not earned yet must not break yesterday's run.
        Set<LocalDate> onlyYesterday = Set.of(TODAY.minusDays(1));
        assertEquals(1, DailyChallenge.streakOf(onlyYesterday, TODAY));

        // A gap of one whole day resets everything.
        Set<LocalDate> gap = Set.of(TODAY.minusDays(3), TODAY.minusDays(4));
        assertEquals(0, DailyChallenge.streakOf(gap, TODAY), "streak broke across the gap");

        Set<LocalDate> six = new HashSet<>();
        for (int i = 0; i < 6; i++) six.add(TODAY.minusDays(i));
        assertEquals(6, DailyChallenge.streakOf(six, TODAY));
        assertEquals(0, DailyChallenge.streakOf(null, TODAY));
    }

    @Test void bestStreakFindsTheLongestRunEver() {
        Set<LocalDate> days = new HashSet<>();
        for (int i = 0; i < 3; i++) days.add(TODAY.minusDays(i));
        days.add(TODAY.minusDays(10));
        days.add(TODAY.minusDays(8)); // separate 2-day run (9 is missing)
        assertEquals(3, DailyChallenge.bestStreakOf(days));
        assertEquals(0, DailyChallenge.bestStreakOf(Set.of()));
        assertEquals(1, DailyChallenge.bestStreakOf(Set.of(TODAY)));
    }

    @Test void badgesLightUpAsTheStreakGrows() {
        List<DailyChallenge.Badge> zero = DailyChallenge.badges(0);
        assertEquals(5, zero.size());
        assertTrue(zero.stream().noneMatch(DailyChallenge.Badge::earned));

        List<DailyChallenge.Badge> seven = DailyChallenge.badges(7);
        assertTrue(seven.get(0).earned(), "First task");
        assertTrue(seven.get(1).earned(), "3-day");
        assertTrue(seven.get(2).earned(), "7-day");
        assertFalse(seven.get(3).earned(), "14-day not yet");
        assertFalse(seven.get(4).earned(), "30-day not yet");
    }

    @Test void completionPersistsAcrossInstances(@TempDir Path dir) throws IOException {
        DailyChallenge store = new DailyChallenge(dir);
        assertFalse(store.isCompleted(TODAY));
        assertTrue(store.markCompleted(TODAY));
        assertTrue(store.isCompleted(TODAY));
        assertEquals(1, store.streak(TODAY));

        DailyChallenge reloaded = new DailyChallenge(dir);
        assertTrue(reloaded.isCompleted(TODAY), "progress survives a restart");
        assertEquals(1, reloaded.streak(TODAY));
        assertNull(reloaded.getWarning());
        assertTrue(Files.exists(store.getFile()));
    }

    @Test void corruptFileKeepsAWarningAndStartsClean(@TempDir Path dir) throws IOException {
        Files.writeString(dir.resolve("challenge.json"), "{ not json at all");
        DailyChallenge store = new DailyChallenge(dir);
        assertNotNull(store.getWarning());
        assertEquals(0, store.streak(LocalDate.now()));
        assertTrue(store.completedDays().isEmpty());
    }

    @Test void progressComesFromRealEventsAndStaysWithinTheTarget(@TempDir Path dir) {
        DailyChallenge store = new DailyChallenge(dir);
        ListeningStats stats = new ListeningStats(dir);
        LocalDate today = LocalDate.now(); // listening counters are recorded against today

        DailyChallenge.Task sketch = new DailyChallenge.Task(
                "sk", DailyChallenge.KIND_SKETCH, null, null, "Save a sketch in Sketch Studio", 1);
        DailyChallenge.Task score = new DailyChallenge.Task(
                "sc", DailyChallenge.KIND_SCORE, null, "drawalong", "Score 70% or better in Draw Along", 70);
        DailyChallenge.Task mood = new DailyChallenge.Task(
                "mo", DailyChallenge.KIND_LISTEN_MOOD, "Calm", null, "Listen to 2 Calm songs", 2);
        DailyChallenge.Task any = new DailyChallenge.Task(
                "an", DailyChallenge.KIND_LISTEN_ANY, null, null, "Listen to 4 different songs", 4);

        // Nothing done yet → honest zeros.
        assertEquals(0, store.progressFor(sketch, stats, today));
        assertEquals(0, store.progressFor(score, stats, today));
        assertEquals(0, store.progressFor(mood, stats, today));
        assertEquals(0, store.progressFor(any, stats, today));

        // A saved sketch and an 82% Draw Along trace (what Play & Do records).
        assertTrue(store.recordEvent("sketch", 1, today));
        assertTrue(store.recordEvent("drawalong", 82, today));
        assertEquals(1, store.progressFor(sketch, stats, today));
        assertEquals(70, store.progressFor(score, stats, today), "clamped to the 70% target");
        assertEquals(82, store.progressValue("drawalong", today), "the raw best score is kept");

        // Clamped to the task target — a 150% score still reads 70 / 70.
        assertTrue(store.recordEvent("drawalong", 150, today));
        assertEquals(70, store.progressFor(score, stats, today));
        assertEquals(150, store.progressValue("drawalong", today));

        // Listening progress comes from ListeningStats, not from events.
        stats.recordPlay(Song.builder("c1", "Calm one").mood("Calm").build(), System.currentTimeMillis());
        stats.recordPlay(Song.builder("h1", "Happy one").mood("Happy").build(), System.currentTimeMillis());
        assertEquals(1, store.progressFor(mood, stats, today));
        assertEquals(2, store.progressFor(any, stats, today));
    }

    @Test void progressPersistsAndJunkEventsAreIgnored(@TempDir Path dir) {
        DailyChallenge store = new DailyChallenge(dir);
        LocalDate today = LocalDate.of(2026, 12, 19);
        store.recordEvent("drawalong", 74, today);

        // Best-of-day semantics: a worse retry never lowers the record.
        assertTrue(store.recordEvent("drawalong", 40, today));
        assertEquals(74, store.progressValue("drawalong", today));

        // Junk is rejected without side effects.
        assertFalse(store.recordEvent(null, 10, today));
        assertFalse(store.recordEvent("  ", 10, today));
        assertFalse(store.recordEvent("drawalong", 10, null));
        assertFalse(store.recordEvent("drawalong", 0, today));
        assertFalse(store.recordEvent("drawalong", -5, today));
        assertEquals(0, store.progressValue("sketch", today));
        assertEquals(0, store.progressValue(null, today));

        // Survives a restart, and a different day is untouched.
        DailyChallenge reloaded = new DailyChallenge(dir);
        assertEquals(74, reloaded.progressValue("drawalong", today));
        assertEquals(0, reloaded.progressValue("drawalong", today.plusDays(1)));
        assertNull(reloaded.getWarning());
    }
}

// ------------------------------------------------------------- ListeningStats

class ListeningStatsTest {

    @Test void recordsPlaysMoodsAndMinutes() {
        ListeningStats stats = new ListeningStats(java.nio.file.Path.of(
                System.getProperty("java.io.tmpdir"), "aura-stats-none-" + System.nanoTime()));
        long now = System.currentTimeMillis();
        stats.recordPlay(Song.builder("s1", "One").mood("Calm").mood("Focus").build(), now);
        stats.recordPlay(Song.builder("s1", "One").mood("Calm").mood("Focus").build(), now);
        stats.recordPlay(Song.builder("s2", "Two").mood("Happy").build(), now);
        stats.addListening(125_000); // 2 minutes

        assertEquals(2, stats.totalMinutes());
        assertEquals(2, stats.distinctSongsOn(LocalDate.now()));
        assertEquals(2, stats.moodPlaysOn("calm", LocalDate.now()));
        assertEquals(1, stats.moodPlaysOn("Happy", LocalDate.now()), "mood keys normalise");
        assertEquals(0, stats.moodPlaysOn("Energetic", LocalDate.now()));
        assertEquals(2, stats.playCounts().get("s1"));
        assertEquals(List.of("s1", "s2"), stats.topSongs(5).stream().map(Map.Entry::getKey).toList());
        assertTrue(stats.topMoods(1).get(0).getKey().equals("calm")
                || stats.topMoods(1).get(0).getKey().equals("focus"));
    }

    @Test void streakCountsConsecutiveListeningDays() {
        ListeningStats stats = new ListeningStats(java.nio.file.Path.of(
                System.getProperty("java.io.tmpdir"), "aura-stats-none-" + System.nanoTime()));
        long now = System.currentTimeMillis();
        long dayMs = 86_400_000L;

        stats.recordPlay(Song.builder("x", "X").mood("Calm").build(), now);
        assertEquals(1, stats.streakDays(LocalDate.now()), "listened today");

        stats.recordPlay(Song.builder("x", "X").mood("Calm").build(), now - dayMs);
        assertEquals(2, stats.streakDays(LocalDate.now()), "today + yesterday");

        stats.recordPlay(Song.builder("x", "X").mood("Calm").build(), now - 4 * dayMs);
        assertEquals(2, stats.streakDays(LocalDate.now()), "a gap further back does not extend it");

        ListeningStats fresh = new ListeningStats(java.nio.file.Path.of(
                System.getProperty("java.io.tmpdir"), "aura-stats-none-" + System.nanoTime()));
        fresh.recordPlay(Song.builder("x", "X").mood("Calm").build(), now - dayMs);
        assertEquals(1, fresh.streakDays(LocalDate.now()), "yesterday only — today still open");
        fresh.recordPlay(Song.builder("x", "X").mood("Calm").build(), now - 3 * dayMs);
        assertEquals(1, fresh.streakDays(LocalDate.now()),
                "the gap beyond yesterday stops the streak at yesterday's single day");
    }

    @Test void savesAndReloadsWithoutLosingAnything(@TempDir Path dir) {
        ListeningStats stats = new ListeningStats(dir);
        long now = System.currentTimeMillis();
        stats.recordPlay(Song.builder("s1", "One").mood("Calm").build(), now);
        stats.addListening(300_000);
        assertTrue(stats.save());
        assertNull(stats.getWarning());

        ListeningStats loaded = new ListeningStats(dir);
        assertEquals(5, loaded.totalMinutes());
        assertEquals(1, loaded.playCounts().get("s1"));
        assertEquals(1, loaded.moodPlaysOn("calm", LocalDate.now()));
        assertEquals(1, loaded.streakDays(LocalDate.now()));
        assertNull(loaded.getWarning());
    }

    @Test void corruptStatsFileYieldsAWarningNotFakeNumbers(@TempDir Path dir) throws IOException {
        Files.writeString(dir.resolve("stats.json"), "{{{ nope");
        ListeningStats stats = new ListeningStats(dir);
        assertNotNull(stats.getWarning());
        assertEquals(0, stats.totalMinutes());
        assertTrue(stats.playCounts().isEmpty());
        assertTrue(stats.topMoods(5).isEmpty());
    }

    @Test void ignoresSongsWithoutIdsAndNegativeTime() {
        ListeningStats stats = new ListeningStats(java.nio.file.Path.of(
                System.getProperty("java.io.tmpdir"), "aura-stats-none-" + System.nanoTime()));
        stats.recordPlay(null, System.currentTimeMillis());
        stats.recordPlay(Song.builder(null, "No id").mood("Calm").build(), System.currentTimeMillis());
        stats.recordPlay(Song.builder("  ", "Blank id").mood("Calm").build(), System.currentTimeMillis());
        stats.addListening(-5_000);
        assertTrue(stats.playCounts().isEmpty());
        assertEquals(0, stats.totalMinutes());
    }
}

// -------------------------------------------------------------- FocusSession

class FocusSessionTest {

    @Test void studyFlipsToBreakExactlyAtTheBoundary() {
        FocusSession s = new FocusSession(25, 5);
        assertEquals(FocusSession.Phase.IDLE, s.phase());
        s.start();
        assertEquals(FocusSession.Phase.STUDY, s.phase());
        assertEquals(25 * 60_000L, s.remainingMs());

        assertFalse(s.tick(25 * 60_000L - 1));
        assertEquals(1, s.remainingMs());
        assertTrue(s.tick(1), "crossing the boundary flips the phase");
        assertEquals(FocusSession.Phase.BREAK, s.phase());
        assertEquals(5 * 60_000L, s.remainingMs());
        assertEquals(1, s.completedCycles());
    }

    @Test void overshootingCarriesIntoTheNextPhaseInsteadOfLosingTime() {
        FocusSession s = new FocusSession(1, 1);
        s.start();
        boolean flipped = s.tick(90_000); // 1 min study + 30 s break
        assertTrue(flipped);
        assertEquals(FocusSession.Phase.BREAK, s.phase());
        assertEquals(30_000, s.remainingMs());
    }

    @Test void volumeEasesDownOnBreakAndBackUpWhenStudyResumes() {
        FocusSession s = new FocusSession(1, 5);
        s.start();
        assertEquals(1.0, s.volumeScale(), 1e-9, "full volume while studying");

        s.tick(60_000); // → break
        assertEquals(FocusSession.Phase.BREAK, s.phase());
        assertEquals(1.0, s.volumeScale(), 1e-9, "fade starts from full");
        s.tick(FocusSession.BREAK_FADE_MS / 2);
        double half = s.volumeScale();
        assertTrue(half < 1.0 && half > FocusSession.BREAK_VOLUME, "gentle mid-fade: " + half);
        s.tick(FocusSession.BREAK_FADE_MS);
        assertEquals(FocusSession.BREAK_VOLUME, s.volumeScale(), 1e-9, "bottoms out at the floor");

        s.tick(s.remainingMs()); // break ends exactly → study resumes from the floor
        assertEquals(FocusSession.Phase.STUDY, s.phase());
        assertTrue(s.volumeScale() <= FocusSession.BREAK_VOLUME + 0.01, "ramp restarts from the floor");
        s.tick(FocusSession.STUDY_FADE_MS);
        assertEquals(1.0, s.volumeScale(), 1e-9, "back to full for the next block");
    }

    @Test void stoppingRestoresFullVolumeAndFormatIsReadable() {
        FocusSession s = new FocusSession(25, 5);
        s.start();
        s.tick(60_000);
        s.stop();
        assertEquals(FocusSession.Phase.IDLE, s.phase());
        assertEquals(1.0, s.volumeScale(), 1e-9);
        assertEquals(0, s.remainingMs());
        assertFalse(s.tick(1_000), "an idle session does not advance");
        assertEquals("2:30", FocusSession.format(150_000));
        assertEquals("0:00", FocusSession.format(-10));
    }
}

// ---------------------------------------------------------- SpectrumRecorder

class SpectrumRecorderTest {

    @Test void capsTheColumnsAndKeepsTheWholeTrackRepresented() {
        SpectrumRecorder rec = new SpectrumRecorder();
        rec.startSong("song-1");
        assertEquals("song-1", rec.getSongId());
        for (int i = 0; i < 400; i++) {
            rec.accept(new float[]{i, i + 1, i + 2});
        }
        assertTrue(rec.size() <= SpectrumRecorder.MAX_COLUMNS, "size was " + rec.size());
        assertTrue(rec.size() >= SpectrumRecorder.MAX_COLUMNS / 2,
                "halving keeps roughly a full budget, not a trickle");
        float[][] cols = rec.columns();
        assertArrayEquals(new float[]{0f, 1f, 2f}, cols[0], "the opening of the track survives");
    }

    @Test void renderableOnlyOnceThereIsEnoughSignal() {
        SpectrumRecorder rec = new SpectrumRecorder();
        assertFalse(rec.isRenderable());
        for (int i = 0; i < SpectrumRecorder.MIN_COLUMNS - 1; i++) rec.accept(new float[]{1f});
        assertFalse(rec.isRenderable());
        rec.accept(new float[]{1f});
        assertTrue(rec.isRenderable());
    }

    @Test void startSongClearsThePreviousRecordingAndBadInputIsIgnored() {
        SpectrumRecorder rec = new SpectrumRecorder();
        rec.startSong("a");
        rec.accept(new float[]{1f, 2f});
        rec.startSong("b");
        assertEquals(0, rec.size(), "a new track starts from zero");
        assertEquals("b", rec.getSongId());

        rec.accept(null);
        rec.accept(new float[]{});
        assertEquals(0, rec.size());
        rec.accept(new float[]{Float.NaN, Float.POSITIVE_INFINITY, 3f});
        float[][] cols = rec.columns();
        assertEquals(0f, cols[0][0], "NaN flattened");
        assertEquals(0f, cols[0][1], "Infinity flattened");
        assertEquals(3f, cols[0][2]);

        // Defensive copies: mutating the returned arrays must not alter the recorder.
        cols[0][2] = 99f;
        assertEquals(3f, rec.columns()[0][2]);

        rec.startSong(null);
        assertNull(rec.getSongId());
        assertTrue(rec.isEmpty());
    }
}

// --------------------------------------------------------- FingerprintPoster

class FingerprintPosterTest {

    private static final int[] PALETTE = {0xFF0B1026, 0xFF111a3d, 0xFF0B1026, 0xFF22D3EE};

    @Test void posterIsFullSizeAndFullyOpaque() {
        BufferedImage img = FingerprintPoster.render(
                Song.builder("s", "Neon Drift").artist("AURA").build(),
                "Energetic", LocalDate.of(2026, 12, 19), new float[][]{{1, 2, 3}}, PALETTE);
        assertEquals(FingerprintPoster.WIDTH, img.getWidth());
        assertEquals(FingerprintPoster.HEIGHT, img.getHeight());
        assertEquals(255, img.getRGB(5, 5) >>> 24, "background is opaque");
        assertEquals(255, img.getRGB(450, 1150) >>> 24, "footer is opaque");
    }

    @Test void spectrumBarsAreActuallyDrawn() {
        float[][] columns = new float[40][];
        for (int i = 0; i < columns.length; i++) columns[i] = new float[]{i % 5 + 1f};
        BufferedImage withSpectrum = FingerprintPoster.render(
                Song.builder("s", "Neon Drift").build(), "Energetic", LocalDate.now(),
                columns, PALETTE);
        BufferedImage without = FingerprintPoster.render(
                Song.builder("s", "Neon Drift").build(), "Energetic", LocalDate.now(),
                new float[][]{}, PALETTE);

        int differing = 0;
        for (int y = 640; y < 1020; y += 3) {
            for (int x = 72; x < 828; x += 3) {
                if (withSpectrum.getRGB(x, y) != without.getRGB(x, y)) differing++;
            }
        }
        assertTrue(differing > 100, "bars change the fingerprint band, differing=" + differing);
    }

    @Test void titleAndDateAreRenderedAsText() {
        BufferedImage img = FingerprintPoster.render(
                Song.builder("s", "Neon Drift").artist("Someone").build(),
                "Calm", LocalDate.of(2026, 1, 5), new float[][]{{1f}}, PALETTE);
        int bright = 0;
        for (int y = 200; y < 330; y++) {
            for (int x = 72; x < 700; x++) {
                int p = img.getRGB(x, y);
                int r = (p >> 16) & 0xFF, g = (p >> 8) & 0xFF, b = p & 0xFF;
                if (r > 180 && g > 180 && b > 180) bright++;
            }
        }
        assertTrue(bright > 50, "the title is drawn in light ink, bright pixels=" + bright);

        // Blank/absent metadata must still render a poster, not throw.
        BufferedImage fallback = FingerprintPoster.render(null, null, null, null, null);
        assertEquals(FingerprintPoster.WIDTH, fallback.getWidth());
    }

    @Test void savedPosterLandsInTheGallery(@TempDir Path dir) throws IOException {
        GalleryStore store = new GalleryStore(dir);
        Path file = FingerprintPoster.save(
                Song.builder("s", "Neon Drift").build(), "Energetic", LocalDate.now(),
                new float[][]{{1f, 2f}}, PALETTE, store);
        assertTrue(Files.exists(file));
        assertTrue(file.getFileName().toString().startsWith("Neon_Drift-fingerprint-"));
        assertTrue(file.getFileName().toString().endsWith(".png"));
        assertEquals(1, store.list().size());
        assertNotNull(javax.imageio.ImageIO.read(file.toFile()));
    }
}
