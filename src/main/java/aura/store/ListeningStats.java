package aura.store;

import aura.model.Song;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * "My Listening" statistics — private by design (Phase 4).
 *
 * <p>Everything lives in {@code data/stats.json} on this machine: minutes
 * listened, which songs and moods you played and on which days. There is no
 * network code in this class at all — no data ever leaves the device. A
 * corrupt file is kept for recovery and reported through {@link #getWarning()}
 * instead of silently pretending the numbers are zero.
 *
 * <p>JSON shape: {@code { "totalMs": n, "plays": {id: n}, "moods": {mood: n},
 * "days": { "yyyy-MM-dd": { "ms": n, "plays": {id: n}, "moods": {mood: n} } } }}.
 */
public final class ListeningStats {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ISO_LOCAL_DATE;

    private final Path file;
    private String warning;

    private long totalMs;
    private final Map<String, Integer> plays = new LinkedHashMap<>();
    private final Map<String, Integer> moods = new LinkedHashMap<>();
    private final Map<String, Day> days = new LinkedHashMap<>();

    private static final class Day {
        long ms;
        final Map<String, Integer> plays = new LinkedHashMap<>();
        final Map<String, Integer> moods = new LinkedHashMap<>();
    }

    public ListeningStats(Path dataDir) {
        this.file = dataDir.resolve("stats.json");
        load();
    }

    public ListeningStats() { this(Path.of("data")); }

    public Path getFile() { return file; }

    public synchronized String getWarning() { return warning; }

    // ------------------------------------------------------------- recording

    /** Count one play of a song (and its moods) on the given day. */
    public synchronized void recordPlay(Song song, long epochMillis) {
        if (song == null || song.getId() == null || song.getId().isBlank()) return;
        String id = song.getId();
        plays.merge(id, 1, Integer::sum);
        List<String> songMoods = song.getMoods() == null ? List.of() : song.getMoods();
        List<String> clean = new ArrayList<>();
        for (String m : songMoods) {
            if (m != null && !m.isBlank()) clean.add(m.strip().toLowerCase(Locale.ROOT));
        }
        for (String mood : clean) moods.merge(mood, 1, Integer::sum);

        Day day = day(java.time.Instant.ofEpochMilli(epochMillis)
                .atZone(java.time.ZoneId.systemDefault()).toLocalDate());
        day.plays.merge(id, 1, Integer::sum);
        for (String mood : clean) day.moods.merge(mood, 1, Integer::sum);
    }

    /** Attribute listening time (ms) to today's total. */
    public synchronized void addListening(long millis) {
        if (millis <= 0) return;
        totalMs += millis;
        day(LocalDate.now()).ms += millis;
    }

    // --------------------------------------------------------------- queries

    public synchronized int totalMinutes() { return (int) (totalMs / 60_000L); }

    public synchronized long totalMillis() { return totalMs; }

    /** Minutes listened on a given day. */
    public synchronized int minutesOn(LocalDate date) {
        Day d = days.get(date == null ? "" : DAY.format(date));
        return d == null ? 0 : (int) (d.ms / 60_000L);
    }

    /** Distinct songs played on a given day. */
    public synchronized int distinctSongsOn(LocalDate date) {
        Day d = days.get(date == null ? "" : DAY.format(date));
        return d == null ? 0 : d.plays.size();
    }

    /** How many times a mood was played on a given day. */
    public synchronized int moodPlaysOn(String mood, LocalDate date) {
        if (mood == null) return 0;
        Day d = days.get(date == null ? "" : DAY.format(date));
        return d == null ? 0 : d.moods.getOrDefault(mood.strip().toLowerCase(Locale.ROOT), 0);
    }

    /**
     * Consecutive days with any listening, counting back from {@code today}
     * (or from yesterday when today has not started yet — an unfinished day
     * never breaks the streak).
     */
    public synchronized int streakDays(LocalDate today) {
        if (today == null) return 0;
        LocalDate day = today;
        if (minutesOn(day) <= 0 && distinctSongsOn(day) <= 0) day = day.minusDays(1);
        int streak = 0;
        while (minutesOn(day) > 0 || distinctSongsOn(day) > 0) {
            streak++;
            day = day.minusDays(1);
        }
        return streak;
    }

    /** Most listened moods, highest first (ties broken alphabetically). */
    public synchronized List<Map.Entry<String, Integer>> topMoods(int n) {
        return top(moods, n);
    }

    /** Most played song ids, highest first (ties broken alphabetically). */
    public synchronized List<Map.Entry<String, Integer>> topSongs(int n) {
        return top(plays, n);
    }

    /** Highest counts first, then alphabetically — stable and deterministic. */
    private static List<Map.Entry<String, Integer>> top(Map<String, Integer> source, int n) {
        if (n <= 0 || source.isEmpty()) return List.of();
        List<Map.Entry<String, Integer>> out = new ArrayList<>(source.entrySet());
        out.sort(Map.Entry.<String, Integer>comparingByValue().reversed()
                .thenComparing(Map.Entry.comparingByKey()));
        return List.copyOf(out.subList(0, Math.min(n, out.size())));
    }

    /** Song id → times played, for the Stretch Me recommender. */
    public synchronized Map<String, Integer> playCounts() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(plays));
    }

    // -------------------------------------------------------------- storage

    /** Write stats.json (call off the FX thread for large libraries). */
    public synchronized boolean save() {
        try {
            Files.createDirectories(file.getParent());
            Map<String, Object> root = new LinkedHashMap<>();
            root.put("totalMs", totalMs);
            root.put("plays", new LinkedHashMap<>(plays));
            root.put("moods", new LinkedHashMap<>(moods));
            Map<String, Object> dayMap = new LinkedHashMap<>();
            for (Map.Entry<String, Day> e : days.entrySet()) {
                Map<String, Object> d = new LinkedHashMap<>();
                d.put("ms", e.getValue().ms);
                d.put("plays", new LinkedHashMap<>(e.getValue().plays));
                d.put("moods", new LinkedHashMap<>(e.getValue().moods));
                dayMap.put(e.getKey(), d);
            }
            root.put("days", dayMap);
            Files.writeString(file, JsonMini.stringify(root), StandardCharsets.UTF_8);
            warning = null;
            return true;
        } catch (IOException e) {
            warning = "Listening stats could not be saved (" + file.getFileName() + ").";
            return false;
        }
    }

    @SuppressWarnings("unchecked")
    private void load() {
        warning = null;
        try {
            if (!Files.exists(file)) return;
            String text = Files.readString(file, StandardCharsets.UTF_8);
            if (text.isBlank()) return;
            Object parsed = JsonMini.parse(text);
            if (!(parsed instanceof Map<?, ?> root)) throw new IllegalArgumentException("not an object");
            totalMs = num(root.get("totalMs"));
            readCounts(root.get("plays"), plays);
            readCounts(root.get("moods"), moods);
            if (root.get("days") instanceof Map<?, ?> dayMap) {
                for (Map.Entry<?, ?> e : dayMap.entrySet()) {
                    if (!(e.getValue() instanceof Map<?, ?> raw)) continue;
                    Day d = new Day();
                    d.ms = num(raw.get("ms"));
                    readCounts(raw.get("plays"), d.plays);
                    readCounts(raw.get("moods"), d.moods);
                    days.put(String.valueOf(e.getKey()), d);
                }
            }
        } catch (Exception e) {
            warning = "Listening stats could not be read (" + file.getFileName()
                    + "). The original file was kept for recovery.";
            days.clear();
            plays.clear();
            moods.clear();
            totalMs = 0;
        }
    }

    @SuppressWarnings("unchecked")
    private static void readCounts(Object raw, Map<String, Integer> target) {
        target.clear();
        if (raw instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> e : map.entrySet()) {
                if (e.getValue() instanceof Number n) {
                    target.put(String.valueOf(e.getKey()), Math.max(0, n.intValue()));
                }
            }
        }
    }

    private Day day(LocalDate date) {
        String key = DAY.format(date);
        return days.computeIfAbsent(key, k -> new Day());
    }

    /** Long value of a JSON number, 0 for anything else. */
    private static long num(Object o) {
        return o instanceof Number n ? n.longValue() : 0;
    }
}
