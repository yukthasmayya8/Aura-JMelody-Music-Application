package aura;

import aura.activity.SongCard;
import aura.catalog.DemoCatalog;
import aura.model.Song;
import aura.service.AudioExport;
import aura.service.PlaylistIo;
import aura.store.PlaylistStore;
import aura.util.LicencePolicy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Item 7 — licence-gated audio copy, Song Card PNG and playlist JSON/M3U
 * share. Everything here is pure file logic: no display, no network, no
 * JavaFX toolkit. The policy tests run against the <b>real catalogue</b>
 * licences, so a licence change in {@link DemoCatalog} that would break the
 * gate fails the build.
 */
class ExportTests {

    @TempDir
    Path tmp;

    // ---------------------------------------------------------- licence gate

    @Test
    void cataloguePolicyMatchesRealLicences() {
        Set<String> allowed = new LinkedHashSet<>();
        Set<String> refused = new LinkedHashSet<>();
        for (Song s : DemoCatalog.songs()) {
            (LicencePolicy.allowsAudioCopy(s) ? allowed : refused).add(s.getId());
        }
        assertEquals(Set.of(
                // PD / CC0 / PD Mark
                "famous-ballgame", "song-happy-01", "kannada-krithi-12", "kannada-krithi-13",
                // CC BY / CC BY-SA
                "cc-classical-07", "song-energetic-05"), allowed,
                "exactly the PD/CC0/CC BY/CC BY-SA tracks may be copied out");
        assertEquals(9, refused.size(), "the 9 NC/ND tracks must stay gated");
        assertEquals(15, allowed.size() + refused.size(), "every catalogue track is classified");
    }

    @Test
    void refusalReasonsQuoteTheRecordedLicence() {
        for (Song s : DemoCatalog.songs()) {
            LicencePolicy.Decision d = LicencePolicy.forSong(s);
            if (d.allowed()) {
                assertEquals("", d.reason(), "allowed decisions carry no reason");
                continue;
            }
            assertFalse(d.reason().isBlank(), "every refusal explains itself: " + s.getId());
            assertTrue(d.reason().contains("NC / ND"),
                    "NC/ND refusal quotes the rule: " + d.reason());
            assertTrue(d.reason().contains(s.getLicenseAttribution()),
                    "refusal quotes the recorded licence back: " + d.reason());
        }
    }

    @Test
    void missingLicenceIsRefused() {
        assertFalse(LicencePolicy.allowsAudioCopy(null), "no song -> no copy");
        assertFalse(LicencePolicy.allowsAudioCopy(song("u1", null)));
        assertFalse(LicencePolicy.allowsAudioCopy(song("u2", "   ")));
        assertTrue(LicencePolicy.refusalReason(song("u1", null)).contains("No licence"));
    }

    @Test
    void publicDomainAndCc0AreAllowed() {
        assertTrue(LicencePolicy.allowsAudioCopy(song("a", "Public Domain Mark 1.0 via Internet Archive")));
        assertTrue(LicencePolicy.allowsAudioCopy(song("b", "U.S. Library of Congress — Public Domain (CC0 mark)")));
        assertTrue(LicencePolicy.allowsAudioCopy(song("c", "Dedicated to the public domain under CC0 1.0")));
    }

    @Test
    void ccByAndCcBySaAreAllowed() {
        assertTrue(LicencePolicy.allowsAudioCopy(song("d", "Music by X, licensed under CC BY 3.0")));
        assertTrue(LicencePolicy.allowsAudioCopy(song("e", "Y — CC BY-SA 4.0 via Internet Archive")));
        assertTrue(LicencePolicy.allowsAudioCopy(song("f", "Z — cc-by 4.0")), "hyphen form counts too");
        assertFalse(LicencePolicy.allowsAudioCopy(song("g", "W — CC BY-NC 4.0")));
        assertFalse(LicencePolicy.allowsAudioCopy(song("h", "W — CC BY-ND 4.0")));
        assertFalse(LicencePolicy.allowsAudioCopy(song("i", "W — CC BY-NC-SA 4.0")));
    }

    @Test
    void ncNdRefusedRegardlessOfDownloadPermitted() {
        Song nc = Song.builder("nc1", "Net track").artist("A")
                .licenseAttribution("Brad Sucks — CC BY-NC 4.0").downloadPermitted(true).build();
        assertFalse(LicencePolicy.allowsAudioCopy(nc), "licence wins over the availability flag");
        assertTrue(LicencePolicy.refusalReason(nc).contains("NC / ND"));

        Song by = Song.builder("by1", "Local track").artist("A")
                .licenseAttribution("Example — CC BY 3.0").downloadPermitted(false).build();
        assertTrue(LicencePolicy.allowsAudioCopy(by),
                "the gate reads the licence only; downloadPermitted is about the network");
    }

    // ------------------------------------------------------------- copy out

