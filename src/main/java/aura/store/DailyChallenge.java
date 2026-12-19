package aura.store;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Daily Challenge (Phase 4): one mood + one small task per day, a completion
 * streak and a badge row — all persisted locally in {@code data/challenge.json}.
 *
 * <p>The task for a date is derived deterministically from the date, so every
 * run (and every test) agrees on what today's challenge is. Completion is
 * recorded by the UI only when the real progress meter reaches the target;
 * this class never invents progress, it only stores which days were earned.
 */
public final class DailyChallenge {

    public static final String KIND_LISTEN_MOOD = "listen-mood";
    public static final String KIND_LISTEN_ANY = "listen-any";
    public static final String KIND_SKETCH = "sketch";
    public static final String KIND_SCORE = "score";

    /** One day's challenge. {@code mood}/{@code activity} may be null. */
    public record Task(String id, String kind, String mood, String activity, String label, int target) {}

    /** A streak badge in the badge row. */
    public record Badge(String label, int required, boolean earned) {}

    private static final Task[] TEMPLATES = {
        new Task("calm-2", KIND_LISTEN_MOOD, "Calm", null, "Listen to 2 Calm songs", 2),
        new Task("classical-2", KIND_LISTEN_MOOD, "Classical", null, "Listen to 2 Classical songs", 2),
        new Task("focus-2", KIND_LISTEN_MOOD, "Focus", null, "Listen to 2 Focus songs", 2),
        new Task("happy-2", KIND_LISTEN_MOOD, "Happy", null, "Listen to 2 Happy songs", 2),
        new Task("energetic-2", KIND_LISTEN_MOOD, "Energetic", null, "Listen to 2 Energetic songs", 2),
        new Task("any-4", KIND_LISTEN_ANY, null, null, "Listen to 4 different songs today", 4),
        new Task("any-6", KIND_LISTEN_ANY, null, null, "Listen to 6 different songs today", 6),
        new Task("sketch-1", KIND_SKETCH, null, null, "Save a sketch in Sketch Studio", 1),
        new Task("draw-70", KIND_SCORE, null, "drawalong", "Score 70% or better in Draw Along", 70),
    };

    private static final DateTimeFormatter DAY = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final int[] BADGE_STEPS = {1, 3, 7, 14, 30};

    private final Path file;
    private final Set<LocalDate> completed = new TreeSet<>();
    /** date → event kind → best value recorded that day (sketch saves, scores…). */
    private final Map<String, Map<String, Integer>> progress = new LinkedHashMap<>();
    private String warning;

    public DailyChallenge(Path dataDir) {
        this.file = dataDir.resolve("challenge.json");
        load();
    }

    public DailyChallenge() { this(Path.of("data")); }

    public Path getFile() { return file; }

    public synchronized String getWarning() { return warning; }

    // ------------------------------------------------------------ pure logic

    /** Deterministic task for a date (same everywhere, every run). */
    public static Task taskFor(LocalDate date) {
        LocalDate d = date == null ? LocalDate.now() : date;
        // 31 is coprime with the template count, so consecutive days walk
        // through every challenge while staying reproducible.
        long h = d.toEpochDay() * 31L + d.getYear() * 7L;
        int idx = (int) Math.floorMod(h, TEMPLATES.length);
        return TEMPLATES[idx];
    }

    /**
     * Consecutive completed days ending today (or yesterday when today is
     * still in progress). A gap of one uncompleted day resets the count.
     */
    public static int streakOf(Set<LocalDate> days, LocalDate today) {
        if (days == null || days.isEmpty() || today == null) return 0;
        LocalDate day = days.contains(today) ? today : today.minusDays(1);
        int streak = 0;
        while (days.contains(day)) {
            streak++;
            day = day.minusDays(1);
        }
        return streak;
    }

    /** Longest run ever recorded in the set. */
    public static int bestStreakOf(Set<LocalDate> days) {
        if (days == null || days.isEmpty()) return 0;
        List<LocalDate> sorted = new ArrayList<>(new TreeSet<>(days));
        int best = 1;
        int run = 1;
        for (int i = 1; i < sorted.size(); i++) {
            run = sorted.get(i).minusDays(1).equals(sorted.get(i - 1)) ? run + 1 : 1;
            best = Math.max(best, run);
        }
        return best;
    }

    /** Badge row: earned when the current streak reaches the requirement. */
    public static List<Badge> badges(int currentStreak) {
        List<Badge> out = new ArrayList<>();
        for (int step : BADGE_STEPS) {
            String label = step == 1 ? "First task" : step + "-day streak";
            out.add(new Badge(label, step, currentStreak >= step));
        }
        return List.copyOf(out);
    }

    // ------------------------------------------------------------- queries

