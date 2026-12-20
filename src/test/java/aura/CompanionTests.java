package aura;

import aura.store.MomentPinsStore;
import aura.store.NotesStore;
import aura.store.QuickNotesStore;
import aura.store.TasksStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Companion Edition — Item 1: pure-logic tests for the Companion stores
 * (quick notes, tasks, moment pins) plus their JSON coexistence with the
 * Phase-1 song-notes file. No JavaFX, no player.
 */
class CompanionTests {

    @TempDir
    Path dir;

    // ---------------------------------------------------------- QuickNotesStore

    @Test void quickNotesRoundTripThroughDisk() {
        QuickNotesStore store = new QuickNotesStore(dir);
        assertEquals(0, store.size());
        String id = store.add("Ship the report by Friday", "work");
        assertNotNull(id);
        assertTrue(store.save());

        QuickNotesStore reloaded = new QuickNotesStore(dir);
        assertEquals(1, reloaded.size());
        assertEquals("Ship the report by Friday", reloaded.all().get(0).text());
        assertEquals("work", reloaded.all().get(0).tag());
        assertNull(reloaded.getWarning());
    }

    @Test void blankQuickNoteIsIgnored() {
        QuickNotesStore store = new QuickNotesStore(dir);
        assertNull(store.add("   ", "work"));
        assertNull(store.add(null, null));
        assertEquals(0, store.size());
        assertTrue(store.save());
        assertEquals(0, new QuickNotesStore(dir).size());
    }

    @Test void quickNoteSearchMatchesTextAndTagCaseInsensitively() {
        QuickNotesStore store = new QuickNotesStore(dir);
        store.add("Buy concert tickets", "personal");
        store.add("Refactor the player", "Work");
        store.add("Water the plants", null);

        assertEquals(1, store.search("CONCERT").size());
        List<QuickNotesStore.Note> workHits = store.search("work");
        assertEquals(1, workHits.size(), "tag match is case-insensitive too");
        assertEquals("Refactor the player", workHits.get(0).text(), "matched via its Work tag, not its text");
        assertEquals(3, store.search("").size(), "blank query returns everything");
        assertEquals(0, store.search("gardening").size());
    }

    @Test void quickNoteTagFilterAndTagList() {
        QuickNotesStore store = new QuickNotesStore(dir);
        store.add("one", "work");
        store.add("two", "work");
        store.add("three", "home");
        store.add("four", null);

        assertEquals(2, store.byTag("WORK").size());
        assertEquals(4, store.byTag("").size(), "blank tag filter shows all notes");
        assertEquals(List.of("work", "home"), store.tags(), "distinct tags, first-seen order");
    }

    @Test void quickNoteEditAndRemove() {
        QuickNotesStore store = new QuickNotesStore(dir);
        String id = store.add("old text", "a");
        assertTrue(store.edit(id, "new text", "b"));
        assertEquals("new text", store.all().get(0).text());
        assertEquals("b", store.all().get(0).tag());
        assertFalse(store.edit("missing", "x", null), "unknown id never edits");
        assertFalse(store.edit(id, "   ", null), "editing to blank is refused; remove() deletes");
        assertTrue(store.remove(id));
        assertEquals(0, store.size());
        assertFalse(store.remove(id), "second remove reports false");
    }

    @Test void quickNoteStampsStayMonotonicAfterEdit() {
        QuickNotesStore store = new QuickNotesStore(dir);
        String id = store.add("first", null);
        long created = store.all().get(0).created();
        assertTrue(store.edit(id, "second", null));
        assertTrue(store.all().get(0).updated() >= created, "edit never moves the stamp backwards");
    }

    @Test void quickNotesExportMarkdownListsTextAndTag() {
        QuickNotesStore store = new QuickNotesStore(dir);
        store.add("Ship the report", "work");
        store.add("Buy milk", null);
        String md = store.exportMarkdown();
        assertTrue(md.startsWith("# AURA quick notes"));
        assertTrue(md.contains("**[work]** Ship the report"));
        assertTrue(md.contains("Buy milk"));
        assertFalse(md.contains("[null]"), "untagged notes carry no empty tag");
    }

    @Test void corruptQuickNotesFileWarnsButStaysUsable() throws Exception {
        Files.writeString(dir.resolve("quicknotes.json"), "{broken");
        QuickNotesStore store = new QuickNotesStore(dir);
        assertEquals(0, store.size());
        assertNotNull(store.getWarning());
        assertNotNull(store.add("fresh note", null));
        assertTrue(store.save());
        assertEquals(1, new QuickNotesStore(dir).size(), "store recovers for new writes");
    }

    // -------------------------------------------------------------- TasksStore

    @Test void tasksRoundTripThroughDisk() {
        TasksStore store = new TasksStore(dir);
        String id = store.add("Review PR #42");
        assertNotNull(id);
        store.setDone(id, true);
        store.add("Water the plants");
        assertTrue(store.save());

        TasksStore reloaded = new TasksStore(dir);
        assertEquals(2, reloaded.size());
        assertEquals(1, reloaded.doneCount());
        assertTrue(reloaded.all().get(0).done());
        assertEquals("Water the plants", reloaded.all().get(1).text());
        assertNull(reloaded.getWarning());
    }

