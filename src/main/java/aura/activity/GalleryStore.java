package aura.activity;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Saves Sketch Studio artwork as PNGs under {@code data/gallery/} and lists
 * them for the My Artwork page (pure java.awt/ImageIO — no JavaFX).
 * Filenames are sanitised and stamped so saves never collide or escape the
 * gallery directory.
 */
public final class GalleryStore {

    private final Path dir;

    public GalleryStore(Path dataDir) {
        this.dir = dataDir.resolve("gallery");
    }

    public GalleryStore() { this(Path.of("data")); }

    public Path getDir() { return dir; }

    /**
     * {@code <sanitised-title>-<epochMillis>.png}. Blank titles become
     * "sketch"; anything outside [A-Za-z0-9._-] becomes '_'.
     */
    public static String fileNameFor(String title, long epochMillis) {
        String base = title == null ? "" : title.strip();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < base.length(); i++) {
            char c = base.charAt(i);
            boolean ok = (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')
                    || (c >= '0' && c <= '9') || c == '.' || c == '_' || c == '-';
            sb.append(ok ? c : '_');
        }
        String safe = sb.toString().replaceAll("_+", "_");
        while (safe.startsWith(".")) safe = safe.substring(1);
        if (safe.isBlank() || safe.chars().allMatch(ch -> ch == '_')) safe = "sketch";
        if (safe.length() > 50) safe = safe.substring(0, 50);
        return safe + "-" + epochMillis + ".png";
    }

    /** Write the image into the gallery; returns the created file. */
    public Path save(BufferedImage image, String title) throws IOException {
        if (image == null) throw new IOException("Nothing to save — the canvas is empty.");
        Files.createDirectories(dir);
        Path target = dir.resolve(fileNameFor(title, System.currentTimeMillis()));
        if (!ImageIO.write(image, "png", target.toFile())) {
            throw new IOException("No PNG writer available.");
        }
        return target;
    }

    /** Gallery PNGs, newest first (by file name timestamp / last modified). */
    public List<Path> list() {
        if (!Files.isDirectory(dir)) return List.of();
        try (Stream<Path> s = Files.list(dir)) {
            List<Path> out = new ArrayList<>();
            s.filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".png"))
                    .filter(p -> {
                        try { return Files.isRegularFile(p) && Files.size(p) > 0; }
                        catch (IOException e) { return false; }
                    })
                    .forEach(out::add);
            out.sort(Comparator.comparing((Path p) -> p.getFileName().toString()).reversed());
            return out;
        } catch (IOException e) {
            return List.of();
        }
    }

    /**
     * Delete a gallery file. Refuses anything outside the gallery directory
     * (path-traversal guard); returns false when the file was not deletable.
     */
    public boolean delete(Path file) {
        if (file == null) return false;
        try {
            Path normalized = file.toAbsolutePath().normalize();
            Path gallery = dir.toAbsolutePath().normalize();
            if (!normalized.startsWith(gallery)) return false;
            return Files.deleteIfExists(normalized);
        } catch (IOException e) {
            return false;
        }
    }
}
