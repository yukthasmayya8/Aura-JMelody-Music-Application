package aura.shared;

import aura.demo.DemoAudioGenerator;
import aura.demo.DemoCatalog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SongAndDemoTest {

    @Test void moodsAreDefensivelyCopiedAndNeverNull() {
        List<String> moods = new ArrayList<>(List.of("Calm"));
        Song s = Song.builder("1", "T").moods(moods).build();
        moods.add("Happy");
        assertEquals(List.of("Calm"), s.getMoods());
        assertThrows(UnsupportedOperationException.class, () -> s.getMoods().add("X"));
        assertEquals(List.of(), Song.builder("2", "U").build().getMoods());
        assertEquals(List.of(), Song.builder("3", "V").moods(null).build().getMoods());
    }

    @Test void equalityById() {
        assertEquals(Song.builder("same", "A").build(), Song.builder("same", "B").build());
        assertNotEquals(Song.builder("a", "A").build(), Song.builder("b", "A").build());
    }

    @Test void demoWavsAreGeneratedAndNonTrivial(@TempDir Path tmp) throws Exception {
        Path dir = tmp.resolve("demo");
        List<Path> files = DemoAudioGenerator.generateAll(dir);
        assertEquals(4, files.size());
        for (Path f : files) {
            assertTrue(Files.isRegularFile(f), f.toString());
            // 22050 Hz * 2 bytes/sample * ~8s minimum -> comfortably above header-only
            assertTrue(Files.size(f) > 200_000, f + " size=" + Files.size(f));
            byte[] head = Files.readAllBytes(f);
            assertEquals('R', (char) head[0]);
            assertEquals('W', (char) head[8]);
        }
        // Idempotent: second call reuses the same files.
        assertEquals(files, DemoAudioGenerator.generateAll(dir));
    }

    @Test void demoCatalogCoversThemesAndPointsAtFiles(@TempDir Path tmp) throws Exception {
        DemoAudioGenerator.generateAll(tmp);
        List<Song> songs = DemoCatalog.songs(tmp);
        assertEquals(4, songs.size());
        assertEquals("calm", songs.get(0).getThemeKey());
        assertEquals("energetic", songs.get(1).getThemeKey());
        assertEquals("focus", songs.get(2).getThemeKey());
        assertEquals("happy", songs.get(3).getThemeKey());
        for (Song s : songs) assertTrue(Files.isRegularFile(Path.of(s.getLocalCachePath())), s.getTitle());
    }
}
