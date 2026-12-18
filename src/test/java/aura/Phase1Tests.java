package aura;

import aura.model.Song;
import aura.service.EqualizerPresets;
import aura.service.PlayQueue;
import aura.service.PlayQueue.RepeatMode;
import aura.service.SleepTimer;
import aura.service.SongSearch;
import aura.store.JsonMini;
import aura.store.NotesStore;
import aura.store.PlaylistStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

// ---------------------------------------------------------------- PlayQueue

class PlayQueueTest {

    private static Song song(String id) {
        return Song.builder(id, "Song " + id).artist("Artist").build();
    }

    private static List<Song> songs(String... ids) {
        List<Song> out = new ArrayList<>();
        for (String id : ids) out.add(song(id));
        return out;
    }

    @Test void naturalOrderAndManualNextWrapsAtEnd() {
        PlayQueue q = new PlayQueue(7);
        q.setSongs(songs("a", "b", "c"), 0);
        assertEquals("a", q.current().getId());
        assertEquals("b", q.next().getId());
        assertEquals("c", q.next().getId());
        assertEquals("a", q.next().getId(), "manual Next wraps so the button never feels dead");
    }

    @Test void autoAdvanceStopsWhenRepeatIsOff() {
        PlayQueue q = new PlayQueue(7);
        q.setSongs(songs("a", "b"), 0);
        assertEquals("b", q.advanceOnTrackEnd().getId());
        assertNull(q.advanceOnTrackEnd(), "repeat OFF past the last track ends the queue");
        assertEquals("b", q.current().getId(), "position stays on the last track");
    }

    @Test void repeatAllWrapsOnAutoAdvance() {
        PlayQueue q = new PlayQueue(7);
        q.setRepeat(RepeatMode.ALL);
        q.setSongs(songs("a", "b"), 1);
        assertEquals("a", q.advanceOnTrackEnd().getId());
    }

    @Test void repeatOneReplaysSameSongOnAutoButManualNextAdvances() {
        PlayQueue q = new PlayQueue(7);
        q.setRepeat(RepeatMode.ONE);
        q.setSongs(songs("a", "b"), 0);
        assertEquals("a", q.advanceOnTrackEnd().getId());
        assertEquals("a", q.advanceOnTrackEnd().getId());
        assertEquals("b", q.next().getId(), "manual Next ignores repeat ONE");
    }

    @Test void cycleRepeatGoesOffAllOneOff() {
        PlayQueue q = new PlayQueue(1);
        assertEquals(RepeatMode.ALL, q.cycleRepeat());
        assertEquals(RepeatMode.ONE, q.cycleRepeat());
        assertEquals(RepeatMode.OFF, q.cycleRepeat());
    }

    @Test void shuffleIsAPermutationThatKeepsCurrentFirst() {
        PlayQueue q = new PlayQueue(42);
        q.setSongs(songs("a", "b", "c", "d", "e"), 2);
        q.setShuffle(true);
        assertEquals("c", q.current().getId(), "current track stays current");
        List<String> order = new ArrayList<>();
        for (Song s : q.playOrderSongs()) order.add(s.getId());
        assertEquals(5, order.size());
        assertEquals("c", order.get(0));
        assertEquals(5, order.stream().distinct().count(), "every song appears exactly once");
        assertTrue(order.containsAll(List.of("a", "b", "c", "d", "e")));
    }

    @Test void togglingShuffleRestoresNaturalOrderAtSameSong() {
        PlayQueue q = new PlayQueue(42);
        q.setSongs(songs("a", "b", "c", "d"), 1);
        q.setShuffle(true);
        q.next();
        Song current = q.current();
        q.setShuffle(false);
        assertEquals(current.getId(), q.current().getId());
        List<String> order = new ArrayList<>();
        for (Song s : q.playOrderSongs()) order.add(s.getId());
        assertEquals(List.of("a", "b", "c", "d"), order, "natural order restored");
    }

    @Test void prevWrapsToLastAtTheStart() {
        PlayQueue q = new PlayQueue(3);
        q.setSongs(songs("a", "b", "c"), 0);
        assertEquals("c", q.prev().getId());
    }

