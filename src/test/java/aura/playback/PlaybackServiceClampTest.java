package aura.playback;

import javafx.util.Duration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PlaybackServiceClampTest {

    @Test void volumeClampedToUnitRange() {
        assertEquals(0.0, PlaybackService.clampVolume(-0.5));
        assertEquals(1.0, PlaybackService.clampVolume(1.7));
        assertEquals(0.4, PlaybackService.clampVolume(0.4));
        assertEquals(0.0, PlaybackService.clampVolume(Double.NaN));
    }

    @Test void seekClampedToDuration() {
        Duration total = Duration.seconds(60);
        assertEquals(Duration.ZERO, PlaybackService.clampSeek(Duration.seconds(-5), total));
        assertEquals(Duration.seconds(30), PlaybackService.clampSeek(Duration.seconds(30), total));
        assertEquals(total, PlaybackService.clampSeek(Duration.seconds(999), total));
        assertEquals(Duration.ZERO, PlaybackService.clampSeek(null, total));
        assertEquals(Duration.ZERO, PlaybackService.clampSeek(Duration.seconds(5), Duration.ZERO));
        assertEquals(Duration.ZERO, PlaybackService.clampSeek(Duration.seconds(5), Duration.UNKNOWN));
    }
}
