package aura.playback;

import aura.shared.Song;
import javafx.concurrent.Task;

import java.io.File;
import java.util.Optional;

/**
 * Shared cache-first audio resolution. Implementations must never download a
 * track unless the Song permits it, and the returned Task runs off the FX thread.
 */
public interface AudioCacheService {

    /** Already-available local file for this song, if any (no download). */
    Optional<File> getCachedFile(Song song);

    /** Async resolution: local hit, file: URL, or permitted http(s) download. */
    Task<File> resolveTask(Song song);
}
