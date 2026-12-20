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
 * Companion task list: tiny to-do items with a done flag, persisted to
 * {@code data/tasks.json}. Pure file I/O + JSON, no JavaFX — the Companion
 * page and the Dock both render this one store.
 *
 * <p>JSON shape: {@code { "tasks": [ { "id", "text", "done", "created" },
 * ... ] }}. Blank text never creates a task; a corrupt file warns and stays
 * usable, keeping the original file for recovery.
 */
public final class TasksStore {

    /** One task. */
    public record Task(String id, String text, boolean done, long created) { }

    private final Path dataDir;
    private final Path file;
    private final List<Task> tasks = new ArrayList<>();
    private String warning;
    private boolean loaded;

    public TasksStore(Path dataDir) {
        this.dataDir = dataDir;
        this.file = dataDir.resolve("tasks.json");
    }

    public TasksStore() { this(Path.of("data")); }

    public Path getFile() { return file; }

    public synchronized String getWarning() { return warning; }

    /** Add a task; returns its id, or null when the text is blank. Call {@link #save()} after changes. */
    public synchronized String add(String text) {
        ensureLoaded();
        String t = text == null ? "" : text.trim();
        if (t.isEmpty()) return null;
        long now = System.currentTimeMillis();
        String id = "t-" + Long.toHexString(now) + "-" + Integer.toHexString(tasks.size() + 1);
        while (find(id) != null) id = id + "x";
        tasks.add(new Task(id, t, false, now));
        return id;
    }

    /** Set a task's done flag; false when the id is unknown. */
    public synchronized boolean setDone(String id, boolean done) {
        ensureLoaded();
        Task t = find(id);
        if (t == null || t.done() == done) return t != null;
        tasks.set(tasks.indexOf(t), new Task(t.id(), t.text(), done, t.created()));
        return true;
    }

    /** Flip a task's done flag; false when the id is unknown. */
    public synchronized boolean toggle(String id) {
        ensureLoaded();
        Task t = find(id);
        if (t == null) return false;
        tasks.set(tasks.indexOf(t), new Task(t.id(), t.text(), !t.done(), t.created()));
        return true;
    }

    /** Remove one task; false when the id is unknown. */
    public synchronized boolean remove(String id) {
        ensureLoaded();
        Task t = find(id);
        return t != null && tasks.remove(t);
    }

    /** Remove every done task; returns how many were removed. */
    public synchronized int clearCompleted() {
        ensureLoaded();
        int before = tasks.size();
        tasks.removeIf(Task::done);
        return before - tasks.size();
    }

    /** All tasks in insertion order (copy). */
    public synchronized List<Task> all() {
        ensureLoaded();
        return new ArrayList<>(tasks);
    }

    public synchronized int size() {
        ensureLoaded();
        return tasks.size();
    }

    public synchronized int doneCount() {
        ensureLoaded();
        int n = 0;
        for (Task t : tasks) if (t.done()) n++;
        return n;
    }

    /** Persist all tasks atomically; false + warning on I/O failure. */
    public synchronized boolean save() {
        ensureLoaded();
        warning = null;
        try {
            if (dataDir != null) Files.createDirectories(dataDir);
            List<Map<String, Object>> rows = new ArrayList<>();
            for (Task t : tasks) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", t.id());
                row.put("text", t.text());
                row.put("done", t.done());
                row.put("created", t.created());
                rows.add(row);
            }
            Map<String, Object> doc = new LinkedHashMap<>();
            doc.put("tasks", rows);
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, JsonMini.stringify(doc), StandardCharsets.UTF_8);
            try { Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
            catch (IOException e) { Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING); }
            return true;
        } catch (Exception e) {
            warning = "Could not save your task: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            return false;
        }
    }

    private Task find(String id) {
        if (id == null) return null;
        for (Task t : tasks) if (t.id().equals(id)) return t;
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
            if (parsed instanceof Map<?, ?> m && m.get("tasks") instanceof List<?> rows) {
                for (Object row : rows) {
                    if (row instanceof Map<?, ?> r) {
                        Object id = r.get("id");
                        Object txt = r.get("text");
                        if (id == null || txt == null) continue;
                        boolean done = Boolean.TRUE.equals(r.get("done"));
                        long created = r.get("created") instanceof Number n ? n.longValue() : 0L;
                        tasks.add(new Task(String.valueOf(id), String.valueOf(txt), done, created));
                    }
                }
            } else {
                warning = "Tasks could not be read (" + file.getFileName() + "). The original file was kept for recovery.";
            }
        } catch (Exception e) {
            warning = "Tasks could not be read (" + file.getFileName() + "). The original file was kept for recovery.";
            tasks.clear();
        }
    }
}