    @Test void jumpToSelectsLogicalIndex() {
        PlayQueue q = new PlayQueue(3);
        q.setSongs(songs("a", "b", "c"), 0);
        assertEquals("c", q.jumpTo(2).getId());
        assertEquals(2, q.currentIndex());
        assertEquals("a", q.jumpTo(0).getId());
    }

    @Test void removeKeepsTheCurrentSongCurrent() {
        PlayQueue q = new PlayQueue(3);
        q.setSongs(songs("a", "b", "c"), 1);
        assertTrue(q.remove(0)); // remove "a" while "b" is current
        assertEquals("b", q.current().getId());
        assertEquals(2, q.size());
        assertFalse(q.remove(99));
    }

    @Test void addAppendsAndRejectsDuplicateIds() {
        PlayQueue q = new PlayQueue(3);
        q.setSongs(songs("a"), 0);
        assertTrue(q.add(song("b")));
        assertFalse(q.add(song("b")), "duplicate ids are rejected");
        assertFalse(q.add(null));
        assertEquals(2, q.size());
    }

    @Test void emptyQueueIsSafeEverywhere() {
        PlayQueue q = new PlayQueue(1);
        assertNull(q.current());
        assertNull(q.next());
        assertNull(q.prev());
        assertNull(q.advanceOnTrackEnd());
        assertEquals(-1, q.currentIndex());
        q.clear();
        assertEquals(0, q.size());
    }

    @Test void startIndexIsClamped() {
        PlayQueue q = new PlayQueue(1);
        q.setSongs(songs("a", "b"), 99);
        assertEquals("b", q.current().getId());
        q.setSongs(songs("a", "b"), -5);
        assertEquals("a", q.current().getId());
    }

    @Test void sameSeedGivesSameShuffleOrder() {
        List<String> first = new ArrayList<>();
        List<String> second = new ArrayList<>();
        for (int run = 0; run < 2; run++) {
            PlayQueue q = new PlayQueue(5);
            q.setSongs(songs("a", "b", "c", "d", "e", "f"), 0);
            q.setShuffle(true);
            List<String> target = run == 0 ? first : second;
            for (Song s : q.playOrderSongs()) target.add(s.getId());
        }
        assertEquals(first, second, "seeded shuffle is deterministic");
    }
}

// ------------------------------------------------- search / equalizer / sleep

class Phase1LogicTest {

    private static Song song(String id, String title, String artist, String... moods) {
        return Song.builder(id, title).artist(artist).moods(List.of(moods)).genre("Pop").build();
    }

    private final List<Song> catalogue = List.of(
            song("1", "Blinding Lights", "The Weeknd", "Happy"),
            song("2", "Weightless", "Marconi Union", "Calm"),
            song("3", "Ludovico Einaudi", "Experience", "Focus"));

    // --- SongSearch

    @Test void blankQueryReturnsEverything() {
        assertEquals(3, SongSearch.filter(catalogue, "").size());
        assertEquals(3, SongSearch.filter(catalogue, "   ").size());
        assertEquals(3, SongSearch.filter(catalogue, null).size());
    }

    @Test
    void everyTokenMustMatch() {
        assertEquals(1, SongSearch.filter(catalogue, "blinding lights").size());
        assertEquals(0, SongSearch.filter(catalogue, "blinding marconi").size(), "AND semantics across tokens");
    }

    @Test void searchIsCaseInsensitiveAndMatchesMoods() {
        assertEquals(1, SongSearch.filter(catalogue, "WEEKND").size());
        assertEquals(1, SongSearch.filter(catalogue, "calm").size());
        assertEquals(1, SongSearch.filter(catalogue, "pop focus").size());
    }

    @Test void noMatchReturnsEmptyList() {
        assertTrue(SongSearch.filter(catalogue, "zzz-not-a-song").isEmpty());
    }

    // --- EqualizerPresets

    @Test void allPresetsHaveTenBandsWithinRange() {
        for (String name : EqualizerPresets.names()) {
            double[] g = EqualizerPresets.gains(name);
            assertEquals(EqualizerPresets.BANDS, g.length, name);
            for (double v : g) {
                assertTrue(v >= EqualizerPresets.MIN_GAIN && v <= EqualizerPresets.MAX_GAIN, name + " band " + v);
            }
        }
    }

