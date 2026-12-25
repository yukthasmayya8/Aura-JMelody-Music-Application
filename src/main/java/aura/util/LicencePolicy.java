package aura.util;

import aura.model.Song;

import java.util.Locale;

/**
 * Item 7 — the one place that decides whether a track's audio may be copied
 * out of AURA ("Save audio file…"). The rule comes straight from the plan:
 * <b>enabled</b> for public-domain dedications (Public Domain / PD Mark /
 * CC0) and redistribution licences (CC BY, CC BY-SA); <b>disabled with a
 * tooltip explaining why</b> for NC / ND variants and for anything whose
 * licence is missing or unknown. No fake download buttons.
 *
 * <p>The gate reads only {@link Song#getLicenseAttribution()} — never the
 * {@code downloadPermitted} flag (that flag is about network availability,
 * not redistribution rights) and never a guess: if the recorded text does
 * not grant redistribution, the answer is "no", with the recorded licence
 * quoted back to the user.
 */
public final class LicencePolicy {

    /** Result of the gate: {@code reason} is empty when allowed. */
    public record Decision(boolean allowed, String reason) {
        static Decision allow() { return new Decision(true, ""); }
    }

    private LicencePolicy() {}

    /** Gate a song (null-safe: no song → refused with a readable reason). */
    public static Decision forSong(Song song) {
        String licence = song == null ? null : song.getLicenseAttribution();
        if (licence == null || licence.isBlank()) {
            return new Decision(false, "No licence is recorded for this track, so AURA cannot"
                    + " verify that copying its audio out is allowed.");
        }
        String text = licence.toLowerCase(Locale.ROOT);

        // Public-domain dedications: copying is allowed outright.
        if (text.contains("public domain") || text.contains("pd mark") || text.contains("cc0")) {
            return Decision.allow();
        }

        // Creative Commons BY family — "cc-by" and "cc by" are the same family.
        String normalised = text.replace("cc-by", "cc by");
        if (!normalised.contains("cc by")) {
            return new Decision(false, "The recorded licence (“" + licence.strip()
                    + "”) does not grant redistribution, so the audio file cannot be copied out of AURA.");
        }
        // NC / ND anywhere in the licence text kills redistribution
        // (checked as standalone tokens so words like "and" never match).
        if (java.util.regex.Pattern.compile("(?<![a-z0-9])(nc|nd)(?![a-z0-9])").matcher(normalised).find()) {
            return new Decision(false, "The recorded licence (“" + licence.strip()
                    + "”) does not allow redistribution (NC / ND), so the audio file cannot be copied out of AURA.");
        }
        return Decision.allow();
    }

    /** True when the track's audio may be copied to a folder the user picks. */
    public static boolean allowsAudioCopy(Song song) {
        return forSong(song).allowed();
    }

    /** Why the copy is refused ("" when it is allowed) — for tooltips. */
    public static String refusalReason(Song song) {
        return forSong(song).reason();
    }
}
