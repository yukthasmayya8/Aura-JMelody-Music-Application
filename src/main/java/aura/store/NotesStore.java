package aura.store;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Listening Notes: free-form text the user attaches to a song id, persisted to
 * {@code data/notes.json} (Phase 1). Pure file I/O + JSON, no JavaFX.
 *
 * <p>JSON shape: {@code { "songId": "note text", ... }}. Blank notes delete
 * their entry so the file never accumulates empty strings.
 */
public final class NotesStore {

    private final Path dataDir;
    private final Path file;
    private final Map<String, String> notes = new LinkedHashMap<>();
    private String warning;
    private boolean loaded;

    public NotesStore(Path dataDir) {
        this.dataDir = dataDir;
        this.file = dataDir.resolve("notes.json");
    }

    public NotesStore() { this(Path.of("data")); }

    public Path getFile() { return file; }

    public synchronized String getWarning() { return warning; }

    /** Note text for a song, or empty string. Loads from disk on first use. */
    public synchronized String get(String songId) {
        ensureLoaded();
        if (songId == null) return "";
        String n = notes.get(songId);
        return n == null ? "" : n;
    }

    /**
     * Store (or, when blank, delete) a note. Does not touch disk — call
     * {@link #save()} after a batch of changes (the UI saves on each edit).
     */
    public synchronized void put(String songId, String text) {
        ensureLoaded();
        if (songId == null || songId.isBlank()) return;
        String t = text == null ? "" : text;
        if (t.isBlank()) notes.remove(songId);
        else notes.put(songId, t);
    }

    /** All notes as songId → text (insertion order). */
    public synchronized Map<String, String> all() {
        ensureLoaded();
        return new LinkedHashMap<>(notes);
    }

    /** Number of songs that have a non-blank note. */
    public synchronized int size() {
        ensureLoaded();
        return notes.size();
    }

    /** Persist all notes atomically. Returns false and sets a warning on I/O failure. */
    public synchronized boolean save() {
        ensureLoaded();
        warning = null;
        try {
            if (dataDir != null) Files.createDirectories(dataDir);
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, JsonMini.stringify(new LinkedHashMap<>(notes)), StandardCharsets.UTF_8);
            try { Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
            catch (IOException e) { Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING); }
            return true;
        } catch (Exception e) {
            warning = "Could not save your listening note: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            return false;
        }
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
            if (parsed instanceof Map<?, ?> m) {
                for (Map.Entry<?, ?> e : m.entrySet()) {
                    if (e.getKey() != null && e.getValue() != null) {
                        notes.put(String.valueOf(e.getKey()), String.valueOf(e.getValue()));
                    }
                }
            } else {
                warning = "Listening notes could not be read (" + file.getFileName() + "). The original file was kept for recovery.";
            }
        } catch (Exception e) {
            warning = "Listening notes could not be read (" + file.getFileName() + "). The original file was kept for recovery.";
            notes.clear();
        }
    }
}
