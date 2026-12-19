package aura.store;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Mood Garden (Classical, Phase 5): every song you play plants a seed that
 * grows with real listening time, and tapping a plant on a music peak waters
 * it. Growth never happens without playback — the garden only records what
 * was actually heard. Persisted locally in {@code data/garden.json}.
 *
 * <p>Pure logic (no JavaFX): the UI feeds listening seconds while the player
 * is PLAYING, waters on real spectrum peaks and renders the stages.
 */
public final class MoodGarden {

    /** Seconds of real listening that take a plant from seed to bloom. */
    public static final double SECONDS_TO_MATURE = 240;
    /** Growth granted by one peak-perfect watering. */
    public static final double WATER_BOOST = 4;
    public static final double MAX_GROWTH = 100;

    /** One plant. {@code growth} is 0..100; {@code plantedDay} is ISO date. */
    public record Plant(String songId, String mood, String title, double growth, String plantedDay) {}

    /** Growth stages: seed → sprout → leaf → bud → bloom. */
    public static final String[] STAGE_NAMES = {"Seed", "Sprout", "Leaf", "Bud", "Bloom"};

    private static final DateTimeFormatter DAY = DateTimeFormatter.ISO_LOCAL_DATE;

    private final Path file;
    private final Map<String, Plant> plants = new LinkedHashMap<>();
    private String warning;

    public MoodGarden(Path dataDir) {
        this.file = dataDir.resolve("garden.json");
        load();
    }

    public MoodGarden() {
        this(Path.of("data"));
    }

    public Path getFile() { return file; }

    public synchronized String getWarning() { return warning; }

    // ------------------------------------------------------------ pure logic

    /**
     * Plant a seed for a song the first time it plays (idempotent).
     * Returns true when a new plant was added and persisted.
     */
    public synchronized boolean plant(String songId, String mood, String title, LocalDate day) {
        if (songId == null || songId.isBlank() || plants.containsKey(songId)) return false;
        plants.put(songId, new Plant(
                songId,
                mood == null ? "" : mood.strip().toLowerCase(java.util.Locale.ROOT),
                title == null ? "" : title,
                0,
                day == null ? "" : DAY.format(day)));
        return save();
    }

    /**
     * Real listening time grows the plant (capped at 100). Returns true when
     * the growth value changed — the caller persists lazily, never per frame.
     */
    public synchronized boolean addListening(String songId, double seconds) {
        Plant p = plants.get(songId);
        if (p == null || !(seconds > 0) || p.growth() >= MAX_GROWTH) return false;
        double grown = Math.min(MAX_GROWTH, p.growth() + seconds / SECONDS_TO_MATURE * MAX_GROWTH);
        if (grown == p.growth()) return false;
        plants.put(songId, new Plant(p.songId(), p.mood(), p.title(), grown, p.plantedDay()));
        return true;
    }

    /**
     * Peak-perfect watering: a small boost, still capped at 100, persisted
     * immediately (it happens once per tap, not per frame).
     */
    public synchronized boolean water(String songId) {
        Plant p = plants.get(songId);
        if (p == null || p.growth() >= MAX_GROWTH) return false;
        double grown = Math.min(MAX_GROWTH, p.growth() + WATER_BOOST);
        plants.put(songId, new Plant(p.songId(), p.mood(), p.title(), grown, p.plantedDay()));
        return save();
    }

    /** 0 seed, 1 sprout, 2 leaf, 3 bud, 4 bloom. */
    public static int stage(double growth) {
        if (growth >= MAX_GROWTH) return 4;
        if (growth >= 70) return 3;
        if (growth >= 40) return 2;
        if (growth >= 15) return 1;
        return 0;
    }

    public static String stageName(double growth) {
        return STAGE_NAMES[stage(growth)];
    }

    // ------------------------------------------------------------- queries

    public synchronized Plant get(String songId) {
        return songId == null ? null : plants.get(songId);
    }

    /** All plants in planting order (copy). */
    public synchronized List<Plant> plants() {
        return List.copyOf(plants.values());
    }

    public synchronized int size() { return plants.size(); }

    /** Average growth across the garden, 0 when empty. */
    public synchronized double overallGrowth() {
        if (plants.isEmpty()) return 0;
        double sum = 0;
        for (Plant p : plants.values()) sum += p.growth();
        return sum / plants.size();
    }

    public synchronized int matureCount() {
        int c = 0;
        for (Plant p : plants.values()) if (p.growth() >= MAX_GROWTH) c++;
        return c;
    }

    // ------------------------------------------------------------- storage

    public synchronized boolean save() {
        try {
            Files.createDirectories(file.getParent());
            List<Object> out = new ArrayList<>();
            for (Plant p : plants.values()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("songId", p.songId());
                row.put("mood", p.mood());
                row.put("title", p.title());
                row.put("growth", Math.round(p.growth() * 10.0) / 10.0);
                row.put("day", p.plantedDay());
                out.add(row);
            }
            Map<String, Object> root = new LinkedHashMap<>();
            root.put("plants", out);
            Files.writeString(file, JsonMini.stringify(root), StandardCharsets.UTF_8);
            warning = null;
            return true;
        } catch (IOException e) {
            warning = "Garden could not be saved (" + file.getFileName() + ").";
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
            if (root.get("plants") instanceof List<?> list) {
                for (Object o : list) {
                    if (!(o instanceof Map<?, ?> row)) continue;
                    Object id = row.get("songId");
                    if (!(id instanceof String s) || s.isBlank()) continue;
                    double growth = 0;
                    if (row.get("growth") instanceof Number n) {
                        growth = Math.max(0, Math.min(MAX_GROWTH, n.doubleValue()));
                    }
                    plants.put(s, new Plant(
                            s,
                            row.get("mood") instanceof String m ? m : "",
                            row.get("title") instanceof String t ? t : "",
                            growth,
                            row.get("day") instanceof String d ? d : ""));
                }
            }
        } catch (Exception e) {
            warning = "Garden could not be read (" + file.getFileName()
                    + "). The original file was kept for recovery.";
            plants.clear();
        }
    }
}
