package aura.service;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Named 10-band equalizer presets (pure logic).
 * The JavaFX {@code AudioEqualizer} exposes exactly 10 bands with gain in
 * [-12, +12] dB, so presets are validated against those limits here and the
 * PlaybackService just applies the numbers.
 */
public final class EqualizerPresets {

    public static final int BANDS = 10;
    public static final double MIN_GAIN = -12.0;
    public static final double MAX_GAIN = 12.0;
    public static final String DEFAULT = "Flat";

    private static final Map<String, double[]> PRESETS = new LinkedHashMap<>();

    static {
        PRESETS.put("Flat",            new double[]{0, 0, 0, 0, 0, 0, 0, 0, 0, 0});
        PRESETS.put("Bass Boost",      new double[]{9, 8, 6, 4, 2, 0, 0, 0, 0, 0});
        PRESETS.put("Bass Cut",        new double[]{-7, -6, -4, -2, 0, 0, 0, 0, 0, 0});
        PRESETS.put("Vocal",           new double[]{0, 0, -1, 2, 5, 5, 4, 2, 0, 0});
        PRESETS.put("Treble Boost",    new double[]{0, 0, 0, 0, 0, 1, 3, 5, 7, 9});
        PRESETS.put("Podcast",         new double[]{3, 2, 0, 1, 4, 5, 4, 2, 1, 0});
        PRESETS.put("Loudness",        new double[]{7, 5, 1, 0, -1, -1, 0, 2, 5, 7});
        PRESETS.put("Electronic",      new double[]{6, 5, 1, 0, -2, 1, 0, 2, 5, 6});
    }

    private EqualizerPresets() {}

    /** Preset names in display order. */
    public static String[] names() {
        return PRESETS.keySet().toArray(new String[0]);
    }

    /**
     * Gains (dB) for a preset, case-insensitive; unknown names fall back to Flat.
     * The returned array is a fresh copy and always length {@link #BANDS}.
     */
    public static double[] gains(String presetName) {
        if (presetName == null) return new double[BANDS];
        double[] found = PRESETS.get(presetName.strip());
        if (found == null) {
            for (Map.Entry<String, double[]> e : PRESETS.entrySet()) {
                if (e.getKey().equalsIgnoreCase(presetName.strip())) { found = e.getValue(); break; }
            }
        }
        return found == null ? new double[BANDS] : sanitize(found);
    }

    /** True when {@code name} is a known preset (case-insensitive). */
    public static boolean isKnown(String name) {
        if (name == null) return false;
        for (String k : PRESETS.keySet()) if (k.equalsIgnoreCase(name.strip())) return true;
        return false;
    }

    /** Clamp a single gain into the hardware range. */
    public static double clampGain(double dB) {
        if (Double.isNaN(dB)) return 0.0;
        return Math.max(MIN_GAIN, Math.min(MAX_GAIN, dB));
    }

    /** Copy + clamp to exactly {@link #BANDS} values (NaN → 0). */
    public static double[] sanitize(double[] gains) {
        double[] out = new double[BANDS];
        if (gains == null) return out;
        for (int i = 0; i < BANDS; i++) {
            out[i] = i < gains.length ? clampGain(gains[i]) : 0.0;
        }
        return out;
    }

    /** True when every band is 0 dB (equalizer effectively bypassed). */
    public static boolean isFlat(double[] gains) {
        double[] g = sanitize(gains);
        for (double v : g) if (v != 0.0) return false;
        return true;
    }
}
