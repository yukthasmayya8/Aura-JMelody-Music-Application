package aura.activity;

/**
 * Trace difficulty for Draw Along 2.0 (pure logic — no JavaFX): how wide the
 * scoring band is and which guide mode a fresh attempt starts in.
 *
 * <p>The tolerance feeds {@link StrokeScorer} directly, so a hard trace is
 * honestly harder to score well — the number on the button is the number the
 * scorer uses. Nothing here changes the music or the guide geometry.
 */
public enum Difficulty {

    /** Forgiving band, starts on the faint ghost guide. */
    EASY("Easy", 18, GuideMode.GHOST),

    /** The original Item-2 behaviour: standard band, solid guide. */
    NORMAL("Normal", 12, GuideMode.SOLID),

    /** Tight band, guide off from the start. */
    HARD("Hard", 7, GuideMode.OFF);

    private final String label;
    private final double tolerancePx;
    private final GuideMode initialMode;

    Difficulty(String label, double tolerancePx, GuideMode initialMode) {
        this.label = label;
        this.tolerancePx = tolerancePx;
        this.initialMode = initialMode;
    }

    /** Button / score-label name. */
    public String label() { return label; }

    /** Scoring band in pixels — passed to StrokeScorer unchanged. */
    public double tolerancePx() { return tolerancePx; }

    /** Guide mode this difficulty starts a fresh attempt in. */
    public GuideMode initialMode() { return initialMode; }

    /** Honest one-liner for the row, e.g. "Wide ±18 px band · ghost guide". */
    public String hint() {
        String band = (tolerancePx() == Math.rint(tolerancePx())
                ? String.format("±%.0f px", tolerancePx())
                : String.format("±%.1f px", tolerancePx()));
        String guide = switch (initialMode()) {
            case GHOST -> "ghost guide";
            case SOLID -> "solid guide";
            case OFF -> "guide off";
        };
        String width = tolerancePx >= 15 ? "Wide" : tolerancePx <= 8 ? "Tight" : "Standard";
        return width + " " + band + " band · " + guide;
    }
}