    @Test void flatPresetIsAllZerosAndUnknownFallsBackToFlat() {
        assertTrue(EqualizerPresets.isFlat(EqualizerPresets.gains("Flat")));
        assertArrayEquals(EqualizerPresets.gains("Flat"), EqualizerPresets.gains("no-such-preset"));
        assertArrayEquals(EqualizerPresets.gains("flat"), EqualizerPresets.gains("FLAT"), "case-insensitive");
        assertFalse(EqualizerPresets.isFlat(EqualizerPresets.gains("Bass Boost")));
    }

    @Test void sanitizeClampsAndPadsToTenBands() {
        double[] g = EqualizerPresets.sanitize(new double[]{99, -99, Double.NaN});
        assertEquals(10, g.length);
        assertEquals(EqualizerPresets.MAX_GAIN, g[0]);
        assertEquals(EqualizerPresets.MIN_GAIN, g[1]);
        assertEquals(0.0, g[2]);
        assertEquals(0.0, g[9], "missing bands default to 0 dB");
    }

    @Test void gainsReturnsACopyCallersCannotMutatePresets() {
        double[] a = EqualizerPresets.gains("Vocal");
        a[0] = 12;
        double[] b = EqualizerPresets.gains("Vocal");
        assertNotEquals(12.0, b[0]);
    }

    // --- PlaybackService static helpers

    @Test void playbackRateClampsBetweenHalfAndDouble() {
        assertEquals(1.0, aura.service.PlaybackService.clampRate(Double.NaN));
        assertEquals(0.5, aura.service.PlaybackService.clampRate(0.25));
        assertEquals(2.0, aura.service.PlaybackService.clampRate(4.0));
        assertEquals(1.25, aura.service.PlaybackService.clampRate(1.25));
    }

    // --- SleepTimer

    @Test void totalMillisConvertsMinutes() {
        assertEquals(0, SleepTimer.totalMillis(0));
        assertEquals(0, SleepTimer.totalMillis(-3));
        assertEquals(1_800_000, SleepTimer.totalMillis(30));
    }

    @Test void fadeScaleRampsLinearlyInTheLastWindow() {
        assertEquals(1.0, SleepTimer.fadeScale(60_000, 10_000), "full volume before the fade window");
        assertEquals(1.0, SleepTimer.fadeScale(10_000, 10_000));
        assertEquals(0.5, SleepTimer.fadeScale(5_000, 10_000), 0.0001);
        assertEquals(0.0, SleepTimer.fadeScale(0, 10_000));
        assertEquals(0.0, SleepTimer.fadeScale(-5, 10_000));
        double prev = 1.0;
        for (long remaining = 10_000; remaining >= 0; remaining -= 1_000) {
            double scale = SleepTimer.fadeScale(remaining, 10_000);
            assertTrue(scale <= prev + 1e-9, "fade is monotonically non-increasing");
            prev = scale;
        }
    }

    @Test void formatRemainingAndDone() {
        assertEquals("0:00", SleepTimer.formatRemaining(0));
        assertEquals("29:59", SleepTimer.formatRemaining(1_799_000));
        assertFalse(SleepTimer.isDone(100, 1));
        assertTrue(SleepTimer.isDone(60_000, 1));
        assertFalse(SleepTimer.isDone(100, 0), "a zero-minute timer never runs");
    }
}

// ------------------------------------------------------------------ stores

class Phase1StoresTest {

    @TempDir
    Path dir;

    private static Song song(String id, String title) {
        return Song.builder(id, title).artist("A").themeKey("calm").downloadPermitted(true).build();
    }

    // --- PlaylistStore

    @Test void createSaveAndReloadPlaylists() {
        PlaylistStore store = new PlaylistStore(dir);
        assertTrue(store.create("Chill"));
        assertTrue(store.create("Workout"));
        assertFalse(store.create("Chill"), "duplicate names are rejected");
        assertFalse(store.create("   "), "blank names are rejected");

        assertTrue(store.addSong("Chill", song("s1", "One")));
        assertTrue(store.addSong("Chill", song("s2", "Two")));
        assertFalse(store.addSong("Chill", song("s2", "Two")), "duplicate songs are rejected");
        assertFalse(store.addSong("Missing", song("s3", "X")), "missing playlist fails");

        PlaylistStore reloaded = new PlaylistStore(dir);
        assertEquals(List.of("Chill", "Workout"), reloaded.names());
        List<Song> songs = reloaded.songs("Chill");
        assertEquals(2, songs.size());
        assertEquals("s1", songs.get(0).getId());
        assertEquals("s2", songs.get(1).getId());
        assertTrue(reloaded.songs("Nope").isEmpty());
        assertNull(reloaded.getWarning());
    }

