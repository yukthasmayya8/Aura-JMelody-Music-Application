package aura.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Pure logic behind {@code Library › My Music} import (Item 6): which files
 * may be imported, what they are called, and the honest "Added N, skipped M"
 * summary. No JavaFX here — the view runs this off the FX thread and only
 * uses JavaFX Media afterwards to probe metadata for the files that passed.
 *
 * <p>Contract (from the master prompt): recursive folder import and
 * drag-and-drop, filename fallback when metadata is missing, stable song
 * ids, skip counts with reasons, friendly errors for unsupported files, and
 * removal from the library never deletes the actual file (the file is never
 * touched by anything in this class).
 */
public final class MyMusicImport {

    private MyMusicImport() {}

    /**
     * Extensions JavaFX Media can open as audio on desktop builds. Anything
     * else is skipped with a written reason — never silently ignored, never
     * imported and then failing at play time.
     */
    public static final Set<String> SUPPORTED_EXTENSIONS = Set.of(
            "mp3", "wav", "aac", "m4a", "aiff", "flv", "mp4");

    /** One file's fate in a planned import. */
    public record Decision(Path file, String id, boolean ok, String skipReason) {}

    /** True when the file name ends with a supported audio extension (case-insensitive). */
    public static boolean isSupportedFileName(String fileName) {
        if (fileName == null) return false;
        int dot = fileName.lastIndexOf('.');
        if (dot < 0 || dot == fileName.length() - 1) return false;
        String ext = fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
        return SUPPORTED_EXTENSIONS.contains(ext);
    }

    /**
     * Stable id for a user's file: derived from the file's real path, so the
     * same file imported twice (or re-imported after an app restart) maps to
     * the same song and different files never collide. A "local-" prefix keeps
     * it from ever colliding with catalogue ids.
     */
    public static String stableId(Path file) {
        Path key = file.toAbsolutePath().normalize();
        try {
            key = key.toRealPath(); // resolves symlinks/case so Windows re-imports dedupe
        } catch (IOException ignored) {
            // File may be gone mid-scan; the normalized path is still stable.
        }
        return "local-" + UUID.nameUUIDFromBytes(key.toString().getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Display title when a file carries no readable metadata: the file name
     * without its extension, underscores opened up for readability. This is a
     * fallback, never a guess at the real tag.
     */
    public static String titleFromFileName(String fileName) {
        if (fileName == null || fileName.isBlank()) return "(untitled)";
        String base = fileName;
        int dot = base.lastIndexOf('.');
        if (dot > 0) base = base.substring(0, dot);
        base = base.replace('_', ' ').trim();
        return base.isEmpty() ? "(untitled)" : base;
    }

    /**
     * Every regular file under the given roots (folders recursed, single files
     * taken as-is), in a deterministic sorted order so the same import always
     * reports the same summary. Unsupported files are included on purpose —
     * {@link #plan} counts them as skips with a reason.
     */
    public static List<Path> collectFiles(List<Path> roots) {
        LinkedHashSet<Path> out = new LinkedHashSet<>();
        if (roots == null) return new ArrayList<>();
        for (Path root : roots) {
            if (root == null) continue;
            if (Files.isRegularFile(root)) { out.add(root.toAbsolutePath().normalize()); continue; }
            if (!Files.isDirectory(root)) continue;
            try (Stream<Path> walk = Files.walk(root)) {
                walk.filter(Files::isRegularFile)
                        .forEach(p -> out.add(p.toAbsolutePath().normalize()));
            } catch (IOException | SecurityException ignored) {
                // An unreadable folder contributes nothing; the summary's
                // skip counts still describe everything that was seen.
            }
        }
        List<Path> list = new ArrayList<>(out);
        list.sort((a, b) -> a.toString().compareToIgnoreCase(b.toString()));
        return list;
    }

    /**
     * Decide each collected file's fate: unsupported extension → skipped;
     * already in the library (by stable id) → skipped; the same file twice in
     * one batch → skipped. Everything else is ok with its stable id.
     */
    public static List<Decision> plan(List<Path> files, Set<String> existingIds) {
        List<Decision> out = new ArrayList<>();
        if (files == null) return out;
        Set<String> seen = new LinkedHashSet<>();
        Set<String> existing = existingIds == null ? Set.of() : existingIds;
        for (Path f : files) {
            if (f == null) continue;
            String name = f.getFileName() == null ? "" : f.getFileName().toString();
            if (!isSupportedFileName(name)) {
                out.add(new Decision(f, null, false, "unsupported file type"));
                continue;
            }
            String id = stableId(f);
            if (existing.contains(id)) {
                out.add(new Decision(f, id, false, "already in My Music"));
                continue;
            }
            if (!seen.add(id)) {
                out.add(new Decision(f, id, false, "already added in this import"));
                continue;
            }
            out.add(new Decision(f, id, true, null));
        }
        return out;
    }

    /**
     * The honest summary line: "Added N, skipped M" plus a per-reason
     * breakdown, e.g. {@code Added 3, skipped 1 — 1 unsupported file type}.
     */
    public static String summary(int added, List<Decision> decisions, int probeFailures) {
        int skipped = 0;
        Map<String, Integer> reasons = new LinkedHashMap<>();
        if (decisions != null) {
            for (Decision d : decisions) {
                if (d.ok()) continue;
                skipped++;
                reasons.merge(d.skipReason() == null ? "could not be read" : d.skipReason(), 1, Integer::sum);
            }
        }
        if (probeFailures > 0) {
            skipped += probeFailures;
            reasons.merge("could not be read as audio", probeFailures, Integer::sum);
        }
        StringBuilder sb = new StringBuilder("Added ").append(added)
                .append(", skipped ").append(skipped);
        if (!reasons.isEmpty()) {
            sb.append(" — ");
            boolean first = true;
            for (Map.Entry<String, Integer> e : reasons.entrySet()) {
                if (!first) sb.append(", ");
                sb.append(e.getValue()).append(' ').append(e.getKey());
                first = false;
            }
        }
        return sb.toString();
    }
}