    @Test void taskToggleRemoveAndClearCompleted() {
        TasksStore store = new TasksStore(dir);
        String a = store.add("a");
        String b = store.add("b");
        String c = store.add("c");
        assertTrue(store.toggle(a));
        assertTrue(store.all().get(0).done(), "toggle flips to done");
        assertTrue(store.toggle(a));
        assertFalse(store.all().get(0).done(), "toggle flips back");
        assertFalse(store.toggle("missing"), "unknown id never toggles");

        store.setDone(b, true);
        store.setDone(c, true);
        assertEquals(2, store.clearCompleted());
        assertEquals(1, store.size(), "only the undone task survives");
        assertEquals(0, store.clearCompleted(), "clearing again removes nothing");
        assertTrue(store.remove(a));
        assertEquals(0, store.size());
    }

    @Test void blankTaskIsIgnoredAndCorruptFileWarns() throws Exception {
        TasksStore store = new TasksStore(dir);
        assertNull(store.add("  "));
        assertEquals(0, store.size());

        Files.writeString(dir.resolve("tasks.json"), "[broken");
        TasksStore corrupt = new TasksStore(dir);
        assertEquals(0, corrupt.size());
        assertNotNull(corrupt.getWarning());
        assertNotNull(corrupt.add("still works"));
        assertTrue(corrupt.save());
        assertEquals(1, new TasksStore(dir).size());
    }

    // --------------------------------------------------------- MomentPinsStore

    @Test void pinsRoundTripThroughDiskKeepingPrecision() {
        MomentPinsStore store = new MomentPinsStore(dir);
        String id = store.pin("song-1", "Aankhon Hi Aankhon Mein", 83.5, "Pinned at 1:23");
        assertNotNull(id);
        assertTrue(store.save());

        MomentPinsStore reloaded = new MomentPinsStore(dir);
        assertEquals(1, reloaded.size());
        MomentPinsStore.Pin p = reloaded.all().get(0);
        assertEquals("song-1", p.songId());
        assertEquals("Aankhon Hi Aankhon Mein", p.songTitle());
        assertEquals(83.5, p.seconds(), 1e-9);
        assertEquals("Pinned at 1:23", p.label());
        assertNull(reloaded.getWarning());
    }

    @Test void pinsForSongReturnsOnlyThatSongSortedByPosition() {
        MomentPinsStore store = new MomentPinsStore(dir);
        store.pin("s1", "One", 40, "");
        store.pin("s1", "One", 12, "");
        store.pin("s2", "Two", 5, "");
        assertEquals(3, store.size());

        List<MomentPinsStore.Pin> forS1 = store.forSong("s1");
        assertEquals(2, forS1.size());
        assertEquals(12, forS1.get(0).seconds(), 1e-9, "earliest position first");
        assertEquals(40, forS1.get(1).seconds(), 1e-9);
        assertEquals(0, store.forSong("s3").size(), "no cross-song leakage");
        assertEquals(0, store.forSong(null).size());
    }

    @Test void pinNeedsASongAndRemovalKeepsTheOthers() {
        MomentPinsStore store = new MomentPinsStore(dir);
        assertNull(store.pin(null, "no song", 10, ""), "blank songId never pins");
        assertNull(store.pin("  ", "no song", 10, ""));

        String a = store.pin("s1", "One", -5, "negative clamps to 0");
        String b = store.pin("s1", "One", 30, "");
        assertEquals(0, store.all().get(0).seconds(), 1e-9, "negative positions clamp to 0");
        assertTrue(store.remove(a));
        assertEquals(1, store.size());
        assertFalse(store.remove(a));
        assertEquals(b, store.all().get(0).id());
    }

    @Test void corruptPinsFileWarnsButStaysUsable() throws Exception {
        Files.writeString(dir.resolve("pins.json"), "not json at all");
        MomentPinsStore store = new MomentPinsStore(dir);
        assertEquals(0, store.size());
        assertNotNull(store.getWarning());
        assertNotNull(store.pin("s1", "One", 3, ""));
        assertTrue(store.save());
        assertEquals(1, new MomentPinsStore(dir).size());
    }

    // ----------------------------------------------------- JSON file coexistence

    @Test void allCompanionFilesCoexistWithSongNotesWithoutClobbering() {
        // Phase-1 song notes (flat map in notes.json) plus the three new
        // companion files: every format must survive a full save/reload cycle
        // in the same data/ directory.
        NotesStore songNotes = new NotesStore(dir);
        songNotes.put("song-1", "chorus gives me chills");
        assertTrue(songNotes.save());

        QuickNotesStore quick = new QuickNotesStore(dir);
        quick.add("meeting at 3", "work");
        assertTrue(quick.save());

        TasksStore tasks = new TasksStore(dir);
        tasks.add("export the playlist");
        assertTrue(tasks.save());

        MomentPinsStore pins = new MomentPinsStore(dir);
        pins.pin("song-1", "One", 12.5, "");
        assertTrue(pins.save());

        assertEquals("chorus gives me chills", new NotesStore(dir).get("song-1"), "Phase-1 notes.json untouched");
        assertEquals(1, new QuickNotesStore(dir).size());
        assertEquals(1, new TasksStore(dir).size());
        assertEquals(1, new MomentPinsStore(dir).size());
        assertTrue(Files.exists(dir.resolve("quicknotes.json")));
        assertTrue(Files.exists(dir.resolve("tasks.json")));
        assertTrue(Files.exists(dir.resolve("pins.json")));
    }
}
