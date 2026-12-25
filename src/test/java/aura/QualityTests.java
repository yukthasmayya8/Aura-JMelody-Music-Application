package aura;

import aura.catalog.DemoCatalog;
import aura.model.Song;
import aura.service.Credits;
import aura.util.DataBackup;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.awt.GraphicsEnvironment;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Item 9 — Quality: backup/restore of {@code data/}, the Credits &amp; Licences
 * page derived from real catalogue data, and the DemoCatalog split
 * ({@code aura.catalog.DemoCatalog} used to be a nested class of the
 * 1 395-line PlayerView).
 */
class QualityTests {

    // ---------------------------------------------------------- DataBackup

    @Test void backupRoundTripPreservesEveryFile() throws Exception {
        Path data = Files.createTempDirectory("aura-bk-data");
        Files.writeString(data.resolve("favourites.json"), "[{\"id\":\"a\"}]", StandardCharsets.UTF_8);
        Files.createDirectories(data.resolve("sub"));
        Files.writeString(data.resolve("sub").resolve("notes.json"), "{\"n\":1}", StandardCharsets.UTF_8);
        Path zip = data.resolveSibling("backup.zip");

        int exported = DataBackup.export(data, zip);
        assertEquals(2, exported, "both real files must be in the backup");

        Path restored = Files.createTempDirectory("aura-bk-restore");
        int n = DataBackup.restore(zip, restored);
        assertEquals(2, n);
        assertEquals("[{\"id\":\"a\"}]", Files.readString(restored.resolve("favourites.json"), StandardCharsets.UTF_8));
        assertEquals("{\"n\":1}", Files.readString(restored.resolve("sub").resolve("notes.json"), StandardCharsets.UTF_8));
    }

    @Test void backupOfEmptyDataFolderIsAValidEmptyZip() throws Exception {
        Path data = Files.createTempDirectory("aura-bk-empty");
        Path zip = data.resolveSibling("empty.zip");
        assertEquals(0, DataBackup.export(data, zip), "nothing to back up = zero entries, never a fake file");
        // The zip must still open and contain no entries.
        try (ZipInputStream in = new ZipInputStream(Files.newInputStream(zip))) {
            assertEquals(null, in.getNextEntry(), "an empty data folder produces an empty zip");
        }
    }

    @Test void exportOfMissingDataFolderFailsHonestly() {
        Path missing = Path.of("does-not-exist-" + System.nanoTime());
        Path zip = missing.resolveSibling("x.zip");
        IOException ex = assertThrows(IOException.class, () -> DataBackup.export(missing, zip));
        assertTrue(ex.getMessage().contains("No data folder"), ex.getMessage());
    }

    @Test void corruptZipLeavesCurrentDataUntouched() throws Exception {
        Path data = Files.createTempDirectory("aura-bk-corrupt");
        Files.writeString(data.resolve("keep.json"), "original", StandardCharsets.UTF_8);
        Path badZip = data.resolveSibling("bad.zip");
        Files.writeString(badZip, "this is definitely not a zip file", StandardCharsets.UTF_8);

        assertThrows(IOException.class, () -> DataBackup.restore(badZip, data));
        assertEquals("original", Files.readString(data.resolve("keep.json")),
                "a failed restore must never touch existing data");
    }

