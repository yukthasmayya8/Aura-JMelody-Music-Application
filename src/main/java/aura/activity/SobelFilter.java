package aura.activity;

/**
 * Sobel edge detection on ARGB pixels (pure java — no JavaFX, headless safe).
 *
 * <p>Draw Along uses it to turn the user's canvas into a thin edge map: the
 * guide is compared against the <i>outline</i> of what was actually drawn, so
 * a thick or thin brush scores the same as long as the trace follows the
 * guide. The signal combines luminance with alpha, which makes strokes on the
 * transparent canvas detectable regardless of their colour (even a white pen).
 */
public final class SobelFilter {

    /** Magnitude a clean step must produce to count as an edge. */
    public static final float EDGE_THRESHOLD = 30f;

    private SobelFilter() {}

    /**
     * Sobel gradient magnitude for every pixel (border pixels stay 0).
     * Values are normalised by the kernel sum so a perfect step of height
     * {@code d} reports {@code d}.
     */
    public static float[] magnitudes(int[] argb, int w, int h) {
        if (argb == null || w <= 0 || h <= 0 || argb.length < w * h) {
            throw new IllegalArgumentException("pixel buffer does not match w*h");
        }
        float[] signal = new float[w * h];
        for (int i = 0; i < w * h; i++) {
            int p = argb[i];
            int a = (p >>> 24) & 0xFF;
            int r = (p >> 16) & 0xFF;
            int g = (p >> 8) & 0xFF;
            int b = p & 0xFF;
            float lum = 0.299f * r + 0.587f * g + 0.114f * b;
            // Transparent => 0; opaque black => 127.5; opaque white => 255.
            signal[i] = (a / 255f) * (lum + 255f) * 0.5f;
        }
        float[] out = new float[w * h];
        for (int y = 1; y < h - 1; y++) {
            for (int x = 1; x < w - 1; x++) {
                int i = y * w + x;
                float tl = signal[i - w - 1], tc = signal[i - w], tr = signal[i - w + 1];
                float ml = signal[i - 1],                         mr = signal[i + 1];
                float bl = signal[i + w - 1], bc = signal[i + w], br = signal[i + w + 1];
                float gx = (tr + 2 * mr + br) - (tl + 2 * ml + bl);
                float gy = (bl + 2 * bc + br) - (tl + 2 * tc + tr);
                out[i] = (float) Math.hypot(gx, gy) / 4f;
            }
        }
        return out;
    }

    /** Binary edge map: magnitude ≥ {@link #EDGE_THRESHOLD}. */
    public static boolean[] edges(int[] argb, int w, int h) {
        return edges(magnitudes(argb, w, h), EDGE_THRESHOLD);
    }

    /** Binary edge map from pre-computed magnitudes. */
    public static boolean[] edges(float[] magnitudes, float threshold) {
        boolean[] out = new boolean[magnitudes.length];
        for (int i = 0; i < magnitudes.length; i++) {
            out[i] = magnitudes[i] >= threshold;
        }
        return out;
    }

    /** Number of true pixels in a mask. */
    public static int count(boolean[] mask) {
        int n = 0;
        for (boolean b : mask) if (b) n++;
        return n;
    }
}
