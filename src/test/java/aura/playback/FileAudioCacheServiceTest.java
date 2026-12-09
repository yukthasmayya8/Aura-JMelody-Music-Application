package aura.playback;

import aura.shared.CacheStatus;
import aura.shared.Song;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class FileAudioCacheServiceTest {

    @Test void localCachedFileIsUsedDirectly(@TempDir Path tmp) throws Exception {
        Path f = tmp.resolve("song.wav");
        Files.write(f, new byte[]{1, 2, 3, 4});
        FileAudioCacheService svc = new FileAudioCacheService(tmp.resolve("cache"));
        Song s = Song.builder("a", "Local").localCachePath(f.toString()).build();
        assertEquals(f.toFile(), svc.resolve(s));
        assertEquals(CacheStatus.CACHED, s.getCacheStatus());
        assertTrue(svc.getCachedFile(s).isPresent());
    }

    @Test void remoteWithoutPermissionIsRefused(@TempDir Path tmp) {
        FileAudioCacheService svc = new FileAudioCacheService(tmp.resolve("cache"));
        Song s = Song.builder("b", "Remote")
                .sourceUrl("https://example.invalid/track.mp3")
                .downloadPermitted(false).build();
        IOException ex = assertThrows(IOException.class, () -> svc.resolve(s));
        assertTrue(ex.getMessage().contains("cannot be downloaded"), ex.getMessage());
        assertEquals(CacheStatus.NOT_PERMITTED, s.getCacheStatus());
    }

    @Test void missingFileWithNoSourceFailsWithReadableMessage(@TempDir Path tmp) {
        FileAudioCacheService svc = new FileAudioCacheService(tmp.resolve("cache"));
        Song s = Song.builder("c", "Missing").localCachePath(tmp.resolve("nope.wav").toString()).build();
        IOException ex = assertThrows(IOException.class, () -> svc.resolve(s));
        assertTrue(ex.getMessage().toLowerCase().contains("not found"), ex.getMessage());
    }

    @Test void nullSongFails(@TempDir Path tmp) {
        FileAudioCacheService svc = new FileAudioCacheService(tmp);
        assertThrows(IOException.class, () -> svc.resolve(null));
    }
}