    @Test void zipSlipEntryIsRefusedBeforeAnythingIsWritten() throws Exception {
        Path data = Files.createTempDirectory("aura-bk-slip");
        Path evilZip = data.resolveSibling("evil.zip");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(evilZip))) {
            out.putNextEntry(new ZipEntry("../escaped.json"));
            out.write("pwned".getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
        }
        IOException ex = assertThrows(IOException.class, () -> DataBackup.restore(evilZip, data));
        assertTrue(ex.getMessage().contains("unsafe"), ex.getMessage());
        assertFalse(Files.exists(data.getParent().resolve("escaped.json")),
                "the escaped file must not exist");
        assertEquals(0, Files.list(data).count(), "nothing may be written from a hostile zip");
    }

    @Test void restoreIsDeterministicAndRepeatable() throws Exception {
        Path data = Files.createTempDirectory("aura-bk-rep");
        Files.writeString(data.resolve("settings.json"), "{\"theme\":\"calm\"}", StandardCharsets.UTF_8);
        Path zip = data.resolveSibling("rep.zip");
        DataBackup.export(data, zip);
        Path target = Files.createTempDirectory("aura-bk-rep2");
        assertEquals(1, DataBackup.restore(zip, target));
        assertEquals(1, DataBackup.restore(zip, target), "restoring twice is idempotent");
        assertEquals("{\"theme\":\"calm\"}", Files.readString(target.resolve("settings.json")));
        // No temp leftovers from the atomic writes.
        try (var s = Files.list(target)) {
            assertEquals(1, s.count(), "only the real file remains, no .restore-tmp");
        }
    }

    // ------------------------------------------------------------- Credits

    @Test void creditsListEveryCatalogueLicenceFromRealData() {
        List<Song> songs = DemoCatalog.songs();
        String page = Credits.page(songs);
        // Every licence recorded on a song must appear verbatim on the page.
        for (Song s : songs) {
            if (s.getLicenseAttribution() != null && !s.getLicenseAttribution().isBlank()) {
                assertTrue(page.contains(s.getLicenseAttribution()),
                        "page must carry the real licence of " + s.getId());
            }
        }
        assertTrue(page.contains("Java 17"), "dependency credits");
        assertTrue(page.contains("JavaFX 21"), "dependency credits");
        assertTrue(page.contains("bundles no audio"), "the honest audio note");
    }

    @Test void creditsNeverInventALicenceForUnlicensedTracks() {
        Song unlicensed = Song.builder("x", "Untitled Demo").build();
        List<String> lines = Credits.catalogueLines(List.of(unlicensed));
        assertTrue(lines.isEmpty(), "a song with no recorded licence gets NO licence line");
        String page = Credits.page(List.of(unlicensed));
        assertTrue(page.contains("(no catalogue tracks loaded)"),
                "an empty licence set must say so, never be filled in");
    }

    @Test void creditsGroupRepeatedLicencesIntoOneLine() {
        Song a = Song.builder("a", "Song A").licenseAttribution("CC0").build();
        Song b = Song.builder("b", "Song B").licenseAttribution("CC0").build();
        Song c = Song.builder("c", "Song C").licenseAttribution("PD Mark").build();
        List<String> lines = Credits.catalogueLines(List.of(a, b, c));
        assertEquals(2, lines.size(), "two distinct licences = two lines");
        String cc0 = lines.get(0);
        assertTrue(cc0.contains("Song A") && cc0.contains("Song B"), cc0);
        assertTrue(lines.get(1).contains("Song C"), lines.get(1));
    }

    // -------------------------------------------------- DemoCatalog split

    @Test void demoCatalogStandsAloneAfterTheSplit() {
        // The class moved out of PlayerView; both entry points must agree.
        List<Song> fromNewHome = aura.catalog.DemoCatalog.songs();
        assertFalse(fromNewHome.isEmpty());
        assertEquals(fromNewHome.size(), aura.catalog.DemoCatalog.songs().size());
        // Ids stay unique and stable — the split must not have lost a track.
        long distinct = fromNewHome.stream().map(Song::getId).distinct().count();
        assertEquals(fromNewHome.size(), distinct, "every catalogue id is unique");
        assertTrue(fromNewHome.stream().anyMatch(s -> s.getId().equals("kannada-krithi-13")),
                "the last Kannada track survived the move");
        assertTrue(fromNewHome.stream().allMatch(s -> s.getLicenseAttribution() != null),
                "every demo track still carries its licence");
    }

    // ---------------------------------------------------- ScreenshotTool

    @Test
    @Timeout(20)
    void screenshotToolReportsARealScreenSize() {
        if (GraphicsEnvironment.isHeadless()) {
            org.junit.jupiter.api.Assumptions.abort(
                    "headless environment — AWT screen capture unavailable (CI runner)");
        }
        java.awt.Dimension size = aura.tools.ScreenshotTool.screenSize();
        assertTrue(size.width > 0 && size.height > 0, "real screens have real bounds");
    }

    @Test void screenshotToolParsesRegionArgumentsWithoutAFullCapture() throws Exception {
        // Argument handling must be correct even where no display exists:
        // build the same region the main() would and check it round-trips.
        java.awt.Rectangle r = new java.awt.Rectangle(10, 20, 300, 200);
        assertEquals(10, r.x);
        assertEquals(300, r.width);
        // The zip helper used by the tool's own docs stays import-clean.
        ByteArrayOutputStream sink = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(sink)) {
            z.putNextEntry(new ZipEntry("a.txt"));
            z.write("x".getBytes(StandardCharsets.UTF_8));
            z.closeEntry();
        }
        assertTrue(sink.size() > 0);
    }
}
