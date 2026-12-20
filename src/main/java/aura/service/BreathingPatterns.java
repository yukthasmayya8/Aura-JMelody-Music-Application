package aura.service;

import java.util.List;

/**
 * Breathing patterns (pure logic) for Relax's Breathing Volume (Item 2):
 * 4-4, box (4-4-4-4) and 4-7-8. A pattern is a cycle of timed phases; the
 * same maths drives the on-screen circle and the gentle volume swell, so the
 * music literally guides the breath. No JavaFX, no playback — unit-testable.
 */
public final class BreathingPatterns {

    /** One timed phase of a cycle, e.g. "Inhale" for 4 seconds. */
    public record Phase(String name, double seconds) {
        public Phase {
            if (seconds <= 0) throw new IllegalArgumentException("phase must be > 0s");
        }
    }

    /** A repeating cycle of phases (8s for 4-4, 16s for box, 19s for 4-7-8). */
    public record Pattern(String key, String label, List<Phase> phases) {
        public Pattern {
            if (phases == null || phases.isEmpty()) {
                throw new IllegalArgumentException("a pattern needs at least one phase");
            }
            phases = List.copyOf(phases);
        }

        /** Length of one full cycle in seconds. */
        public double cycleSeconds() {
            double total = 0;
            for (Phase p : phases) total += p.seconds();
            return total;
        }
    }

    /** 4 seconds in, 4 seconds out. */
    public static Pattern fourFour() {
        return new Pattern("4-4", "4-4 (in 4, out 4)", List.of(
                new Phase("Inhale", 4), new Phase("Exhale", 4)));
    }

    /** Box breathing: in 4, hold 4, out 4, hold 4. */
    public static Pattern box() {
        return new Pattern("box", "Box (4-4-4-4)", List.of(
                new Phase("Inhale", 4), new Phase("Hold", 4),
                new Phase("Exhale", 4), new Phase("Hold", 4)));
    }

    /** 4-7-8: in 4, hold 7, out 8 (a long exhale to wind down). */
    public static Pattern fourSevenEight() {
        return new Pattern("4-7-8", "4-7-8 (in 4, hold 7, out 8)", List.of(
                new Phase("Inhale", 4), new Phase("Hold", 7), new Phase("Exhale", 8)));
    }

    /** Every pattern, in the order the UI offers them. */
    public static List<Pattern> all() {
        return List.of(fourFour(), box(), fourSevenEight());
    }

    /** Look a pattern up by key; unknown keys fall back to 4-4 (never throws). */
    public static Pattern byKey(String key) {
        for (Pattern p : all()) {
            if (p.key().equalsIgnoreCase(String.valueOf(key))) return p;
        }
        return fourFour();
    }

    /** Which phase is active at {@code elapsedSec} into the cycle (loops). */
    public static Phase phaseAt(Pattern pattern, double elapsedSec) {
        double t = cycleMod(pattern, elapsedSec);
        for (Phase p : pattern.phases()) {
            if (t < p.seconds()) return p;
            t -= p.seconds();
        }
        return pattern.phases().get(pattern.phases().size() - 1); // exact end → last phase
    }

    /** 0.0 → 1.0 progress through the active phase (clamped, never negative). */
    public static double phaseProgress(Pattern pattern, double elapsedSec) {
        double t = cycleMod(pattern, elapsedSec);
        for (Phase p : pattern.phases()) {
            if (t < p.seconds()) return t / p.seconds();
            t -= p.seconds();
        }
        return 1.0;
    }

    /**
     * Volume multiplier for the breath: ramps up through the inhale, stays at
     * 1.0 through a hold that follows an inhale, ramps down through the exhale,
     * and stays at {@code minScale} through a hold that follows an exhale.
     * The result is always within [{@code minScale}, 1.0].
     */
    public static double volumeScale(Pattern pattern, double elapsedSec, double minScale) {
        double min = Math.max(0.0, Math.min(1.0, minScale));
        double t = cycleMod(pattern, elapsedSec);
        List<Phase> phases = pattern.phases();
        int index = 0;
        Phase active = phases.get(0);
        for (int i = 0; i < phases.size(); i++) {
            Phase p = phases.get(i);
            if (t < p.seconds()) { active = p; index = i; break; }
            t -= p.seconds();
            index = i;
        }
        double progress = Math.max(0.0, Math.min(1.0, t / active.seconds()));
        return switch (active.name()) {
            case "Inhale" -> min + (1.0 - min) * progress;
            case "Exhale" -> 1.0 - (1.0 - min) * progress;
            default -> { // Hold: after an inhale the lungs are full (1.0), after an exhale they are empty (min).
                Phase previous = phases.get((index - 1 + phases.size()) % phases.size());
                yield "Inhale".equals(previous.name()) ? 1.0 : min;
            }
        };
    }

    /** Elapsed time folded into one cycle; negative time is treated as 0. */
    private static double cycleMod(Pattern pattern, double elapsedSec) {
        double cycle = pattern.cycleSeconds();
        if (cycle <= 0) return 0;
        double t = Double.isNaN(elapsedSec) || elapsedSec < 0 ? 0 : elapsedSec;
        return t % cycle;
    }

    private BreathingPatterns() {}
}
