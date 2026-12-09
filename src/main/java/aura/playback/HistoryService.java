package aura.playback;

import aura.shared.Song;
import javafx.util.Duration;

/**
 * Shared history hook. The playback engine calls this ONLY after JavaFX confirms
 * actual playback started (MediaPlayer onPlaying), at most once per play session.
 */
public interface HistoryService {
    void recordStartedPlayback(Song song, Duration position);
}
