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
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;

/**
 * Item 7 — Song Card: a shareable PNG with the track's title, artist, mood,
 * <b>your note for the track</b> and its recorded licence. Pure java.awt like
 * {@link FingerprintPoster}: no JavaFX, no playback code, no display needed,
 * so the renderer is fully unit-testable. Every fact drawn on the card comes
 * from the Song itself — nothing is invented, and a missing licence is printed
 * as missing rather than filled in.
 */
public final class SongCard {

    public static final int WIDTH = 1080;
    public static final int HEIGHT = 1080;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMMM yyyy");

    private SongCard() {}

    /**
     * Render the card.
     *
     * @param song the track (null still renders an honest empty card)
     * @param note the user's listening note for this track (may be null)
     * @param date shown in the header (null → today)
     */
    public static BufferedImage render(Song song, String note, LocalDate date) {
        BufferedImage img = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            g.setPaint(new GradientPaint(0, 0, new Color(0x0B1026), 0, HEIGHT, new Color(0x111A3D)));
            g.fillRect(0, 0, WIDTH, HEIGHT);
            g.setColor(new Color(0x141C44));
            g.fillRect(0, HEIGHT / 3, WIDTH, HEIGHT / 3);

            Color accent = new Color(0x22D3EE);
            Color light = new Color(240, 244, 255);
            Color dim = new Color(170, 182, 205);
            int pad = 72;

            // Header: brand + date.
            g.setColor(accent);
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 34));
            g.drawString("AURA — Song Card", pad, 104);
            g.setColor(dim);
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 24));
            String dateText = DATE.format(date == null ? LocalDate.now() : date);
            int dateW = g.getFontMetrics().stringWidth(dateText);
            g.drawString(dateText, WIDTH - pad - dateW, 104);
            g.setColor(new Color(255, 255, 255, 60));
            g.fillRect(pad, 138, WIDTH - 2 * pad, 2);

            // Title + artist.
            String title = song == null || song.getTitle() == null || song.getTitle().isBlank()
                    ? "Untitled" : song.getTitle().trim();
            String artist = song == null || song.getArtist() == null || song.getArtist().isBlank()
                    ? "Unknown artist" : song.getArtist().trim();

            g.setColor(light);
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 58));
            int y = 232;
            for (String line : wrap(g, title, WIDTH - 2 * pad, 2)) {
                g.drawString(line, pad, y);
                y += 70;
            }
            g.setColor(dim);
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 32));
            g.drawString(artist, pad, y + 4);

            // Mood chip (only when the track actually has one — never invented).
            String mood = song == null || song.getMoods() == null || song.getMoods().isEmpty()
                    ? null : song.getMoods().get(0);
            if (mood != null && !mood.isBlank()) {
                g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 26));
                FontMetrics fm = g.getFontMetrics();
                int chipW = fm.stringWidth(mood) + 44;
                g.setColor(accent);
                g.fillRoundRect(pad, y + 40, chipW, 52, 26, 26);
                g.setColor(new Color(11, 16, 38));
                g.drawString(mood, pad + 22, y + 40 + 35);
            }

            // Note panel — the user's own words, or an honest "no note yet".
            int boxTop = 540;
            int boxH = 330;
            g.setColor(new Color(255, 255, 255, 26));
            g.fillRoundRect(pad - 16, boxTop, WIDTH - 2 * pad + 32, boxH, 24, 24);
            g.setColor(accent);
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 22));
            g.drawString("YOUR NOTE", pad + 8, boxTop + 48);
            g.setFont(new Font(Font.SANS_SERIF, Font.ITALIC, 26));
            String body = note == null || note.isBlank() ? null : note.trim();
            if (body == null) {
                g.setColor(dim);
                g.drawString("No note yet for this track.", pad + 8, boxTop + 100);
            } else {
                g.setColor(light);
                int ny = boxTop + 100;
                for (String line : wrap(g, body, WIDTH - 2 * pad - 32, 6)) {
                    g.drawString(line, pad + 8, ny);
                    ny += 38;
                }
            }

            // Footer: recorded licence (or honestly "none recorded") + privacy line.
            g.setColor(new Color(255, 255, 255, 60));
            g.fillRect(pad, 928, WIDTH - 2 * pad, 2);
            g.setColor(dim);
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 21));
            String licence = song == null || song.getLicenseAttribution() == null
                    || song.getLicenseAttribution().isBlank()
                    ? "No licence recorded for this track."
                    : trimTo(song.getLicenseAttribution(), 130);
            g.drawString(licence, pad, 972);
            g.setColor(new Color(255, 255, 255, 150));
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 21));
            g.drawString("Generated locally by AURA — nothing leaves your device", pad, 1016);
        } finally {
            g.dispose();
        }
        return img;
    }

    /** Render and write the card as a PNG to {@code target} (parents created). */
    public static Path save(Song song, String note, Path target) throws IOException {
        BufferedImage img = render(song, note, null);
        Path parent = target.getParent();
        if (parent != null) Files.createDirectories(parent);
        ImageIO.write(img, "png", target.toFile());
        return target;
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
