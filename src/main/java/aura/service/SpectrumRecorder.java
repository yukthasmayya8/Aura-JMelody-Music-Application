package aura.service;

import java.util.ArrayList;
import java.util.List;

/**
 * Records spectrum snapshots while a track plays so Song Fingerprint can draw
 * a unique poster from the audio that was actually heard (pure logic — no
 * JavaFX).
 *
 * <p>The recorder keeps at most {@link #MAX_COLUMNS} columns; when it fills
 * up it halves itself (every other column is kept) so the whole track stays
 * represented instead of only the last seconds.
 */
public final class SpectrumRecorder {

    /** Maximum columns kept (poster width budget). */
    public static final int MAX_COLUMNS = 96;

    /** Below this many columns a recording is too thin to fingerprint. */
    public static final int MIN_COLUMNS = 8;

    private final List<float[]> columns = new ArrayList<>();
    private String songId;

    /** Start a fresh recording for a track (null/blank clears everything). */
    public synchronized void startSong(String songId) {
        columns.clear();
        this.songId = songId == null || songId.isBlank() ? null : songId;
    }

    /** Append one spectrum snapshot (defensive copy, NaNs flattened to 0). */
    public synchronized void accept(float[] magnitudes) {
        if (magnitudes == null || magnitudes.length == 0) return;
        float[] copy = new float[magnitudes.length];
        for (int i = 0; i < magnitudes.length; i++) {
            float v = magnitudes[i];
            copy[i] = Float.isNaN(v) || Float.isInfinite(v) ? 0f : v;
        }
        if (columns.size() >= MAX_COLUMNS) halve();
        columns.add(copy);
    }

    private void halve() {
        List<float[]> half = new ArrayList<>(columns.size() / 2 + 1);
        for (int i = 0; i < columns.size(); i += 2) half.add(columns.get(i));
        columns.clear();
        columns.addAll(half);
    }

    public synchronized int size() { return columns.size(); }

    public synchronized boolean isEmpty() { return columns.isEmpty(); }

    public synchronized String getSongId() { return songId; }

    /** True when there is enough signal to render a fingerprint poster. */
    public synchronized boolean isRenderable() { return columns.size() >= MIN_COLUMNS; }

    /** Snapshot copy of the recorded columns (each column is a fresh copy). */
    public synchronized float[][] columns() {
        float[][] out = new float[columns.size()][];
        for (int i = 0; i < columns.size(); i++) out[i] = columns.get(i).clone();
        return out;
    }
}
