package aura.theme;

import javafx.scene.paint.Color;

/**
 * One visual atmosphere: gradient stops + accent, a display name, and the
 * human-readable reason this theme was chosen for a song (used in the UI/viva
 * so the mapping is always explainable: "why this colour for this song?").
 */
public final class Theme {

    private final String key;
    private final String displayName;
    private final Color topColor;
    private final Color midColor;
    private final Color bottomColor;
    private final Color accentColor;
    private final String reason;

    public Theme(String key, String displayName, Color top, Color mid, Color bottom, Color accent, String reason) {
        this.key = key;
        this.displayName = displayName;
        this.topColor = top;
        this.midColor = mid;
        this.bottomColor = bottom;
        this.accentColor = accent;
        this.reason = reason == null ? "" : reason;
    }

    /** Same colours/name, new explanation (per-song reason string). */
    public Theme withReason(String newReason) {
        return new Theme(key, displayName, topColor, midColor, bottomColor, accentColor, newReason);
    }

    public String getKey() { return key; }
    public String getDisplayName() { return displayName; }
    public Color getTopColor() { return topColor; }
    public Color getMidColor() { return midColor; }
    public Color getBottomColor() { return bottomColor; }
    public Color getAccentColor() { return accentColor; }
    public String getReason() { return reason; }

    @Override public String toString() { return displayName; }
}
