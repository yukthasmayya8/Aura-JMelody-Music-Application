package aura.service;

import java.util.List;
import java.util.Locale;

/**
 * Item 4 — Ambient scenes: the six Canvas scenes offered by Relax › Scenes
 * and the fullscreen Visual Mode, expressed as pure logic (no JavaFX) so the
 * registry, the reduce-motion policy and the particle drift are all testable.
 *
 * <p>Every scene is decoration only. The hints describe what is drawn on
 * screen, never what it does for you — the same no-health-claims honesty
 * rule as {@link SessionPlanner}. Scenes never touch playback or volume.
 */
public final class AmbientScenes {

    private AmbientScenes() { }

    /** One ambient scene: palette + motion parameters for the Canvas renderer. */
    public record Scene(String id, String name, String hint, List<String> palette,
                        int particles, double speed, long seed) { }

    /** The six scenes, in picker order. */
    public static final List<Scene> ALL = List.of(
            new Scene("aurora", "Aurora Drift",
                    "Slow ribbons of light drift across a night sky.",
                    List.of("#120d22", "#a78bfa", "#34d399", "#818cf8"), 5, 0.30, 1101L),
            new Scene("rain", "Rain on Glass",
                    "Streaks fall steadily down the pane.",
                    List.of("#120d22", "#38bdf8", "#7dd3fc", "#e0f2fe"), 90, 1.60, 2202L),
            new Scene("ocean", "Ocean Swell",
                    "Layered waves roll and settle.",
                    List.of("#120d22", "#0ea5e9", "#a78bfa", "#a5f3fc"), 4, 0.55, 3303L),
            new Scene("stars", "Starfield",
                    "Quiet stars twinkle and drift.",
                    List.of("#120d22", "#e2e8f0", "#c7d2fe", "#f8fafc"), 120, 0.20, 4404L),
            new Scene("embers", "Ember Drift",
                    "Warm motes rise and sway.",
                    List.of("#120d22", "#f59e0b", "#fbbf24", "#fde68a"), 60, 0.80, 5505L),
            new Scene("mist", "Morning Mist",
                    "Soft grey clouds slide past each other.",
                    List.of("#120d22", "#64748b", "#94a3b8", "#cbd5e1"), 12, 0.15, 6606L));

    /** The six scenes in picker order. */
    public static List<Scene> all() {
        return ALL;
    }

    /** The scene with this id; unknown/null falls back to the first scene. */
    public static Scene byId(String id) {
        String key = id == null ? "" : id.strip().toLowerCase(Locale.ROOT);
        for (Scene s : ALL) {
            if (s.id().equals(key)) return s;
        }
        return ALL.get(0);
    }

    /** Picker index of a scene id (unknown → 0). */
    public static int index(String id) {
        return ALL.indexOf(byId(id));
    }

    /** The next scene id in picker order (wraps around to the first). */
    public static String nextId(String id) {
        return ALL.get((index(id) + 1) % ALL.size()).id();
    }

    /**
     * Reduce motion (Settings › Accessibility): the scene draws one still
     * frame instead of animating — same palette, same composition, no
     * movement. Decorative motion is exactly what that setting exists for.
     */
    public static boolean animate(boolean reduceMotion) {
        return !reduceMotion;
    }

    /**
     * Horizontal position of particle {@code i} at time {@code t} seconds,
     * wrapped into [0,1). Deterministic: the same scene + index + time always
     * returns the same value; a bounded sine gives each particle a sway.
     */
    public static double xAt(Scene s, int i, double t) {
        double base = unit(mix(s.seed(), i * 2L));
        double sway = Math.sin(t * s.speed() + i) * 0.04;
        return unit(base + sway);
    }

    /**
     * Vertical position of particle {@code i} at time {@code t} seconds,
     * wrapped into [0,1). Linear in time (speed > 0), so the drift is real
     * and provably moves: two different times never return the same value.
     */
    public static double yAt(Scene s, int i, double t) {
        double base = unit(mix(s.seed(), i * 2L + 1));
        return unit(base + t * s.speed() * 0.02);
    }

    /** Deterministic [0,1) from a seed and an index (SplitMix-style mix). */
    private static double mix(long seed, long i) {
        long h = seed ^ (i * 0x9E3779B97F4A7C15L);
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        h = h ^ (h >>> 31);
        return (h >>> 11) * 0x1.0p-53; // top 53 bits → [0,1)
    }

    /** Wrap into [0,1). */
    private static double unit(double v) {
        double f = v - Math.floor(v);
        return f < 0 ? f + 1 : f;
    }
}

