package aura.activity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Ripple Pond (Calm, Phase 5): the music drops rings into a pond and the
 * player taps to send their own ring — a resonance scores when two ring
 * fronts touch. Pure logic, no JavaFX.
 *
 * <p>Music rings spawn only from detected spectrum onsets at the band's
 * position; player rings only from real taps. A pair resonates at most once
 * (when |dist − (r_player + r_music)| first enters the tolerance band, the
 * fronts are tangent), and rings that expand past their maximum without
 * meeting anything simply fade — there is no fail state, the score is an
 * honest count of real resonances.
 */
public final class RipplePondGame {

    /** Growth speed of music rings (px/s). */
    public static final double MUSIC_DR = 55;
    /** Growth speed of player rings (px/s). */
    public static final double PLAYER_DR = 95;
    public static final double MUSIC_MAX_R = 150;
    public static final double PLAYER_MAX_R = 260;
    /** Ring fronts within this many pixels count as touching. */
    public static final double TOUCH_TOLERANCE = 12;
    /** Cap on live rings (a busy pond stays readable). */
    public static final int MAX_RINGS = 40;

    /** One expanding ring. */
    public static final class Ring {
        public final int id;
        public final double x;
        public final double y;
        public final double dr;
        public final double maxR;
        public final boolean player;
        double r;

        private Ring(int id, double x, double y, double dr, double maxR, boolean player) {
            this.id = id;
            this.x = x;
            this.y = y;
            this.dr = dr;
            this.maxR = maxR;
            this.player = player;
        }
    }

    private final double width;
    private final double height;
    private final List<Ring> rings = new ArrayList<>();
    private final Set<Long> touchedPairs = new HashSet<>();
    private final PeakDetector peaks = new PeakDetector();
    private int nextId = 1;
    private int resonances;

    public RipplePondGame(double width, double height) {
        this.width = width;
        this.height = height;
    }

    /**
     * Feed a spectrum frame at {@code nowSec}; a detected onset drops a music
     * ring at the band's horizontal position (vertical scatter is derived
     * from the band index, so placement is deterministic and testable).
     */
    public void onSpectrum(float[] magnitudes, double nowSec) {
        int band = peaks.detect(magnitudes, nowSec);
        if (band < 0 || magnitudes.length == 0) return;
        double x = (band + 0.5) / magnitudes.length * width;
        double y = height * (0.30 + 0.40 * ((band * 7) % 10) / 10.0);
        addRing(x, y, MUSIC_DR, MUSIC_MAX_R, false);
    }

    /** A real tap starts the player's ring at the tap point. */
    public void tap(double x, double y) {
        addRing(x, y, PLAYER_DR, PLAYER_MAX_R, true);
    }

    private void addRing(double x, double y, double dr, double maxR, boolean player) {
        if (rings.size() >= MAX_RINGS) return;
        rings.add(new Ring(nextId++, x, y, dr, maxR, player));
    }

    /**
     * Advance every ring by {@code dtSec} and count new resonances. Returns
     * how many resonances happened during this step (for the UI pulse).
     */
    public int update(double dtSec) {
        if (dtSec <= 0) return 0;
        for (Ring ring : rings) ring.r += ring.dr * dtSec;

        int fresh = 0;
        for (Ring p : rings) {
            if (!p.player) continue;
            for (Ring m : rings) {
                if (m.player) continue;
                long key = pairKey(p.id, m.id);
                if (touchedPairs.contains(key)) continue;
                double dist = Math.hypot(p.x - m.x, p.y - m.y);
                if (Math.abs(dist - (p.r + m.r)) <= TOUCH_TOLERANCE) {
                    touchedPairs.add(key);
                    resonances++;
                    fresh++;
                }
            }
        }

        List<Integer> gone = new ArrayList<>();
        for (int i = rings.size() - 1; i >= 0; i--) {
            Ring ring = rings.get(i);
            if (ring.r >= ring.maxR) {
                gone.add(ring.id);
                rings.remove(i);
            }
        }
        for (int id : gone) {
            final int fid = id;
            touchedPairs.removeIf(k -> k / 1_000_000L == fid || k % 1_000_000L == fid);
        }
        return fresh;
    }

    private static long pairKey(int playerId, int musicId) {
        return playerId * 1_000_000L + musicId;
    }

    /** Live rings, for rendering (music rings first is not guaranteed). */
    public List<Ring> rings() {
        return List.copyOf(rings);
    }

    public int getResonances() { return resonances; }

    public int activeRings() { return rings.size(); }

    /** Fresh round: clears the pond but keeps nothing from before. */
    public void reset() {
        rings.clear();
        touchedPairs.clear();
        peaks.reset();
        nextId = 1;
        resonances = 0;
    }
}
