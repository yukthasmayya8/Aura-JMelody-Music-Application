package aura.activity;

import java.util.ArrayList;
import java.util.List;

/**
 * Beat Catcher (Energetic, Phase 5): notes fall on real spectrum peaks and
 * the player taps the lane to score — combo and accuracy, pure logic.
 *
 * <p>Nothing here is scripted: notes are spawned only by onsets detected in
 * the audio that is actually playing ({@link #onSpectrum}), placed in the
 * lane of the strongest band. A tap judges the nearest unjudged note in that
 * lane; notes that pass the hit line unjudged are misses and break the
 * combo. Accuracy is an honest ratio over all judgements.
 */
public final class BeatCatcherGame {

    /** Result of one tap. {@link Judgement#NONE} means nothing to judge. */
    public enum Judgement { PERFECT, GOOD, NONE }

    public static final int LANES = 4;
    /** Seconds a note falls from the top of the play field to the hit line. */
    public static final double TRAVEL_SEC = 1.6;
    /** |Δt| within this many seconds is a perfect hit. */
    public static final double PERFECT_WIN_SEC = 0.07;
    /** |Δt| within this many seconds is a good hit; beyond that it is late. */
    public static final double GOOD_WIN_SEC = 0.15;
    public static final int SCORE_PERFECT = 100;
    public static final int SCORE_GOOD = 50;
    /** Cap on concurrently falling notes (a wall of notes is no fun). */
    public static final int MAX_ACTIVE = 24;
    /** Minimum seconds between two spawns in the same lane. */
    public static final double MIN_LANE_GAP_SEC = 0.35;

    /** One falling note; {@code hitTimeSec} is when it crosses the hit line. */
    public static final class Note {
        public final int id;
        public final int lane;
        public final double hitTimeSec;
        boolean judged;

        Note(int id, int lane, double hitTimeSec) {
            this.id = id;
            this.lane = lane;
            this.hitTimeSec = hitTimeSec;
        }
    }

    private final PeakDetector peaks = new PeakDetector();
    private final List<Note> notes = new ArrayList<>();
    private int nextId = 1;

    private int score;
    private int combo;
    private int maxCombo;
    private int perfect;
    private int good;
    private int misses;

    /**
     * Feed a spectrum frame at {@code nowSec}; a detected onset spawns a
     * note in the lane of the strongest band, falling for {@link #TRAVEL_SEC}.
     */
    public void onSpectrum(float[] magnitudes, double nowSec) {
        int band = peaks.detect(magnitudes, nowSec);
        if (band < 0 || magnitudes.length == 0) return;
        int lane = Math.min(LANES - 1, (int) ((long) band * LANES / magnitudes.length));
        double hitTime = nowSec + TRAVEL_SEC;
        for (Note n : notes) {
            if (!n.judged && n.lane == lane && Math.abs(n.hitTimeSec - hitTime) < MIN_LANE_GAP_SEC) {
                return; // too soon after the previous note in this lane
            }
        }
        if (activeCount() >= MAX_ACTIVE) return;
        notes.add(new Note(nextId++, lane, hitTime));
    }

    /**
     * Tap a lane at {@code nowSec}: judges the nearest unjudged note in that
     * lane when it is within the good window (combo grows), otherwise does
     * nothing — only a missed note breaks the combo.
     */
    public Judgement tap(int lane, double nowSec) {
        Note best = null;
        double bestDt = Double.MAX_VALUE;
        for (Note n : notes) {
            if (n.judged || n.lane != lane) continue;
            double dt = Math.abs(n.hitTimeSec - nowSec);
            if (dt < bestDt) {
                bestDt = dt;
                best = n;
            }
        }
        if (best == null || bestDt > GOOD_WIN_SEC) return Judgement.NONE;
        best.judged = true;
        combo++;
        if (combo > maxCombo) maxCombo = combo;
        if (bestDt <= PERFECT_WIN_SEC) {
            perfect++;
            score += SCORE_PERFECT;
            return Judgement.PERFECT;
        }
        good++;
        score += SCORE_GOOD;
        return Judgement.GOOD;
    }

    /** Advance the clock: notes that passed the hit line become misses. */
    public void tick(double nowSec) {
        for (Note n : notes) {
            if (!n.judged && nowSec > n.hitTimeSec + GOOD_WIN_SEC) {
                n.judged = true;
                misses++;
                combo = 0;
            }
        }
        notes.removeIf(n -> n.judged);
    }

    /** Unjudged notes, for rendering (position = f(hitTimeSec, nowSec)). */
    public List<Note> activeNotes() {
        List<Note> out = new ArrayList<>();
        for (Note n : notes) if (!n.judged) out.add(n);
        return out;
    }

    public int activeCount() {
        int c = 0;
        for (Note n : notes) if (!n.judged) c++;
        return c;
    }

    /**
     * Honest accuracy over every judgement so far: perfect + good versus
     * everything that was judged (hits and misses). 0% before the first
     * judgement.
     */
    public double accuracy() {
        int judged = perfect + good + misses;
        return judged == 0 ? 0.0 : 100.0 * (perfect + good) / judged;
    }

    public int getScore() { return score; }
    public int getCombo() { return combo; }
    public int getMaxCombo() { return maxCombo; }
    public int getPerfect() { return perfect; }
    public int getGood() { return good; }
    public int getMisses() { return misses; }

    /** Start a fresh round (keeps nothing from the previous one). */
    public void reset() {
        notes.clear();
        peaks.reset();
        nextId = 1;
        score = 0;
        combo = 0;
        maxCombo = 0;
        perfect = 0;
        good = 0;
        misses = 0;
    }
}