    public synchronized boolean isCompleted(LocalDate date) {
        return date != null && completed.contains(date);
    }

    /**
     * Real progress towards today's task, from honest sources only:
     * listening counters come from {@link ListeningStats}, while sketch saves
     * and activity scores come from the events recorded here. Never above the
     * task target, never invented.
     */
    public synchronized int progressFor(Task task, ListeningStats stats, LocalDate today) {
        if (task == null || today == null) return 0;
        int raw = switch (task.kind()) {
            case KIND_LISTEN_MOOD -> stats == null ? 0 : stats.moodPlaysOn(task.mood(), today);
            case KIND_LISTEN_ANY -> stats == null ? 0 : stats.distinctSongsOn(today);
            case KIND_SKETCH -> progressValue("sketch", today);
            case KIND_SCORE -> progressValue(task.activity(), today);
            default -> 0;
        };
        return Math.max(0, Math.min(task.target(), raw));
    }

    /** Best value recorded for an event kind on a day (0 when none). */
    public synchronized int progressValue(String kind, LocalDate date) {
        if (kind == null || date == null) return 0;
        Map<String, Integer> day = progress.get(DAY.format(date));
        return day == null ? 0 : Math.max(0, day.getOrDefault(kind, 0));
    }

    /**
     * Record a real event (a sketch was saved, an activity scored N%). The
     * day's best value is kept — scores do not decay when you retry.
     */
    public synchronized boolean recordEvent(String kind, int value, LocalDate date) {
        if (kind == null || kind.isBlank() || date == null || value <= 0) return false;
        String day = DAY.format(date);
        Map<String, Integer> counts = progress.computeIfAbsent(day, k -> new LinkedHashMap<>());
        if (counts.getOrDefault(kind, 0) >= value) return true; // nothing new to persist
        counts.put(kind, Math.max(counts.getOrDefault(kind, 0), value));
        return save();
    }

    public synchronized Set<LocalDate> completedDays() {
        return java.util.Collections.unmodifiableSet(new LinkedHashSet<>(completed));
    }

    public synchronized int streak(LocalDate today) {
        return streakOf(completed, today);
    }

    public synchronized int bestStreak() {
        return bestStreakOf(completed);
    }

    // ------------------------------------------------------------- changes

    /** Record today's challenge as earned (idempotent) and persist it. */
    public synchronized boolean markCompleted(LocalDate date) {
        if (date == null || !completed.add(date)) return true; // already earned
        return save();
    }

    // ------------------------------------------------------------- storage

    public synchronized boolean save() {
        try {
            Files.createDirectories(file.getParent());
            List<String> out = new ArrayList<>();
            for (LocalDate d : completed) out.add(DAY.format(d));
            Map<String, Object> root = new LinkedHashMap<>();
            root.put("completed", out);
            Map<String, Object> prog = new LinkedHashMap<>();
            for (Map.Entry<String, Map<String, Integer>> e : progress.entrySet()) {
                prog.put(e.getKey(), new LinkedHashMap<>(e.getValue()));
            }
            root.put("progress", prog);
            Files.writeString(file, JsonMini.stringify(root), StandardCharsets.UTF_8);
            warning = null;
            return true;
        } catch (IOException e) {
            warning = "Challenge progress could not be saved (" + file.getFileName() + ").";
            return false;
        }
    }

    private void load() {
        warning = null;
        try {
            if (!Files.exists(file)) return;
            String text = Files.readString(file, StandardCharsets.UTF_8);
            if (text.isBlank()) return;
            Object parsed = JsonMini.parse(text);
            if (!(parsed instanceof Map<?, ?> root)) throw new IllegalArgumentException("not an object");
            if (root.get("completed") instanceof List<?> list) {
                for (Object o : list) {
                    try {
                        completed.add(LocalDate.parse(String.valueOf(o), DAY));
                    } catch (RuntimeException ignored) { /* skip a malformed entry */ }
                }
            }
            if (root.get("progress") instanceof Map<?, ?> prog) {
                for (Map.Entry<?, ?> e : prog.entrySet()) {
                    if (!(e.getValue() instanceof Map<?, ?> counts)) continue;
                    Map<String, Integer> day = new LinkedHashMap<>();
                    for (Map.Entry<?, ?> c : counts.entrySet()) {
                        if (c.getValue() instanceof Number n) {
                            day.put(String.valueOf(c.getKey()), Math.max(0, n.intValue()));
                        }
                    }
                    progress.put(String.valueOf(e.getKey()), day);
                }
            }
        } catch (Exception e) {
            warning = "Challenge progress could not be read (" + file.getFileName()
                    + "). The original file was kept for recovery.";
            completed.clear();
            progress.clear();
        }
    }
}
