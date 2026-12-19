package aura.activity;

import aura.model.Song;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Song Fingerprint poster (Phase 4) — a shareable PNG built from the spectrum
 * snapshots that were actually recorded while the track played, plus its
 * title, mood and date. Pure java.awt: no JavaFX, no playback code.
 *
 * <p>Palette comes in as four ARGB ints (top, mid, bottom, accent) so the same
 * renderer can theme itself to the active mood without a JavaFX dependency.
 */
public final class FingerprintPoster {

    public static final int WIDTH = 900;
    public static final int HEIGHT = 1200;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMMM yyyy");

    private FingerprintPoster() {}

    /**
     * Render the poster.
     *
     * @param moodLabel display name of the active mood (may be blank)
     * @param columns   recorded spectrum columns (null/empty still renders)
     * @param palette   {top, mid, bottom, accent} ARGB colours
     */
    public static BufferedImage render(Song song, String moodLabel, LocalDate date,
                                       float[][] columns, int[] palette) {
        int[] pal = palette == null || palette.length < 4
                ? new int[]{0xFF0B1026, 0xFF111a3d, 0xFF0B1026, 0xFF22D3EE}
                : palette;

        BufferedImage img = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            // Background gradient from the mood palette.
            g.setPaint(new GradientPaint(0, 0, new Color(pal[0], true),
                    0, HEIGHT, new Color(pal[2], true)));
            g.fillRect(0, 0, WIDTH, HEIGHT);
            // Mid wash so the mood colour reads at a glance.
            g.setColor(new Color(pal[1], true));
            g.fillRect(0, HEIGHT / 3, WIDTH, HEIGHT / 3);

            Color accent = new Color(pal[3], true);
            Color light = new Color(240, 244, 255);
            Color dim = new Color(170, 182, 205);

            int pad = 72;

            // Header: brand + date.
            g.setColor(accent);
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 34));
            g.drawString("AURA", pad, 108);
            g.setColor(dim);
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 26));
            String dateText = DATE.format(date == null ? LocalDate.now() : date);
            int dateW = g.getFontMetrics().stringWidth(dateText);
            g.drawString(dateText, WIDTH - pad - dateW, 108);

            g.setColor(new Color(255, 255, 255, 60));
            g.fillRect(pad, 146, WIDTH - 2 * pad, 2);

            // Title (wrapped) + artist.
            String title = song == null || song.getTitle() == null || song.getTitle().isBlank()
                    ? "Untitled" : song.getTitle().trim();
            String artist = song == null || song.getArtist() == null || song.getArtist().isBlank()
                    ? "Unknown artist" : song.getArtist().trim();

            g.setColor(light);
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 64));
            List<String> lines = wrap(g, title, WIDTH - 2 * pad, 2);
            int y = 268;
            for (String line : lines) {
                g.drawString(line, pad, y);
                y += 76;
            }
            g.setColor(dim);
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 34));
            g.drawString(artist, pad, y + 6);

            // Mood chip + fingerprint label.
            String mood = moodLabel == null || moodLabel.isBlank() ? "AURA" : moodLabel.trim();
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 28));
            FontMetrics fm = g.getFontMetrics();
            int chipW = fm.stringWidth(mood) + 44;
            g.setColor(new Color(pal[3], true));
            g.fillRoundRect(pad, y + 44, chipW, 54, 27, 27);
            g.setColor(new Color(11, 16, 38));
            g.drawString(mood, pad + 22, y + 44 + 37);

            // ---- The fingerprint itself ------------------------------------
            int bandTop = 640;
            int bandHeight = 380;
            int bandBottom = bandTop + bandHeight;
            g.setColor(new Color(255, 255, 255, 26));
            g.fillRoundRect(pad - 16, bandTop - 40, WIDTH - 2 * pad + 32, bandHeight + 96, 24, 24);

            if (columns != null && columns.length > 0) {
                double max = 0.01;
                for (float[] col : columns) {
                    for (float v : col) max = Math.max(max, v);
                }
                int n = columns.length;
                double step = (WIDTH - 2 * pad) / (double) n;
                double barW = Math.max(2, step * 0.72);
                for (int i = 0; i < n; i++) {
                    float[] col = columns[i];
                    if (col == null || col.length == 0) continue;
                    double value = 0;
                    for (float v : col) value += v;
                    value /= col.length;
                    double frac = Math.max(0.04, Math.min(1, value / max));
                    int h = (int) Math.round(frac * bandHeight);
                    int x = (int) Math.round(pad + i * step);
                    int alpha = (int) (110 + 145 * frac);
                    g.setColor(new Color(pal[3] >>> 16 & 0xFF, pal[3] >>> 8 & 0xFF, pal[3] & 0xFF,
                            Math.min(255, alpha)));
                    g.fillRoundRect(x, bandBottom - h, (int) barW, h, 4, 4);
                    // Mirrored ghost above the baseline for a waveform feel.
                    g.setColor(new Color(255, 255, 255, (int) (30 + 60 * frac)));
                    g.fillRoundRect(x, bandBottom + 14, (int) barW, Math.max(3, h / 5), 3, 3);
                }
            } else {
                g.setColor(dim);
                g.setFont(new Font(Font.SANS_SERIF, Font.ITALIC, 28));
                String none = "No spectrum recorded for this track";
                g.drawString(none, pad + (WIDTH - 2 * pad - g.getFontMetrics().stringWidth(none)) / 2,
                        bandTop + bandHeight / 2);
            }
            g.setColor(dim);
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 24));
            String caption = "Song Fingerprint — spectrum captured while this track played";
            g.drawString(caption, pad, bandBottom + 86);

            // Footer: attribution + privacy note.
            g.setColor(new Color(255, 255, 255, 60));
            g.fillRect(pad, HEIGHT - 172, WIDTH - 2 * pad, 2);
            g.setColor(dim);
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 22));
            String licence = song == null || song.getLicenseAttribution() == null
                    || song.getLicenseAttribution().isBlank()
                    ? "Open-licensed audio · see AURA's About for details"
                    : trimTo(song.getLicenseAttribution(), 120);
            g.drawString(licence, pad, HEIGHT - 124);
            g.setColor(new Color(255, 255, 255, 140));
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 22));
            g.drawString("Generated locally by AURA — nothing leaves your device", pad, HEIGHT - 84);
        } finally {
            g.dispose();
        }
        return img;
    }

    /** Render and store the poster in the gallery; returns the file written. */
    public static Path save(Song song, String moodLabel, LocalDate date, float[][] columns,
                            int[] palette, GalleryStore store) throws IOException {
        BufferedImage img = render(song, moodLabel, date, columns, palette);
        String title = (song == null || song.getTitle() == null || song.getTitle().isBlank()
                ? "fingerprint" : song.getTitle()) + "-fingerprint";
        return store.save(img, title);
    }

    // ------------------------------------------------------------- helpers

    private static List<String> wrap(Graphics2D g, String text, int maxWidth, int maxLines) {
        FontMetrics fm = g.getFontMetrics();
        List<String> out = new ArrayList<>();
        String[] words = text.split("\\s+");
        StringBuilder line = new StringBuilder();
        for (String word : words) {
            String candidate = line.isEmpty() ? word : line + " " + word;
            if (fm.stringWidth(candidate) > maxWidth && !line.isEmpty()) {
                out.add(line.toString());
                line = new StringBuilder(word);
                if (out.size() == maxLines - 1) break;
            } else {
                line = new StringBuilder(candidate);
            }
        }
        if (out.size() < maxLines && !line.isEmpty()) {
            String rest = line.toString();
            while (fm.stringWidth(rest) > maxWidth && rest.length() > 1) {
                rest = rest.substring(0, rest.length() - 1);
            }
            out.add(rest + (rest.length() < line.length() ? "…" : ""));
        }
        return out.isEmpty() ? List.of(text) : out;
    }

    private static String trimTo(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }
}
