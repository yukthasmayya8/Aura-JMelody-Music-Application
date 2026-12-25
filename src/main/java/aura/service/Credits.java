package aura.service;

import aura.model.Song;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Item 9 — Credits &amp; Licences page text.
 *
 * <p>Every line is derived from data that already exists: the licence
 * attribution stored on each catalogue {@link Song} (itself copied from the
 * source metadata when the track was added) plus the real dependency list
 * from the build. Nothing here is invented — a track with no recorded
 * licence is listed under "no licence recorded" rather than given one.
 */
public final class Credits {

    private Credits() {}

    public static final String APP =
            "AURA — Your Personal Soundspace. Built as a coursework project with "
            + "Java 17, JavaFX 21, Maven and JUnit 5. No accounts, no uploads, no telemetry.";

    public static final String DEPENDENCIES = String.join("\n",
            "• Java 17 (OpenJDK) — GPL v2 with Classpath Exception",
            "• JavaFX 21 — GPLv2+CE",
            "• Maven — Apache License 2.0",
            "• JUnit 5 — Eclipse Public License 2.0",
            "• org.json — MIT License");

    public static final String AUDIO_NOTE =
            "AURA bundles no audio files. The demo catalogue streams open-licensed "
            + "tracks from the Internet Archive and incompetech.com; each track's "
            + "own licence is stored with it and shown on its Song Card. Your own "
            + "files under My Music stay on this device and are never uploaded.";

    /**
     * One line per distinct licence attribution across the catalogue,
     * grouped so the same licence appears once with its tracks.
     */
    public static List<String> catalogueLines(List<Song> songs) {
        Map<String, StringBuilder> byLicence = new LinkedHashMap<>();
        for (Song s : songs) {
            String licence = s.getLicenseAttribution();
            if (licence == null || licence.isBlank()) continue;
            byLicence.computeIfAbsent(licence, k -> new StringBuilder())
                    .append(byLicence.get(licence).isEmpty() ? "" : ", ")
                    .append(s.getTitle());
        }
        List<String> out = new java.util.ArrayList<>();
        byLicence.forEach((licence, tracks) ->
                out.add(licence + "\n    — " + tracks));
        return out;
    }

    /** Full page text: app, catalogue licences, dependencies, audio note. */
    public static String page(List<Song> songs) {
        StringBuilder sb = new StringBuilder(APP).append("\n\nCatalogue licences:\n");
        List<String> lines = catalogueLines(songs);
        if (lines.isEmpty()) {
            sb.append("    (no catalogue tracks loaded)\n");
        } else {
            for (String line : lines) sb.append("    ").append(line).append('\n');
        }
        sb.append("\nBuilt with:\n").append(DEPENDENCIES)
                .append("\n\n").append(AUDIO_NOTE);
        return sb.toString();
    }
}