    @Test
    void copyOutWritesByteIdenticalFile() throws Exception {
        Path file = writeAudio("track.mp3");
        Song s = song("s1", "Example — CC BY 4.0");
        Path written = AudioExport.copyOut(s, file, tmp.resolve("out"));
        assertEquals("track.mp3", written.getFileName().toString());
        assertArrayEquals(Files.readAllBytes(file), Files.readAllBytes(written), "byte-identical copy");
    }

    @Test
    void copyOutRefusesWithoutWritingAnything() {
        Path file = writeAudio("secret.mp3");
        Path outDir = tmp.resolve("never-created");
        Song s = song("s2", "Vendor — CC BY-NC-ND 3.0");
        IOException ex = assertThrows(IOException.class,
                () -> AudioExport.copyOut(s, file, outDir));
        assertTrue(ex.getMessage().contains("NC / ND"), ex.getMessage());
        assertFalse(Files.exists(outDir.resolve("secret.mp3")), "nothing may be written on refusal");
    }

    @Test
    void copyOutNeverOverwritesExistingFiles() throws Exception {
        Path file = writeAudio("same.mp3");
        Path outDir = tmp.resolve("out");
        Song s = song("s3", "Example — CC0");
        Path first = AudioExport.copyOut(s, file, outDir);
        Path second = AudioExport.copyOut(s, file, outDir);
        assertNotEquals(first, second, "existing files are never clobbered");
        assertEquals("same.mp3", first.getFileName().toString());
        assertEquals("same (1).mp3", second.getFileName().toString());
        assertTrue(Files.isRegularFile(first) && Files.isRegularFile(second));
    }

    @Test
    void copyOutFailsHonestlyWhenTheFileIsMissing() {
        Song s = song("s4", "Example — CC BY 4.0");
        IOException ex = assertThrows(IOException.class, () -> AudioExport.copyOut(
                s, tmp.resolve("does-not-exist.mp3"), tmp.resolve("out2")));
        assertTrue(ex.getMessage().contains("not on this device"), ex.getMessage());
    }

    // ------------------------------------------------------------ song card

    @Test
    void songCardWritesAReadablePng() throws Exception {
        Song s = DemoCatalog.songs().get(0);
        Path out = tmp.resolve("cards/song-card.png");
        SongCard.save(s, "Loved the trumpet bit.", out);
        assertTrue(Files.size(out) > 5_000, "a real PNG, not an empty stub");
        BufferedImage img = ImageIO.read(out.toFile());
        assertNotNull(img, "written file must decode as PNG");
        assertEquals(SongCard.WIDTH, img.getWidth());
        assertEquals(SongCard.HEIGHT, img.getHeight());
        assertTrue(containsColour(img, 0x22D3EE), "the AURA accent (header/chip) is drawn");
    }

    @Test
    void songCardDrawsTheUsersNote() {
        Song s = DemoCatalog.songs().get(0);
        BufferedImage withA = SongCard.render(s, "note alpha", null);
        BufferedImage withB = SongCard.render(s, "note beta", null);
        BufferedImage without = SongCard.render(s, null, null);
        assertNotEquals(pixels(withA), pixels(withB), "the note text is actually drawn");
        assertNotEquals(pixels(without), pixels(withA), "a note changes the card");
    }

    @Test
    void songCardRendersWithoutNoteOrSong() throws Exception {
        BufferedImage blank = SongCard.render(null, null, null);
        assertEquals(SongCard.WIDTH, blank.getWidth());
        Path out = tmp.resolve("cards/empty.png");
        SongCard.save(Song.builder("x", "Plain").artist("A").build(), null, out);
        assertNotNull(ImageIO.read(out.toFile()));
    }

    // ---------------------------------------------------------- playlist io

    @Test
    void m3uExportListsEveryTrackWithItsLocation() throws Exception {
        List<Song> two = List.of(DemoCatalog.songs().get(0), DemoCatalog.songs().get(11));
        Path out = tmp.resolve("mix.m3u");
        PlaylistIo.exportM3U(two, "Mix", out);
        String text = Files.readString(out);
        assertTrue(text.startsWith("#EXTM3U"), "standard M3U header");
        assertEquals(2, occurrences(text, "#EXTINF:"), "one entry per track");
        assertTrue(text.contains(two.get(0).getSourceUrl()), "entries point at real locations");
        assertTrue(text.contains(two.get(1).getSourceUrl()));
    }

    @Test
    void m3uExportFailsWhenNothingPointsAnywhere() {
        Song orphan = Song.builder("orphan", "No location").artist("A").build();
        Path out = tmp.resolve("nothing.m3u");
        IOException ex = assertThrows(IOException.class,
                () -> PlaylistIo.exportM3U(List.of(orphan), "Empty", out));
        assertTrue(ex.getMessage().contains("nothing for an .m3u"), ex.getMessage());
        assertFalse(Files.exists(out), "no fake empty playlist file is written");
    }