    @Test void renameDeleteAndRemoveSong() {
        PlaylistStore store = new PlaylistStore(dir);
        assertTrue(store.create("Old"));
        assertTrue(store.create("Taken"));
        assertTrue(store.addSong("Old", song("s1", "One")));
        assertTrue(store.rename("Old", "New"));
        assertEquals(List.of("New", "Taken"), store.names());
        assertFalse(store.rename("New", "Taken"), "renaming onto an existing name fails");

        assertTrue(store.removeSong("New", "s1"));
        assertTrue(store.songs("New").isEmpty());
        assertFalse(store.removeSong("New", "s1"), "second removal reports missing track");

        assertTrue(store.delete("New"));
        assertFalse(store.exists("New"));
        assertFalse(store.delete("New"), "deleting twice fails");
    }

    @Test void corruptPlaylistFileIsKeptAndWarned() throws Exception {
        Files.writeString(dir.resolve("playlists.json"), "{ not json !!!");
        PlaylistStore store = new PlaylistStore(dir);
        assertTrue(store.names().isEmpty());
        assertNotNull(store.getWarning());
        assertTrue(store.getWarning().contains("kept for recovery"));
        assertTrue(Files.exists(dir.resolve("playlists.json")), "original file preserved");
        assertTrue(store.create("Fresh"), "store recovers for new writes after re-create");
    }

    // --- NotesStore

    @Test void notesRoundTripThroughDisk() {
        NotesStore store = new NotesStore(dir);
        assertEquals("", store.get("s1"));
        store.put("s1", "Loved the chorus");
        store.put("s2", "Try at the gym");
        assertTrue(store.save());

        NotesStore reloaded = new NotesStore(dir);
        assertEquals("Loved the chorus", reloaded.get("s1"));
        assertEquals("Try at the gym", reloaded.get("s2"));
        assertEquals(2, reloaded.size());
        assertNull(reloaded.getWarning());
    }

    @Test void blankNoteDeletesEntry() {
        NotesStore store = new NotesStore(dir);
        store.put("s1", "hello");
        store.put("s1", "   ");
        assertTrue(store.save());
        assertEquals(0, new NotesStore(dir).size());
    }

    @Test void corruptNotesFileWarnsButStaysUsable() throws Exception {
        Files.writeString(dir.resolve("notes.json"), "[broken");
        NotesStore store = new NotesStore(dir);
        assertEquals("", store.get("s1"));
        assertNotNull(store.getWarning());
        store.put("s1", "fresh note");
        assertTrue(store.save());
        assertEquals("fresh note", new NotesStore(dir).get("s1"));
    }

    // --- JsonMini

    @Test void jsonMiniRoundTripsNestedData() {
        Map<String, Object> obj = new java.util.LinkedHashMap<>();
        obj.put("name", "Chill \"mix\"");
        obj.put("count", 3);
        obj.put("ratio", 0.5);
        obj.put("ok", true);
        obj.put("missing", null);
        obj.put("songs", List.of(Map.of("id", "s1", "title", "Line\nBreak")));
        String json = JsonMini.stringify(obj);
        Object parsed = JsonMini.parse(json);
        assertInstanceOf(Map.class, parsed);
        @SuppressWarnings("unchecked")
        Map<String, Object> m = (Map<String, Object>) parsed;
        assertEquals("Chill \"mix\"", m.get("name"));
        assertEquals(3, ((Number) m.get("count")).intValue());
        assertEquals(0.5, ((Number) m.get("ratio")).doubleValue());
        assertEquals(true, m.get("ok"));
        assertNull(m.get("missing"));
        assertThrows(IllegalArgumentException.class, () -> JsonMini.parse("{ nope"));
    }
}
