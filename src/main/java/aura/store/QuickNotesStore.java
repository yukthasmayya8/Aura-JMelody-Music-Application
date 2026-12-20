package aura.store;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Companion quick notes: short free-form notes with an optional tag, kept for
 * the Companion page and Dock (persisted to {@code data/quicknotes.json}).
 * Pure file I/O + JSON, no JavaFX.
 *
 * <p>Deliberately a <b>different file</b> from {@link NotesStore}'s
 * {@code data/notes.json} (per-song listening notes, Phase 1): the two shapes
 * must never overwrite each other.
 *
 * <p>JSON shape: {@code { "notes": [ { "id", "text", "tag", "created",
 * "updated" }, ... ] }}. Blank text never creates a note; a corrupt file
 * warns and stays usable, keeping the original file for recovery.
 */
public final class QuickNotesStore {

    /** One quick note. {@code tag} may be null/blank when untagged. */
    public record Note(String id, String text, String tag, long created, long updated) { }

    private final Path dataDir;
    private final Path file;
    private final List<Note> notes = new ArrayList<>();
    private String warning;
    private boolean loaded;

    public QuickNotesStore(Path dataDir) {
        this.dataDir = dataDir;
        this.file = dataDir.resolve("quicknotes.json");
    }

    public QuickNotesStore() { this(Path.of("data")); }

    public Path getFile() { return file; }

    public synchronized String getWarning() { return warning; }

    /**
     * Add a note; returns its id, or null when the text is blank (nothing is
     * written to disk — call {@link #save()} after changes).
     */
    public synchronized String add(String text, String tag) {
        ensureLoaded();
        String t = text == null ? "" : text.trim();
        if (t.isEmpty()) return null;
        long now = System.currentTimeMillis();
        String id = "n-" + Long.toHexString(now) + "-" + Integer.toHexString(notes.size() + 1);
        while (find(id) != null) id = id + "x"; // paranoia: never reuse an id
        notes.add(new Note(id, t, cleanTag(tag), now, now));
        return id;
    }

    /** Update text and/or tag of an existing note; false when the id is unknown. */
    public synchronized boolean edit(String id, String text, String tag) {
        ensureLoaded();
        Note old = find(id);
        if (old == null) return false;
        String t = text == null ? "" : text.trim();
        if (t.isEmpty()) return false; // editing to blank would be a delete; use remove()
        String newTag = cleanTag(tag);
        long now = Math.max(System.currentTimeMillis(), old.updated() + 1); // stamps stay monotonic
        int i = notes.indexOf(old);
        notes.set(i, new Note(old.id(), t, newTag, old.created(), now));
        return true;
    }

    /** Remove a note; false when the id is unknown. */
    public synchronized boolean remove(String id) {
        ensureLoaded();
        Note n = find(id);
        return n != null && notes.remove(n);
    }

    /** All notes in insertion order (copy). */
    public synchronized List<Note> all() {
        ensureLoaded();
        return new ArrayList<>(notes);
    }

    /** Notes whose text or tag contains the query (case-insensitive). Blank query → all. */
    public synchronized List<Note> search(String query) {
        ensureLoaded();
        String q = query == null ? "" : query.trim().toLowerCase(java.util.Locale.ROOT);
        if (q.isEmpty()) return new ArrayList<>(notes);
        List<Note> out = new ArrayList<>();
        for (Note n : notes) {
            if (n.text().toLowerCase(java.util.Locale.ROOT).contains(q)
                    || (n.tag() != null && n.tag().toLowerCase(java.util.Locale.ROOT).contains(q))) {
                out.add(n);
            }
        }
        return out;
    }

    /** Notes with the given tag (case-insensitive). Blank tag → all notes. */
    public synchronized List<Note> byTag(String tag) {
        ensureLoaded();
        String t = tag == null ? "" : tag.trim();
        if (t.isEmpty()) return new ArrayList<>(notes);
        List<Note> out = new ArrayList<>();
        for (Note n : notes) {
            if (n.tag() != null && n.tag().equalsIgnoreCase(t)) out.add(n);
        }
        return out;
    }

    /** Distinct non-blank tags in first-seen order (for the filter chips). */
    public synchronized List<String> tags() {
        ensureLoaded();
        Set<String> seen = new LinkedHashSet<>();
        for (Note n : notes) if (n.tag() != null && !n.tag().isBlank()) seen.add(n.tag());
        return new ArrayList<>(seen);
    }

    /** Markdown text of every note — the Companion page writes this to a file. */
    public synchronized String exportMarkdown() {
        ensureLoaded();
        StringBuilder sb = new StringBuilder("# AURA quick notes\n\n");
        for (Note n : notes) {
            if (n.tag() != null && !n.tag().isBlank()) sb.append("**[").append(n.tag()).append("]** ");
            sb.append(n.text()).append('\n');
        }
        return sb.toString();
    }

    public synchronized int size() {
        ensureLoaded();
        return notes.size();
    }

    /** Persist all notes atomically; false + warning on I/O failure. */
    public synchronized boolean save() {
        ensureLoaded();
        warning = null;
        try {
            if (dataDir != null) Files.createDirectories(dataDir);
            List<Map<String, Object>> rows = new ArrayList<>();
            for (Note n : notes) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", n.id());
                row.put("text", n.text());
                row.put("tag", n.tag());
                row.put("created", n.created());
                row.put("updated", n.updated());
                rows.add(row);
            }
            Map<String, Object> doc = new LinkedHashMap<>();
            doc.put("notes", rows);
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, JsonMini.stringify(doc), StandardCharsets.UTF_8);
            try { Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
            catch (IOException e) { Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING); }
            return true;
        } catch (Exception e) {
            warning = "Could not save your quick note: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            return false;
        }
    }

    private Note find(String id) {
        if (id == null) return null;
        for (Note n : notes) if (n.id().equals(id)) return n;
        return null;
    }

    private static String cleanTag(String tag) {
        String t = tag == null ? "" : tag.trim();
        return t.isEmpty() ? null : t;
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
            if (parsed instanceof Map<?, ?> m && m.get("notes") instanceof List<?> rows) {
                for (Object row : rows) {
                    if (row instanceof Map<?, ?> r) {
                        Object id = r.get("id");
                        Object txt = r.get("text");
                        if (id == null || txt == null) continue;
                        String tag = r.get("tag") == null ? null : String.valueOf(r.get("tag"));
                        if (tag != null && tag.isBlank()) tag = null;
                        long created = r.get("created") instanceof Number n ? n.longValue() : 0L;
                        long updated = r.get("updated") instanceof Number n ? n.longValue() : created;
                        notes.add(new Note(String.valueOf(id), String.valueOf(txt), tag, created, updated));
                    }
                }
            } else {
                warning = "Quick notes could not be read (" + file.getFileName() + "). The original file was kept for recovery.";
            }
        } catch (Exception e) {
            warning = "Quick notes could not be read (" + file.getFileName() + "). The original file was kept for recovery.";
            notes.clear();
        }
    }
}
