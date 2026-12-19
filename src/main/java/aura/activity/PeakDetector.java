package aura.activity;

/**
 * Onset (beat) detector over the live spectrum for the Phase 5 games —
 * pure logic, no JavaFX.
 *
 * <p><b>Input scale:</b> JavaFX {@code MediaPlayer} delivers spectrum
 * magnitudes in <b>decibels</b> (roughly −100 dB silence to 0 dB ceiling).
 * {@link #dbToLinear(float)} normalises them to 0..1 using the same −60 dB
 * floor convention as the Player visualiser, so digital silence maps to 0
 * and loud bands approach 1.
 *
 * <p><b>Detection:</b> onset detection uses <i>spectral flux</i> — the sum of
 * the positive frame-to-frame rises across all bands. A beat makes the flux
 * spike while steady passages (even loud ones) keep it near zero, so the
 * detector is immune to the slow loudness drift that defeats a plain
 * energy-ratio test. A peak fires when the flux exceeds a slowly adapting
 * baseline by a factor, with a refractory period so one hit does not spawn a
 * note every frame. Silence never fires. The returned band index is the
 * loudest band of the firing frame, where the game places the note/ring.
 */
public final class PeakDetector {

    /** Minimum seconds between two peaks. */
    public static final double DEFAULT_REFRACTORY_SEC = 0.18;
    /** Flux must exceed the slow baseline by this factor (onset spike). */
    public static final double DEFAULT_FLUX_RATIO = 1.6;
    /** Absolute floor: below this summed rise there is only noise/jitter. */
    public static final double DEFAULT_MIN_FLUX = 0.05;
    /** Baseline EMA weight per frame — slow enough to ignore single beats. */
    public static final double DEFAULT_BASELINE_ALPHA = 0.06;

    /** Smallest band rise that may claim the onset's band (noise guard). */
    public static final double MIN_BAND_RISE = 0.02;
    /** The claiming band must actually be audible after the rise. */
    public static final double MIN_BAND_LEVEL = 0.05;

    /** dB floor used for normalisation (matches the Player visualiser). */
    public static final double DB_FLOOR = -60.0;

    private final double refractorySec;
    private final double fluxRatio;
    private final double minFlux;
    private final double alpha;

    /** Linear (0..1) magnitudes of the previous frame, or null before the first. */
    private double[] prevLin;
    private double fluxBaseline;
    private double lastFireSec = Double.NEGATIVE_INFINITY;

    public PeakDetector() {
        this(DEFAULT_REFRACTORY_SEC, DEFAULT_FLUX_RATIO, DEFAULT_MIN_FLUX);
    }

    public PeakDetector(double refractorySec, double fluxRatio, double minFlux) {
        this(refractorySec, fluxRatio, minFlux, DEFAULT_BASELINE_ALPHA);
    }

    public PeakDetector(double refractorySec, double fluxRatio, double minFlux, double alpha) {
        this.refractorySec = refractorySec;
        this.fluxRatio = fluxRatio;
        this.minFlux = minFlux;
        this.alpha = alpha;
    }

    /**
     * Normalise one dB magnitude to 0..1 (0 dB → 1, floor and below → 0).
     * Non-finite values are treated as silence.
     */
    public static double dbToLinear(float db) {
        if (!Float.isFinite(db)) return 0.0;
        double norm = (db - DB_FLOOR) / (0.0 - DB_FLOOR); // (db + 60) / 60
        return Math.max(0.0, Math.min(1.0, norm));
    }

    /**
     * Feed one spectrum frame (dB magnitudes) at time {@code nowSec}
     * (seconds on the game clock). Returns the loudest band index of the
     * detected onset, or -1 when this frame has no peak.
     */
    public int detect(float[] magnitudes, double nowSec) {
        if (magnitudes == null || magnitudes.length == 0) {
            prevLin = null;
            return -1;
        }
        int bands = magnitudes.length;
        if (prevLin == null || prevLin.length != bands) {
            // First frame: remember the spectrum, never fire on it.
            prevLin = new double[bands];
            for (int i = 0; i < bands; i++) prevLin[i] = dbToLinear(magnitudes[i]);
            fluxBaseline = 0.0;
            return -1;
        }
        double flux = 0;
        int best = -1;
        double bestScore = -1;
        for (int i = 0; i < bands; i++) {
            double lin = dbToLinear(magnitudes[i]);
            double rise = lin - prevLin[i];
            if (rise > 0) {
                flux += rise;
                // Relative rise: how much THIS band jumped compared with its
                // own previous level. Raw loudness would park every note on
                // the bass lane; the relative jump lets mid/high bands win
                // theirs, so notes spread across the lanes honestly.
                if (rise >= MIN_BAND_RISE && lin >= MIN_BAND_LEVEL) {
                    double score = rise / (0.1 + prevLin[i]);
                    if (score > bestScore) {
                        bestScore = score;
                        best = i;
                    }
                }
            }
            prevLin[i] = lin;
        }
        boolean fire = flux >= minFlux
                && flux > fluxBaseline * fluxRatio
                && nowSec - lastFireSec >= refractorySec;
        fluxBaseline += (flux - fluxBaseline) * alpha; // slow follow
        if (!fire) return -1;
        lastFireSec = nowSec;

        if (best >= 0) return best;
        // No band rose meaningfully (possible on a pure low-end thump):
        // fall back to the loudest band of the frame.
        int loudest = 0;
        double loudestValue = -1;
        for (int i = 0; i < bands; i++) {
            double lin = dbToLinear(magnitudes[i]);
            if (lin > loudestValue) {
                loudestValue = lin;
                loudest = i;
            }
        }
        return loudest;
    }

    /** Forget history (new song / new round). */
    public void reset() {
        prevLin = null;
        fluxBaseline = 0.0;
        lastFireSec = Double.NEGATIVE_INFINITY;
    }
}
