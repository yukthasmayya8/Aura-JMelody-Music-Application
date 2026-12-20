package aura.service;

import java.util.List;
import java.util.Locale;

/**
 * Item 3 — Sessions: the mood check-in → session presets on Home, and the
 * honest summary line a finished focus session leaves behind.
 *
 * <p>Pure logic, no JavaFX: every preset is a real block split the ONE
 * {@link FocusTimer} can run (study/break minutes), and every reason
 * describes what the preset <em>does</em> inside AURA — never what it does
 * for your body or mind. No health claims, ever; the same honesty rules
 * apply to {@link #summaryLine}, which can only repeat numbers the timer
 * and the local stores actually measured.
 */
public final class SessionPlanner {

    private SessionPlanner() { }

    /** One session preset: a real study/break split with an honest reason. */
    public record Preset(String id, String label, int studyMin, int breakMin, String reason) { }

    /** Display labels of the mood check-in chips, in order. */
    public static final List<String> MOODS = List.of("Focused", "Calm", "Restless", "Tired");

    /**
     * Presets for a mood (case-insensitive; unknown/null falls back to the
     * Focused set so a check-in choice can never dead-end into nothing).
     * Never empty, ids unique across all moods, minutes ≥ 1.
     */
    public static List<Preset> presets(String mood) {
        String key = mood == null ? "" : mood.strip().toLowerCase(Locale.ROOT);
        return switch (key) {
            case "calm" -> List.of(
                    new Preset("calm-steady", "Steady", 25, 5,
                            "Study, short break, repeat — the same split every cycle until you stop it."),
                    new Preset("calm-gentle", "Gentle Start", 15, 3,
                            "Short, light blocks — stop any time; the summary counts what you actually did."));
            case "restless" -> List.of(
                    new Preset("restless-sprint", "Quick Sprints", 15, 3,
                            "Short blocks are easier to start; every completed cycle still counts."),
                    new Preset("restless-stepup", "Step Up", 20, 5,
                            "One notch longer — try it once the short blocks feel easy."));
            case "tired" -> List.of(
                    new Preset("tired-easy", "Easy Does It", 15, 3,
                            "One short block at a time; the timer only counts the minutes you sit through."),
                    new Preset("tired-pomodoro", "Classic Pomodoro", 25, 5,
                            "The standard split, for when 15 minutes feels too short."));
            default -> List.of( // "focused" (and any unknown input)
                    new Preset("focused-deep", "Deep Work", 50, 10,
                            "Long study block with a long break — fewer interruptions once you're in."),
                    new Preset("focused-pomodoro", "Classic Pomodoro", 25, 5,
                            "The standard split; the music eases down on breaks and comes back after."));
        };
    }

    /**
     * The honest summary of a finished session. Only numbers that were really
     * measured go in: completed cycles and focused minutes from the timer,
     * note/task deltas from the local stores during the session. Zero deltas
     * are omitted entirely — nothing is invented to look busy.
     */
    public static String summaryLine(int cycles, int focusMinutes, int notesAdded, int tasksCompleted) {
        String base;
        if (cycles <= 0 && focusMinutes <= 0) {
            base = "Stopped after less than a minute.";
        } else {
            base = cycles + (cycles == 1 ? " cycle" : " cycles")
                    + " · " + Math.max(0, focusMinutes) + " min focused";
        }
        StringBuilder extras = new StringBuilder();
        if (notesAdded > 0) {
            extras.append(notesAdded == 1 ? "1 note added" : notesAdded + " notes added");
        }
        if (tasksCompleted > 0) {
            if (extras.length() > 0) extras.append(" · ");
            extras.append(tasksCompleted == 1 ? "1 task completed" : tasksCompleted + " tasks completed");
        }
        return extras.length() == 0 ? base : base + " · " + extras;
    }
}
