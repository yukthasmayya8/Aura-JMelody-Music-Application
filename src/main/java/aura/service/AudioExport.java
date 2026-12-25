package aura.service;

import aura.model.Song;
import aura.util.LicencePolicy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Item 7 — "Save audio file…": copies one track's audio to a folder the
 * user chose, <b>only</b> when {@link LicencePolicy} allows it. The gate is
 * checked here as well as in the UI, so no code path can copy audio that
 * the licence does not permit. Existing files are never overwritten — a
 * " (1)", " (2)" … suffix is added instead.
 */
public final class AudioExport {

    private AudioExport() {}

    /**
     * Copy {@code sourceFile} into {@code targetDir} under the file's own
     * name, returning the path actually written.
     *
     * @throws IOException when the licence refuses (reason quoted), the
     *                     source file is missing/empty, or the copy failed —
     *                     nothing is written on refusal
     */
    public static Path copyOut(Song song, Path sourceFile, Path targetDir) throws IOException {
        LicencePolicy.Decision decision = LicencePolicy.forSong(song);
        if (!decision.allowed()) throw new IOException(decision.reason());
        if (sourceFile == null || !Files.isRegularFile(sourceFile) || Files.size(sourceFile) == 0) {
            throw new IOException("The audio file is not on this device yet — play the track once"
                    + " so AURA can cache it, then try again.");
        }
        Files.createDirectories(targetDir);
        String name = sourceFile.getFileName().toString();
        Path target = targetDir.resolve(name);
        for (int i = 1; Files.exists(target); i++) {
            target = targetDir.resolve(suffixBeforeExtension(name, " (" + i + ")"));
        }
        // No REPLACE_EXISTING: the loop above guarantees the name is free.
        Files.copy(sourceFile, target, StandardCopyOption.COPY_ATTRIBUTES);
        return target;
    }

    private static String suffixBeforeExtension(String name, String suffix) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) + suffix + name.substring(dot) : name + suffix;
    }
}
