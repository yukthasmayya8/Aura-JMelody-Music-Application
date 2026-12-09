package aura.playback;

import aura.shared.Song;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** In-memory HistoryService: keeps a log of started playbacks and prints to console. */
public class InMemoryHistoryService implements HistoryService {

    public record Entry(Song song, Duration position) {}

    private final List<Entry> entries = new ArrayList<>();

    @Override
    public synchronized void recordStartedPlayback(Song song, Duration position) {
        entries.add(new Entry(song, position));
        System.out.println("[history] started: " + song + " at " + position);
    }

    public synchronized List<Entry> getEntries() {
        return Collections.unmodifiableList(new ArrayList<>(entries));
    }
}
