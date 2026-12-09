package aura.demo;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Generates the standalone-demo tracks as local WAV files (16-bit mono PCM,
 * 22050 Hz) using only the JDK — no bundled/downloaded copyrighted audio, so the
 * demo always works offline and legally. Files are created once in
 * {@code audio/demo/} relative to the working directory and reused afterwards.
 * JavaFX MediaPlayer plays WAV natively, exactly like an MP3 from the library.
 */
public final class DemoAudioGenerator {

    private static final int SAMPLE_RATE = 22050;
    private static final double AMPLITUDE = 0.34;

    private DemoAudioGenerator() {}

    /** One spec: file name + (frequency Hz, beats) melody + seconds per beat. */
    record Spec(String fileName, double secondsPerBeat, List<double[]> notes) {}

    // Note frequencies used below (Hz): C4 261.63, D4 293.66, E4 329.63, F4 349.23,
    // G4 392.00, A4 440.00, B4 493.88, C5 523.25, D5 587.33, E5 659.25, G5 783.99, A3 220.
    static final List<Spec> SPECS = List.of(
            new Spec("midnight-calm.wav", 0.50, seq(261.63, 329.63, 392.00, 523.25, 392.00, 329.63, 293.66, 261.63,
                    349.23, 440.00, 523.25, 659.25, 523.25, 440.00, 392.00, 329.63,
                    261.63, 329.63, 392.00, 523.25, 783.99, 659.25, 587.33, 523.25,
                    440.00, 392.00, 349.23, 329.63, 293.66, 261.63, 220.00, 261.63)),
            new Spec("neon-pulse.wav", 0.24, seq(440.00, 440.00, 659.25, 440.00, 523.25, 523.25, 659.25, 783.99,
                    440.00, 440.00, 659.25, 440.00, 587.33, 523.25, 493.88, 440.00,
                    392.00, 392.00, 587.33, 392.00, 659.25, 783.99, 880.00, 783.99,
                    659.25, 587.33, 523.25, 493.88, 440.00, 440.00, 659.25, 440.00)),
            new Spec("focus-flow.wav", 0.56, seq(220.00, 261.63, 220.00, 329.63, 220.00, 293.66, 261.63, 220.00,
                    220.00, 261.63, 220.00, 329.63, 392.00, 329.63, 293.66, 261.63,
                    220.00, 261.63, 220.00, 329.63, 220.00, 293.66, 261.63, 220.00,
                    196.00, 246.94, 220.00, 261.63, 220.00, 196.00, 220.00, 220.00)),
            new Spec("sunrise-happy.wav", 0.28, seq(523.25, 587.33, 659.25, 783.99, 659.25, 587.33, 523.25, 587.33,
                    659.25, 659.25, 587.33, 523.25, 587.33, 659.25, 783.99, 1046.50,
                    783.99, 659.25, 587.33, 659.25, 523.25, 587.33, 659.25, 587.33,
                    523.25, 440.00, 523.25, 659.25, 587.33, 523.25, 440.00, 523.25))
    );

    private static List<double[]> seq(double... freqs) {
        java.util.List<double[]> out = new java.util.ArrayList<>();
        for (double f : freqs) out.add(new double[]{f, 1.0});
        return out;
    }

    /** Ensures every demo WAV exists (validating size); returns specs' files in order. */
    public static List<Path> generateAll(Path dir) throws IOException {
        Files.createDirectories(dir);
        java.util.List<Path> files = new java.util.ArrayList<>();
        for (Spec spec : SPECS) {
            Path p = dir.resolve(spec.fileName());
            if (!Files.isRegularFile(p) || Files.size(p) <= 44) {
                writeWav(p, spec);
            }
            files.add(p);
        }
        return files;
    }

    static void writeWav(Path path, Spec spec) throws IOException {
        long totalSamplesLong = Math.round(spec.notes().stream()
                .mapToDouble(n -> n[1] * spec.secondsPerBeat).sum() * SAMPLE_RATE);
        int totalSamples = (int) totalSamplesLong;
        byte[] samples = new byte[totalSamples * 2];
        int idx = 0;
        for (double[] note : spec.notes()) {
            int noteSamples = (int) Math.round(note[1] * spec.secondsPerBeat * SAMPLE_RATE);
            double freq = note[0];
            for (int i = 0; i < noteSamples && idx < totalSamples; i++, idx++) {
                double t = (double) i / SAMPLE_RATE;
                double env = Math.min(1.0, Math.min(i / (0.03 * SAMPLE_RATE), (noteSamples - i) / (0.05 * SAMPLE_RATE)));
                double v = AMPLITUDE * env * (Math.sin(2 * Math.PI * freq * t) + 0.35 * Math.sin(4 * Math.PI * freq * t));
                int s = (int) Math.max(-1.0, Math.min(1.0, v)) * Short.MAX_VALUE;
                samples[idx * 2] = (byte) (s & 0xFF);
                samples[idx * 2 + 1] = (byte) ((s >> 8) & 0xFF);
            }
        }
        try (OutputStream out = Files.newOutputStream(path)) {
            writeHeader(out, totalSamples);
            out.write(samples);
        }
    }

    private static void writeHeader(OutputStream out, int totalSamples) throws IOException {
        int dataSize = totalSamples * 2;
        out.write(new byte[]{'R', 'I', 'F', 'F'});
        writeIntLE(out, 36 + dataSize);
        out.write(new byte[]{'W', 'A', 'V', 'E', 'f', 'm', 't', ' '});
        writeIntLE(out, 16);            // fmt chunk size
        writeShortLE(out, 1);           // PCM
        writeShortLE(out, 1);           // mono
        writeIntLE(out, SAMPLE_RATE);
        writeIntLE(out, SAMPLE_RATE * 2); // byte rate
        writeShortLE(out, 2);           // block align
        writeShortLE(out, 16);          // bits per sample
        out.write(new byte[]{'d', 'a', 't', 'a'});
        writeIntLE(out, dataSize);
    }

    private static void writeIntLE(OutputStream out, int v) throws IOException {
        out.write(v & 0xFF); out.write((v >> 8) & 0xFF); out.write((v >> 16) & 0xFF); out.write((v >> 24) & 0xFF);
    }

    private static void writeShortLE(OutputStream out, int v) throws IOException {
        out.write(v & 0xFF); out.write((v >> 8) & 0xFF);
    }
}
