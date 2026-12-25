package aura.activity;

/**
 * How the guide outline is drawn under the trace (pure logic — no JavaFX).
 *
 * <p>Item 8 replaces the old On/Off toggle with a three-state cycle so a
 * lesson can be watched as a solid target, traced against a faint
 * {@link #GHOST} reminder, or attempted with the guide fully {@link #OFF}.
 */
public enum GuideMode {

    /** Dashed accent outline — the tracing target. */
    SOLID,

    /** Faint wash of the same outline — a reminder that stays out of the way. */
    GHOST,

    /** No outline at all — freehand against memory. */
    OFF;

    /** Cycling toggle label shown on the button. */
    public String buttonText() {
        return switch (this) {
            case SOLID -> "Guide: Solid";
            case GHOST -> "Guide: Ghost";
            case OFF -> "Guide: Off";
        };
    }

    /** Next state of the toggle: Solid → Ghost → Off → Solid. */
    public GuideMode next() {
        return switch (this) {
            case SOLID -> GHOST;
            case GHOST -> OFF;
            case OFF -> SOLID;
        };
    }

    /** Whether any outline should be painted at all. */
    public boolean visible() { return this != OFF; }
}