    @Test
    void jsonExportRoundTripsThroughImport() throws Exception {
        PlaylistStore store = new PlaylistStore(tmp.resolve("data-a"));
        assertTrue(store.create("Road trip"));
        assertTrue(store.addSong("Road trip", DemoCatalog.songs().get(0)));
        assertTrue(store.addSong("Road trip", DemoCatalog.songs().get(14)));

        Path file = tmp.resolve("road-trip.aura-playlist.json");
        PlaylistIo.exportJson(store, "Road trip", file);
        String written = Files.readString(file);
        assertTrue(written.contains("aura-playlist"), "format marker present");
        assertTrue(written.contains("famous-ballgame") && written.contains("kannada-krithi-13"));

        PlaylistStore fresh = new PlaylistStore(tmp.resolve("data-b"));
        PlaylistIo.ImportResult result = PlaylistIo.importFile(file, fresh, DemoCatalog.songs());
        assertEquals("Road trip", result.playlistName(), "name survives the round trip");
        assertEquals(2, result.added());
        assertEquals(0, result.skipped());
        assertEquals(List.of("famous-ballgame", "kannada-krithi-13"), ids(fresh.songs("Road trip")));
    }

    @Test
    void m3uImportMatchesKnownSongsAndCountsSkips() throws Exception {
        Song known = DemoCatalog.songs().get(0);
        Path file = tmp.resolve("My Mix.m3u");
        Files.writeString(file, "#EXTM3U\n" + known.getSourceUrl() + "\n/tmp/unknown-song.mp3\n");
        PlaylistStore store = new PlaylistStore(tmp.resolve("data-c"));
        PlaylistIo.ImportResult result = PlaylistIo.importFile(file, store, DemoCatalog.songs());
        assertEquals("My Mix", result.playlistName());
        assertEquals(1, result.added());
        assertEquals(1, result.skipped());
        assertEquals(List.of("famous-ballgame"), ids(store.songs("My Mix")));
        assertTrue(result.summary().contains("1 entry skipped"), result.summary());
    }

    @Test
    void importRejectsBadFilesHonestly() throws Exception {
        PlaylistStore store = new PlaylistStore(tmp.resolve("data-d"));

        Path empty = tmp.resolve("empty.m3u");
        Files.writeString(empty, "   ");
        assertTrue(containsMessage(empty, store, "empty"));

        Path garbage = tmp.resolve("garbage.m3u");
        Files.writeString(garbage, "just some text\nno playlist here\n");
        assertTrue(containsMessage(garbage, store, "matches a song AURA knows"));

        Path badJson = tmp.resolve("bad.aura-playlist.json");
        Files.writeString(badJson, "{ not json !");
        assertTrue(containsMessage(badJson, store, "not a readable AURA playlist"));

        Path wrongFormat = tmp.resolve("other.json");
        Files.writeString(wrongFormat, "{\"hello\": 1}");
        assertTrue(containsMessage(wrongFormat, store, "aura-playlist"));
    }

    // ------------------------------------------------------------- helpers

    private static Song song(String id, String licence) {
        return Song.builder(id, "Track " + id).artist("Artist").licenseAttribution(licence).build();
    }

    private Path writeAudio(String name) {
        try {
            Path dir = tmp.resolve("audio");
            Files.createDirectories(dir);
            Path file = dir.resolve(name);
            Files.write(file, new byte[]{1, 2, 3, 4, 5, 6, 7, 8});
            return file;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static List<String> ids(List<Song> songs) {
        List<String> out = new ArrayList<>();
        for (Song s : songs) out.add(s.getId());
        return out;
    }

    private static int occurrences(String text, String needle) {
        int count = 0;
        for (int i = text.indexOf(needle); i >= 0; i = text.indexOf(needle, i + 1)) count++;
        return count;
    }

    /** True when importing {@code file} fails with a message containing {@code needle}. */
    private static boolean containsMessage(Path file, PlaylistStore store, String needle) {
        IOException ex = assertThrows(IOException.class,
                () -> PlaylistIo.importFile(file, store, DemoCatalog.songs()));
        return ex.getMessage() != null && ex.getMessage().contains(needle);
    }

    private static boolean containsColour(BufferedImage img, int rgb) {
        for (int y = 0; y < img.getHeight(); y += 2) {
            for (int x = 0; x < img.getWidth(); x += 2) {
                if ((img.getRGB(x, y) & 0xFFFFFF) == rgb) return true;
            }
        }
        return false;
    }

    /** Cheap perceptual fingerprint: hash of differing sampled pixels. */
    private static long pixels(BufferedImage img) {
        long hash = 17;
        for (int y = 0; y < img.getHeight(); y += 7) {
            for (int x = 0; x < img.getWidth(); x += 7) {
                hash = hash * 31 + (img.getRGB(x, y) & 0xFFFFFF);
            }
        }
        return hash;
    }
}
