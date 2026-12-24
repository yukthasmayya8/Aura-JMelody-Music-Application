package aura;

import aura.model.Song;
import aura.service.LibraryChips;
import aura.service.LibraryMigration;
import aura.service.MyMusicImport;
import aura.service.SongSearch;
import aura.store.SongJson;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Item 6 — My Music import + browsing metadata:
 * <ul>
 *   <li>{@code Song.language/occasion/durationMillis} survive JSON round
 *       trips, and pre-Item-6 files (keys absent) load unchanged as null/0;</li>
 *   <li>{@link LibraryMigration} fills missing values from the catalogue by id,
 *       idempotently, never overwriting, never touching a corrupt file;</li>
 *   <li>{@link MyMusicImport} gives stable ids, filename-fallback titles,
 *       recursive deterministic collection, skip reasons and an honest
 *       "Added N, skipped M" summary;</li>
 *   <li>removal from My Music never deletes the user's file;</li>
 *   <li>chip filter logic (AND across groups, OR inside) and search over
 *       language/occasion;</li>
 *   <li>the catalogue's language/occasion values follow the documented policy
 *       (derived from source metadata and each track's own genre/moods);</li>
 *   <li>JavaFX Media reads a real WAV's duration off the FX thread — the exact
 *       situation the import worker thread is in.</li>
 * </ul>
 */
class MyMusicTests {

    // ------------------------------------------------------------- SongJson

    @Test void songJsonOldFileWithoutNewFieldsLoadsUnchanged() {
        Map<String, Object> old = new java.util.LinkedHashMap<>();
        old.put("id", "vintage-hindi-08");
        old.put("title", "Aankhon Hi Aankhon Mein");
        old.put("artist", "Geeta Dutt & Mohammed Rafi");
        old.put("moods", List.of("Happy"));
        // No language / occasion / durationMillis keys — written before Item 6.
        Song s = SongJson.fromJson(old);
        assertNull(s.getLanguage(), "old files must read language as null");
        assertNull(s.getOccasion(), "old files must read occasion as null");
        assertEquals(0, s.getDurationMillis(), "old files must read duration as unknown");
        assertEquals("Geeta Dutt & Mohammed Rafi", s.getArtist());
        assertEquals(List.of("Happy"), s.getMoods());
    }

    @Test void songJsonRoundTripsNewFields() {
        Song original = Song.builder("local-abc", "My Take")
                .artist(null).language("Hindi").occasion("Study/Focus")
                .durationMillis(184_000).cacheStatus(Song.CacheStatus.CACHED)
                .build();
        Song back = SongJson.fromJson(SongJson.toJson(original));
        assertEquals("Hindi", back.getLanguage());
        assertEquals("Study/Focus", back.getOccasion());
        assertEquals(184_000, back.getDurationMillis());
        assertEquals(Song.CacheStatus.CACHED, back.getCacheStatus());
    }

    @Test void songJsonWritesNewKeysEvenWhenUnknown() {
        Map<String, Object> json = SongJson.toJson(Song.builder("local-x", "T").build());
        assertTrue(json.containsKey("language"), "language key must always be written");
        assertTrue(json.containsKey("occasion"), "occasion key must always be written");
        assertTrue(json.containsKey("durationMillis"), "durationMillis key must always be written");
        assertNull(json.get("language"));
        assertEquals(0L, json.get("durationMillis"));
    }

    // ---------------------------------------------------------- migration

    @Test void migrationFillsMissingFromCatalogueById() throws Exception {
        Path dir = Files.createTempDirectory("aura-migrate");
        Files.writeString(dir.resolve("favourites.json"),
                "[{\"id\":\"kannada-krithi-12\",\"title\":\"Nodide Venkata Ninna\","
                        + "\"artist\":\"Bombay Sisters\",\"genre\":\"Carnatic Devotional\","
                        + "\"moods\":[\"Classical\",\"Calm\"]}]",
                StandardCharsets.UTF_8);
        Song catalogueSong = Song.builder("kannada-krithi-12", "Nodide Venkata Ninna")
                .artist("Bombay Sisters").genre("Carnatic Devotional")
                .language("Kannada").occasion("Devotional").build();

        int changed = LibraryMigration.fillMissingMetadata(new LocalLibraryStore(dir), List.of(catalogueSong));
        assertEquals(1, changed, "exactly one entry should gain metadata");

        List<Song> back = new LocalLibraryStore(dir).loadFavourites();
        assertEquals(1, back.size());
        assertEquals("Kannada", back.get(0).getLanguage());
        assertEquals("Devotional", back.get(0).getOccasion());
    }

    @Test void migrationFillsHistoryAndKeepsTimestamp() throws Exception {
        Path dir = Files.createTempDirectory("aura-migrate-h");
        Files.writeString(dir.resolve("history.json"),
                "[{\"songId\":\"song-focus-02\",\"playedAtEpochMillis\":1700000000000,"
                        + "\"song\":{\"id\":\"song-focus-02\",\"title\":\"Fake It\",\"artist\":\"Brad Sucks\"}}]",
                StandardCharsets.UTF_8);
        Song catalogueSong = Song.builder("song-focus-02", "Fake It")
                .artist("Brad Sucks").language("English").occasion("Study/Focus").build();

        LibraryMigration.fillMissingMetadata(new LocalLibraryStore(dir), List.of(catalogueSong));

        List<LocalLibraryStore.HistoryRecord> back = new LocalLibraryStore(dir).loadHistory();
        assertEquals(1, back.size());
        assertEquals(1_700_000_000_000L, back.get(0).getPlayedAtEpochMillis(), "the play time must survive");
        assertEquals("English", back.get(0).getSong().getLanguage());
        assertEquals("Study/Focus", back.get(0).getSong().getOccasion());
    }

    @Test void migrationIsIdempotentAndPreservesEveryOtherField() throws Exception {
        Path dir = Files.createTempDirectory("aura-migrate-idem");
        String oldJson = "[{\"id\":\"song-happy-01\",\"title\":\"Code Monkey\","
                + "\"artist\":\"Jonathan Coulton\",\"albumOrCollection\":\"Open Catalogue\","
                + "\"genre\":\"Folk Pop\",\"moods\":[\"Happy\",\"Energetic\"],"
                + "\"sourceItemId\":\"code-monkey\",\"sourceFileName\":\"Code%20Monkey.mp3\","
                + "\"sourceUrl\":\"https://example.test/Code%20Monkey.mp3\","
                + "\"localCachePath\":\"audio/cache/code-monkey.mp3\","
                + "\"licenseAttribution\":\"CC0\",\"themeKey\":\"happy\",\"artworkPath\":\"art/cover.png\","
                + "\"downloadPermitted\":true,\"cacheStatus\":\"CACHED\"}]";
        Files.writeString(dir.resolve("favourites.json"), oldJson, StandardCharsets.UTF_8);
        Song catalogueSong = Song.builder("song-happy-01", "Code Monkey")
                .artist("Jonathan Coulton").language("English").build();

        LocalLibraryStore store = new LocalLibraryStore(dir);
        assertEquals(1, LibraryMigration.fillMissingMetadata(store, List.of(catalogueSong)), "first run fills");
        assertEquals(0, LibraryMigration.fillMissingMetadata(new LocalLibraryStore(dir), List.of(catalogueSong)),
                "second run must change nothing (idempotent)");

        Song s = new LocalLibraryStore(dir).loadFavourites().get(0);
        assertEquals("English", s.getLanguage());
        assertNull(s.getOccasion(), "a null in the catalogue must stay null");
        // Everything else must be byte-for-byte the same data — withMetadata
        // rebuilds the Song, so this guards against dropping a field.
        assertEquals("Jonathan Coulton", s.getArtist());
        assertEquals("Open Catalogue", s.getAlbumOrCollection());
        assertEquals("Folk Pop", s.getGenre());
        assertEquals(List.of("Happy", "Energetic"), s.getMoods());
        assertEquals("code-monkey", s.getSourceItemId());
        assertEquals("Code%20Monkey.mp3", s.getSourceFileName());
        assertEquals("https://example.test/Code%20Monkey.mp3", s.getSourceUrl());
        assertEquals("audio/cache/code-monkey.mp3", s.getLocalCachePath());
        assertEquals("CC0", s.getLicenseAttribution());
        assertEquals("happy", s.getThemeKey());
        assertEquals("art/cover.png", s.getArtworkPath());
        assertTrue(s.isDownloadPermitted());
        assertEquals(Song.CacheStatus.CACHED, s.getCacheStatus());
    }

    @Test void migrationLeavesCorruptFileByteForByte() throws Exception {
        Path dir = Files.createTempDirectory("aura-migrate-corrupt");
        String corrupt = "THIS IS NOT JSON {{{";
        Files.writeString(dir.resolve("favourites.json"), corrupt, StandardCharsets.UTF_8);
        Song catalogueSong = Song.builder("kannada-krithi-13", "Namo Namo Venkatesa").language("Kannada").build();

        int changed = LibraryMigration.fillMissingMetadata(new LocalLibraryStore(dir), List.of(catalogueSong));
        assertEquals(0, changed, "a corrupt file must not be reported as migrated");
        assertEquals(corrupt, Files.readString(dir.resolve("favourites.json"), StandardCharsets.UTF_8),
                "the corrupt original must be preserved for recovery");
    }

    @Test void migrationIgnoresUnknownIdsAndEmptyCatalogue() throws Exception {
        Path dir = Files.createTempDirectory("aura-migrate-unknown");
        Files.writeString(dir.resolve("favourites.json"),
                "[{\"id\":\"some-local-file\",\"title\":\"Mine\",\"artist\":\"Me\"}]", StandardCharsets.UTF_8);
        Song other = Song.builder("different-id", "X").language("Hindi").build();

        assertEquals(0, LibraryMigration.fillMissingMetadata(new LocalLibraryStore(dir), List.of(other)),
                "ids that are not in the catalogue are never touched");
        assertNull(new LocalLibraryStore(dir).loadFavourites().get(0).getLanguage());

        assertEquals(0, LibraryMigration.fillMissingMetadata(new LocalLibraryStore(dir), List.of()),
                "an empty catalogue is a no-op");
    }

    // ------------------------------------------------------ MyMusicImport

    @Test void stableIdIsStableAcrossPathFormsAndDistinct() throws Exception {
        Path dir = Files.createTempDirectory("aura-ids");
        Path a = dir.resolve("same.mp3");
        Files.write(a, new byte[]{1, 2, 3});
        Path b = dir.resolve("other.mp3");
        Files.write(b, new byte[]{4, 5, 6});

        String idA = MyMusicImport.stableId(a);
        assertTrue(idA.startsWith("local-"), "user files must never collide with catalogue ids");
        assertEquals(idA, MyMusicImport.stableId(Path.of(a + "")), "absolute path twice → same id");
        assertEquals(idA, MyMusicImport.stableId(dir.resolve(".").resolve("same.mp3")),
                "the same file via a different path spelling → same id");
        assertNotEquals(idA, MyMusicImport.stableId(b), "different files → different ids");
    }

    @Test void titleFromFileNameIsAFallbackNotAGuess() {
        assertEquals("My Song", MyMusicImport.titleFromFileName("My Song.mp3"));
        assertEquals("practice take1", MyMusicImport.titleFromFileName("practice_take1.wav"));
        assertEquals("noextension", MyMusicImport.titleFromFileName("noextension"));
        assertEquals("(untitled)", MyMusicImport.titleFromFileName(""));
        assertEquals("(untitled)", MyMusicImport.titleFromFileName(null));
    }

    @Test void planSkipsUnsupportedAndDuplicatesWithReasons() throws Exception {
        Path dir = Files.createTempDirectory("aura-plan");
        Path mp3 = dir.resolve("a.mp3");
        Path txt = dir.resolve("notes.txt");
        Path wav = dir.resolve("b.wav");
        Files.write(mp3, new byte[]{1});
        Files.writeString(txt, "not audio");
        Files.write(wav, new byte[]{2});

        List<MyMusicImport.Decision> decisions = MyMusicImport.plan(
                List.of(mp3, txt, wav, mp3), Set.of());
        assertEquals(4, decisions.size());
        assertTrue(decisions.get(0).ok(), "mp3 is supported");
        assertFalse(decisions.get(1).ok());
        assertEquals("unsupported file type", decisions.get(1).skipReason());
        assertTrue(decisions.get(2).ok(), "wav is supported");
        assertFalse(decisions.get(3).ok(), "the same file twice in one batch must be skipped");
        assertEquals("already added in this import", decisions.get(3).skipReason());

        List<MyMusicImport.Decision> again = MyMusicImport.plan(List.of(mp3), Set.of(MyMusicImport.stableId(mp3)));
        assertFalse(again.get(0).ok());
        assertEquals("already in My Music", again.get(0).skipReason());
    }

    @Test void summaryCountsWithReasons() throws Exception {
        Path dir = Files.createTempDirectory("aura-summary");
        Path mp3 = dir.resolve("a.mp3");
        Path txt = dir.resolve("notes.txt");
        Files.write(mp3, new byte[]{1});
        Files.writeString(txt, "x");
        List<MyMusicImport.Decision> decisions = MyMusicImport.plan(List.of(mp3, txt), Set.of());

        String line = MyMusicImport.summary(1, decisions, 0);
        assertTrue(line.startsWith("Added 1, skipped 1"), line);
        assertTrue(line.contains("unsupported file type"), line);

        String withProbeFailure = MyMusicImport.summary(0, List.of(), 2);
        assertTrue(withProbeFailure.startsWith("Added 0, skipped 2"), withProbeFailure);
        assertTrue(withProbeFailure.contains("could not be read as audio"), withProbeFailure);
    }

    @Test void collectFilesIsRecursiveSortedAndComplete() throws Exception {
        Path root = Files.createTempDirectory("aura-walk");
        Files.write(root.resolve("x.mp3"), new byte[]{1});
        Files.writeString(root.resolve("notes.txt"), "hi");
        Files.createDirectories(root.resolve("sub").resolve("deep"));
        Files.write(root.resolve("sub").resolve("y.wav"), new byte[]{2});
        Files.write(root.resolve("sub").resolve("deep").resolve("z.aac"), new byte[]{3});

        List<Path> files = MyMusicImport.collectFiles(List.of(root));
        assertEquals(4, files.size(), "every regular file under the root, recursively");
        List<Path> sorted = new ArrayList<>(files);
        sorted.sort((a, b) -> a.toString().compareToIgnoreCase(b.toString()));
        assertEquals(sorted, files, "collection order must be deterministic");

        List<Path> single = MyMusicImport.collectFiles(List.of(root.resolve("x.mp3")));
        assertEquals(1, single.size(), "a directly dropped file imports too");
        assertTrue(MyMusicImport.collectFiles(List.of(root.resolve("missing-dir"))).isEmpty(),
                "a missing path contributes nothing instead of throwing");
    }

    // ------------------------------------------------------- chip filters

    @Test void chipsDistinctValuesTrimmedAndSorted() {
        List<Song> songs = List.of(
                Song.builder("1", "a").language("Hindi").artist("Rafi").build(),
                Song.builder("2", "b").language("Kannada").artist("Bombay Sisters").build(),
                Song.builder("3", "c").language("Hindi").artist("Geeta Dutt").build(),
                Song.builder("4", "d").language(null).artist("  ").build(),
                Song.builder("5", "e").language("").build());
        assertEquals(List.of("Hindi", "Kannada"),
                LibraryChips.distinctValues(songs, Song::getLanguage), "blanks dropped, sorted, deduped");
        assertEquals(List.of("Bombay Sisters", "Geeta Dutt", "Rafi"),
                LibraryChips.distinctValues(songs, Song::getArtist));
        assertTrue(LibraryChips.distinctValues(List.of(), Song::getLanguage).isEmpty());
    }

    @Test void chipsAndAcrossGroupsOrInsideEach() {
        Song hindiCalm = Song.builder("1", "a").language("Hindi").occasion("Relaxation").artist("Lata").build();
        Song kannadaDev = Song.builder("2", "b").language("Kannada").occasion("Devotional").artist("Bombay").build();
        Song unknown = Song.builder("3", "c").build();

        // Nothing selected → everything passes (unknowns stay reachable).
        assertTrue(LibraryChips.matches(hindiCalm, Set.of(), Set.of(), Set.of()));
        assertTrue(LibraryChips.matches(unknown, Set.of(), Set.of(), Set.of()));

        // OR inside a group.
        assertTrue(LibraryChips.matches(hindiCalm, Set.of("hindi", "kannada"), Set.of(), Set.of()),
                "matching is case-insensitive");
        assertFalse(LibraryChips.matches(hindiCalm, Set.of("kannada"), Set.of(), Set.of()));

        // AND across groups.
        assertTrue(LibraryChips.matches(hindiCalm, Set.of("hindi"), Set.of("relaxation"), Set.of("lata")));
        assertFalse(LibraryChips.matches(hindiCalm, Set.of("hindi"), Set.of("devotional"), Set.of("lata")));

        // A filtered group never matches an unknown value; empty groups pass.
        assertFalse(LibraryChips.matches(unknown, Set.of("hindi"), Set.of(), Set.of()),
                "unknown language must not sneak past a language filter");
        assertFalse(LibraryChips.matches(unknown, Set.of(), Set.of("devotional"), Set.of()),
                "unknown occasion must not sneak past an occasion filter");
        assertTrue(LibraryChips.matches(unknown, Set.of(), Set.of(), Set.of()),
                "with nothing selected every song stays reachable");

        List<Song> filtered = LibraryChips.filter(List.of(hindiCalm, kannadaDev, unknown),
                Set.of("hindi"), Set.of(), Set.of());
        assertEquals(1, filtered.size());
        assertEquals("1", filtered.get(0).getId());
    }

    @Test void songSearchNowMatchesLanguageAndOccasion() {
        Song s = Song.builder("1", "Terey Bin").artist("Lata Mangeshkar")
                .language("Hindi").occasion("Relaxation").build();
        assertTrue(SongSearch.matches(s, "hindi"), "language must be searchable");
        assertTrue(SongSearch.matches(s, "relax"), "occasion must be searchable");
        assertFalse(SongSearch.matches(s, "kannada"));
        assertEquals(1, SongSearch.filter(List.of(s), "HINDI").size());
    }

    // ------------------------------------------------- store + service

    @Test void myMusicStoreRoundTripAndFreshLoad() throws Exception {
        Path dir = Files.createTempDirectory("aura-imports");
        LocalLibraryStore store = new LocalLibraryStore(dir);
        assertTrue(store.loadImports().isEmpty(), "no file yet → empty list, no failure");

        Path audio = dir.resolve("tone.wav");
        Files.write(audio, new byte[]{1, 2, 3, 4});
        Song a = Song.builder(MyMusicImport.stableId(audio), "Tone One")
                .localCachePath(audio.toString()).durationMillis(940)
                .cacheStatus(Song.CacheStatus.CACHED).build();
        Song b = Song.builder("local-manual", "Other").language(null).build();
        assertTrue(store.saveImports(List.of(a, b)));

        List<Song> back = new LocalLibraryStore(dir).loadImports();
        assertEquals(2, back.size());
        assertEquals(a.getId(), back.get(0).getId());
        assertEquals(940, back.get(0).getDurationMillis());
        assertEquals("Other", back.get(1).getTitle());
        assertNull(new LocalLibraryStore(dir).getImportsWarning());
    }

    @Test void myMusicServiceDedupAndRemoveNeverDeletesFile() throws Exception {
        Path dir = Files.createTempDirectory("aura-svc");
        Path audio = dir.resolve("keepme.wav");
        Files.write(audio, new byte[]{7, 7, 7});
        LocalLibraryStore store = new LocalLibraryStore(dir);
        MyMusicService service = new MyMusicService(store);

        Song s = Song.builder(MyMusicImport.stableId(audio), "Keep Me")
                .localCachePath(audio.toString()).cacheStatus(Song.CacheStatus.CACHED).build();
        assertTrue(service.add(List.of(s)));
        assertTrue(service.add(List.of(s)), "re-adding the same id is a harmless no-op");
        assertEquals(1, service.getSongs().size(), "stable ids prevent duplicates");
        assertTrue(service.contains(s.getId()));

        // A fresh service (app restart) sees the same entry.
        assertEquals(1, new MyMusicService(store).getSongs().size());

        assertTrue(service.remove(s.getId()));
        assertTrue(service.getSongs().isEmpty());
        assertTrue(Files.exists(audio), "removing from My Music must never delete the user's file");
        assertTrue(new MyMusicService(store).getSongs().isEmpty(), "the removal persisted");
    }

    // ------------------------------------------------------ catalogue policy

    @Test void catalogueLanguageAndOccasionFollowTheDocumentedPolicy() {
        Set<String> allowedLanguages = Set.of("English", "Hindi", "Kannada", "Apache");
        for (Song s : aura.ui.PlayerView.DemoCatalog.songs()) {
            String language = s.getLanguage();
            if (language != null) {
                assertFalse(language.isBlank(), s.getId() + ": blank language");
                assertTrue(allowedLanguages.contains(language),
                        s.getId() + ": language must come from source metadata, got '" + language + "'");
            }
            assertEquals(expectedOccasion(s), s.getOccasion(),
                    s.getId() + ": occasion must follow the genre/mood policy, never be invented");
        }
    }

    /** The policy documented on DemoCatalog.track(): Devotional > Calm → Relaxation > Focus → Study/Focus. */
    private static String expectedOccasion(Song s) {
        String genre = s.getGenre() == null ? "" : s.getGenre().toLowerCase(java.util.Locale.ROOT);
        if (genre.contains("devotional")) return "Devotional";
        if (hasMood(s, "Calm")) return "Relaxation";
        if (hasMood(s, "Focus")) return "Study/Focus";
        return null;
    }

    private static boolean hasMood(Song s, String mood) {
        for (String m : s.getMoods()) if (mood.equalsIgnoreCase(m)) return true;
        return false;
    }

    // ----------------------------------------------------- Media probe

    /**
     * Both probe tests mirror {@code LibraryView.probeSong} exactly: a
     * {@code MediaPlayer} created on the JUnit thread (never the FX thread —
     * the import worker's situation), driven by its ready/error events.
     * Experiments showed a plain {@code Media} object never loads at all, and
     * the toolkit must be up (the app always has it; a headless environment
     * does not, so the tests skip there with that reason instead of pretending).
     */
    private static synchronized boolean ensureFxToolkit() {
        try {
            javafx.application.Platform.startup(() -> { });
            return true;
        } catch (Throwable t) {
            // "Toolkit already initialized" from a sibling test still means it's up.
            return t instanceof IllegalStateException && String.valueOf(t.getMessage()).contains("initialized");
        }
    }

    @Test
    @Timeout(30)
    void mediaProbeReadsWavDurationOffTheFxThread() throws Exception {
        org.junit.jupiter.api.Assumptions.assumeTrue(ensureFxToolkit(),
                "FX toolkit unavailable here (headless environment) — the probe path needs it");
        Path dir = Files.createTempDirectory("aura-probe");
        Path wav = dir.resolve("probe-tone.wav");
        writeToneWav(wav, 440, 0.4);

        javafx.scene.media.Media media = new javafx.scene.media.Media(wav.toUri().toString());
        java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
        double[] millis = { -1 };
        boolean[] failed = { false };
        javafx.scene.media.MediaPlayer player = new javafx.scene.media.MediaPlayer(media);
        player.setOnReady(() -> {
            javafx.util.Duration d = media.getDuration();
            if (d != null && !d.equals(javafx.util.Duration.UNKNOWN) && !d.equals(javafx.util.Duration.INDEFINITE)) {
                millis[0] = d.toMillis();
            }
            player.dispose();
            latch.countDown();
        });
        player.setOnError(() -> { failed[0] = true; player.dispose(); latch.countDown(); });

        assertTrue(latch.await(15, java.util.concurrent.TimeUnit.SECONDS), "ready/error must fire");
        assertFalse(failed[0], "a synthesised WAV must open as audio");
        assertTrue(millis[0] > 300 && millis[0] < 1000,
                "expected ~400 ms of tone, the probe read " + millis[0] + " ms");
        assertFalse(media.getMetadata() == null, "metadata map exists (empty for an untagged WAV)");
    }

    @Test
    @Timeout(30)
    void mediaProbeReadsId3TitleArtistAlbumOffTheFxThread() throws Exception {
        org.junit.jupiter.api.Assumptions.assumeTrue(ensureFxToolkit(),
                "FX toolkit unavailable here (headless environment) — the probe path needs it");
        Path dir = Files.createTempDirectory("aura-probe-id3");
        Path mp3 = dir.resolve("tagged.mp3");
        writeTaggedMp3(mp3);

        javafx.scene.media.Media media = new javafx.scene.media.Media(mp3.toUri().toString());
        java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
        boolean[] failed = { false };
        @SuppressWarnings("unchecked")
        java.util.Map<String, Object>[] mdHolder = new java.util.Map[1];
        double[] duration = { -1 };
        javafx.scene.media.MediaPlayer player = new javafx.scene.media.MediaPlayer(media);
        player.setOnReady(() -> {
            mdHolder[0] = media.getMetadata();
            javafx.util.Duration d = media.getDuration();
            if (d != null && !d.equals(javafx.util.Duration.UNKNOWN) && !d.equals(javafx.util.Duration.INDEFINITE)) {
                duration[0] = d.toMillis();
            }
            player.dispose();
            latch.countDown();
        });
        player.setOnError(() -> { failed[0] = true; player.dispose(); latch.countDown(); });

        assertTrue(latch.await(15, java.util.concurrent.TimeUnit.SECONDS), "ready/error must fire");
        assertFalse(failed[0], "the tagged MP3 must open as audio");
        java.util.Map<String, Object> md = mdHolder[0];
        assertEquals("Probe Title", String.valueOf(md.get("title")).trim(), "ID3 TIT2 → title");
        assertEquals("Probe Artist", String.valueOf(md.get("artist")).trim(), "ID3 TPE1 → artist");
        assertEquals("Probe Album", String.valueOf(md.get("album")).trim(), "ID3 TALB → album");
        assertTrue(duration[0] > 1000, "60 MP3 frames must measure over a second, got " + duration[0]);
    }

    /** Minimal 16-bit mono PCM WAV written with javax.sound — no external files. */
    private static void writeToneWav(Path path, double freq, double seconds) throws Exception {
        int rate = 8000;
        int frames = (int) (rate * seconds);
        AudioFormat format = new AudioFormat(rate, 16, 1, true, false);
        byte[] pcm = new byte[frames * 2];
        for (int i = 0; i < frames; i++) {
            short v = (short) (Math.sin(2 * Math.PI * freq * i / rate) * 12000);
            pcm[i * 2] = (byte) (v & 0xff);
            pcm[i * 2 + 1] = (byte) ((v >> 8) & 0xff);
        }
        try (AudioInputStream in = new AudioInputStream(new ByteArrayInputStream(pcm), format, frames)) {
            AudioSystem.write(in, AudioFileFormat.Type.WAVE, path.toFile());
        }
    }

    /**
     * Minimal but real MP3: an ID3v2.3 tag (TIT2/TPE1/TALB) followed by
     * sixty padded MPEG-1 Layer III 128 kbps 44.1 kHz frames — the same
     * bytes the probe experiments verified JavaFX exposes as metadata.
     */
    private static void writeTaggedMp3(Path path) throws Exception {
        byte[] frames = concat(textFrame("TIT2", "Probe Title"),
                textFrame("TPE1", "Probe Artist"),
                textFrame("TALB", "Probe Album"));
        byte[] header = { (byte) 'I', (byte) 'D', (byte) '3', 3, 0, 0,
                (byte) ((frames.length >> 21) & 0x7F), (byte) ((frames.length >> 14) & 0x7F),
                (byte) ((frames.length >> 7) & 0x7F), (byte) (frames.length & 0x7F) };
        byte[] mpegFrame = new byte[417];
        mpegFrame[0] = (byte) 0xFF; mpegFrame[1] = (byte) 0xFB; mpegFrame[2] = (byte) 0x90; mpegFrame[3] = 0x00;
        byte[] out = new byte[header.length + frames.length + mpegFrame.length * 60];
        int n = 0;
        n += copy(header, out, n);
        n += copy(frames, out, n);
        for (int i = 0; i < 60; i++) n += copy(mpegFrame, out, n);
        Files.write(path, out);
    }

    private static byte[] textFrame(String id, String text) throws Exception {
        byte[] body = concat(new byte[]{ 0 }, (text + "\0").getBytes("ISO-8859-1"));
        byte[] out = new byte[10 + body.length];
        int n = 0;
        n += copy(id.getBytes("ISO-8859-1"), out, n);
        n += copy(new byte[]{ (byte) (body.length >>> 24), (byte) (body.length >>> 16),
                (byte) (body.length >>> 8), (byte) body.length }, out, n);
        n += copy(new byte[]{ 0, 0 }, out, n);
        copy(body, out, n);
        return out;
    }

    private static byte[] concat(byte[]... parts) {
        int len = 0;
        for (byte[] p : parts) len += p.length;
        byte[] out = new byte[len];
        int n = 0;
        for (byte[] p : parts) n += copy(p, out, n);
        return out;
    }

    private static int copy(byte[] src, byte[] dst, int at) {
        System.arraycopy(src, 0, dst, at, src.length);
        return src.length;
    }
}
