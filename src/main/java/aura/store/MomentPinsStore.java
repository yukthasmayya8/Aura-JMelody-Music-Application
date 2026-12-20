package aura.store;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Moment Pins: a position inside a song the user marked with 📌 on Now
 * Playing, persisted to {@code data/pins.json}. Pure file I/O + JSON, no
 * JavaFX.
 *
 * <p>The song title is stored alongside the id so a pin stays readable even
 * when the song is no longer in the queue (honest data — nothing is
 * invented at render time). JSON shape: {@code { "pins": [ { "id",
 * "songId", "songTitle", "seconds", "label", "created" }, ... ] }}.
 */
public final class MomentPinsStore {

    /** One pinned moment inside one song. */
    public record Pin(String id, String songId, String songTitle, double seconds, String label, long created) { }

    private final Path dataDir;
    private final Path file;
    private final List<Pin> pins = new ArrayList<>();
    private String warning;
    private boolean loaded;

    public MomentPinsStore(Path dataDir) {
        this.dataDir = dataDir;
        this.file = dataDir.resolve("pins.json");
    }

    public MomentPinsStore() { this(Path.of("data")); }

    public Path getFile() { return file; }

    public synchronized String getWarning() { return warning; }

    /**
     * Pin a moment; returns its id, or null when there is no song to pin
     * (blank songId). Call {@link #save()} after changes.
     */
    public synchronized String pin(String songId, String songTitle, double seconds, String label) {
        ensureLoaded();
        if (songId == null || songId.isBlank()) return null;
        double sec = Math.max(0, seconds);
        long now = System.currentTimeMillis();
        String id = "p-" + Long.toHexString(now) + "-" + Integer.toHexString(pins.size() + 1);
        while (find(id) != null) id = id + "x";
        String l = label == null ? "" : label.trim();
        pins.add(new Pin(id, songId, songTitle == null ? "" : songTitle, sec, l, now));
        return id;
    }

    /** Remove a pin; false when the id is unknown. */
    public synchronized boolean remove(String id) {
        ensureLoaded();
        Pin p = find(id);
        return p != null && pins.remove(p);
    }

    /** Pins inside one song, earliest position first (copy). */
    public synchronized List<Pin> forSong(String songId) {
        ensureLoaded();
        List<Pin> out = new ArrayList<>();
        if (songId == null) return out;
        for (Pin p : pins) if (songId.equals(p.songId())) out.add(p);
        out.sort(Comparator.comparingDouble(Pin::seconds));
        return out;
    }

    /** Every pin in insertion order (copy). */
    public synchronized List<Pin> all() {
        ensureLoaded();
        return new ArrayList<>(pins);
    }

    public synchronized int size() {
        ensureLoaded();
        return pins.size();
    }

    /** Persist all pins atomically; false + warning on I/O failure. */
    public synchronized boolean save() {
        ensureLoaded();
        warning = null;
        try {
            if (dataDir != null) Files.createDirectories(dataDir);
            List<Map<String, Object>> rows = new ArrayList<>();
            for (Pin p : pins) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", p.id());
                row.put("songId", p.songId());
                row.put("songTitle", p.songTitle());
                row.put("seconds", p.seconds());
                row.put("label", p.label());
                row.put("created", p.created());
                rows.add(row);
            }
            Map<String, Object> doc = new LinkedHashMap<>();
            doc.put("pins", rows);
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, JsonMini.stringify(doc), StandardCharsets.UTF_8);
            try { Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
            catch (IOException e) { Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING); }
            return true;
        } catch (Exception e) {
            warning = "Could not save your pinned moment: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            return false;
        }
    }

    private Pin find(String id) {
        if (id == null) return null;
        for (Pin p : pins) if (p.id().equals(id)) return p;
        return null;
    }

    private void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        warning = null;
        try {
            if (!Files.exists(file)) return;
            String text = Files.readString(file, StandardCharsets.UTF_8);
            if (text.isBlank()) return;
            Object parsed = JsonMini.parse(text);
            if (parsed instanceof Map<?, ?> m && m.get("pins") instanceof List<?> rows) {
                for (Object row : rows) {
                    if (row instanceof Map<?, ?> r) {
                        Object songId = r.get("songId");
                        if (songId == null) continue;
                        double seconds = r.get("seconds") instanceof Number n ? Math.max(0, n.doubleValue()) : 0;
                        String title = r.get("songTitle") == null ? "" : String.valueOf(r.get("songTitle"));
                        String label = r.get("label") == null ? "" : String.valueOf(r.get("label"));
                        long created = r.get("created") instanceof Number n ? n.longValue() : 0L;
                        pins.add(new Pin(String.valueOf(r.get("id")), String.valueOf(songId), title, seconds, label, created));
                    }
                }
            } else {
                warning = "Pinned moments could not be read (" + file.getFileName() + "). The original file was kept for recovery.";
            }
        } catch (Exception e) {
            warning = "Pinned moments could not be read (" + file.getFileName() + "). The original file was kept for recovery.";
            pins.clear();
        }
    }
}
