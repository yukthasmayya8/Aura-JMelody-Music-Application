package aura.service;

/**
 * Item 3 — the About text shown at the bottom of Settings. One place, so the
 * disclaimer cannot drift between screens, and the honesty rules are
 * unit-tested: it must say plainly what AURA is not, and it must never make
 * a health, therapeutic or efficacy claim.
 */
public final class AboutText {

    private AboutText() { }

    public static final String VERSION = "AURA 1.0 · Companion Edition";

    public static final String ABOUT =
            "AURA is a local music player built with Java 17 and JavaFX. Your music, "
            + "notes, tasks, pins and settings stay in the data/ folder on this device — "
            + "no accounts, no uploads, no telemetry.";

    public static final String DISCLAIMER =
            "AURA is a music player with simple focus, breathing and sleep timers. It is "
            + "not a medical, health or wellness device, it makes no health or therapeutic "
            + "claims, and nothing in it is medical advice. Session minutes are timers you "
            + "start and stop yourself — they count real time, nothing more. If you feel "
            + "unwell, talk to a professional, not to AURA.";
}
