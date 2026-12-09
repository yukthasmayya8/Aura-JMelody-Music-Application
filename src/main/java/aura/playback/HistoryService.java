package aura.playback;

import aura.shared.Song;
import javafx.util.Duration;

/**
 * Shared history hook. The playback engine calls this ONLY after JavaFX confirms
 * actual playback started (MediaPlayer onPlaying), at most once per play session.
 * The integrated app binds this to the team's real HistoryService (Recently Played).
 */
public interface HistoryService {
    void recordStartedPlayback(Song song, Duration position);
}
