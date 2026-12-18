package aura.service;

import aura.model.Song;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Random;

/**
 * Pure queue engine: ordering, shuffle, repeat and prev/next decisions.
 * No JavaFX, no I/O — fully unit-testable. PlaybackService owns one instance
 * and publishes its state; the UI never re-implements queue rules.
 *
 * <p>Terminology: a <em>logical index</em> is the position in the original
 * song list; the <em>play order</em> is the sequence actually traversed
 * (permuted when shuffle is on). {@code playPos} always points at the current
 * song inside the play order, so toggling shuffle keeps the current track.
 */
public final class PlayQueue {

    /** Repeat behaviour for automatic advance at end-of-media. */
    public enum RepeatMode { OFF, ALL, ONE }

    private final Random random;
    private List<Song> songs = List.of();
    private List<Integer> playOrder = List.of();
    private int playPos = -1;
    private boolean shuffle;
    private RepeatMode repeat = RepeatMode.OFF;

    public PlayQueue() { this(new Random()); }

    /** Deterministic queue for tests. */
    public PlayQueue(long seed) { this(new Random(seed)); }

    public PlayQueue(Random random) { this.random = Objects.requireNonNull(random, "random"); }

    // ------------------------------------------------------------- setup

    /** Replace the queue and start at {@code startIndex} (clamped). Honours current shuffle flag. */
    public void setSongs(List<Song> songs, int startIndex) {
        List<Song> copy = songs == null ? List.of() : List.copyOf(songs);
        this.songs = copy;
        if (copy.isEmpty()) {
            playOrder = List.of();
            playPos = -1;
            return;
        }
        int start = Math.max(0, Math.min(startIndex, copy.size() - 1));
        rebuildOrderKeeping(start);
        playPos = indexOfLogical(start);
    }

    public void clear() {
        songs = List.of();
        playOrder = List.of();
        playPos = -1;
    }

    // ------------------------------------------------------------- state

    public int size() { return songs.size(); }

    public boolean isEmpty() { return songs.isEmpty(); }

    /** Current song or null when empty. */
    public Song current() {
        if (playPos < 0 || playPos >= playOrder.size()) return null;
        return songs.get(playOrder.get(playPos));
    }

    /** Logical index of the current song, or -1. */
    public int currentIndex() {
        Song c = current();
        return c == null ? -1 : songs.indexOf(c);
    }

    public boolean isShuffle() { return shuffle; }

    public RepeatMode getRepeat() { return repeat; }

    /** Songs in the order they will actually play (useful for tests/UI). */
    public List<Song> playOrderSongs() {
        List<Song> out = new ArrayList<>(playOrder.size());
        for (int logical : playOrder) out.add(songs.get(logical));
        return out;
    }

    // ------------------------------------------------------------- moving

    /**
     * Automatic advance when a track ends. Respects repeat ONE (replays the
     * same song) and repeat ALL (wraps). Returns null when the queue is done
     * (repeat OFF past the last track) — the caller then marks COMPLETED.
     */
    public Song advanceOnTrackEnd() {
        if (songs.isEmpty() || playPos < 0) return null;
        if (repeat == RepeatMode.ONE) return current();
        if (playPos + 1 < playOrder.size()) {
            playPos++;
            return current();
        }
        if (repeat == RepeatMode.ALL) {
            playPos = 0;
            return current();
        }
        return null; // OFF: queue finished, position stays on the last track
    }

    /**
     * Manual Next (button/shortcut). Always advances; wraps at the end so the
     * button never feels dead, even with repeat OFF.
     * Returns null only when the queue is empty.
     */
    public Song next() {
        if (songs.isEmpty() || playPos < 0) return null;
        playPos = (playPos + 1) % playOrder.size();
        return current();
    }

    /** Manual Prev: moves backwards, wrapping to the last track at the start. */
    public Song prev() {
        if (songs.isEmpty() || playPos < 0) return null;
        playPos = (playPos - 1 + playOrder.size()) % playOrder.size();
        return current();
    }

    /** Jump to a logical index (queue list click). Keeps play order intact. */
    public Song jumpTo(int logicalIndex) {
        if (songs.isEmpty()) return null;
        int logical = Math.max(0, Math.min(logicalIndex, songs.size() - 1));
        int pos = indexOfLogical(logical);
        if (pos < 0) { // defensive: order lost track (e.g. after remove)
            rebuildOrderKeeping(logical);
            pos = indexOfLogical(logical);
        }
        playPos = pos;
        return current();
    }

    /** Append a song (Open File… / add-to-queue). Returns false for null/duplicate id. */
    public boolean add(Song song) {
        if (song == null) return false;
        for (Song s : songs) if (s.getId() != null && s.getId().equals(song.getId())) return false;
        int logical = songs.size();
        songs = new ArrayList<>(songs);
        songs.add(song);
        List<Integer> order = new ArrayList<>(playOrder);
        order.add(logical); // appended at the end of the play order in both modes
        playOrder = order;
        if (playPos < 0) playPos = order.size() - 1;
        return true;
    }

    /** Remove by logical index; the current track stays current if it survives. */
    public boolean remove(int logicalIndex) {
        if (logicalIndex < 0 || logicalIndex >= songs.size()) return false;
        Song wasCurrent = current();
        List<Song> next = new ArrayList<>(songs);
        next.remove(logicalIndex);
        songs = next;
        if (songs.isEmpty()) {
            playOrder = List.of();
            playPos = -1;
            return true;
        }
        int keep = wasCurrent == null ? 0 : songs.indexOf(wasCurrent);
        if (keep < 0) keep = Math.min(logicalIndex, songs.size() - 1);
        rebuildOrderKeeping(keep);
        playPos = indexOfLogical(keep);
        return true;
    }

    // ------------------------------------------------------------- modes

    /**
     * Toggle shuffle. Turning it on keeps the current track first and shuffles
     * the rest; turning it off restores natural order at the same track.
     */
    public void setShuffle(boolean on) {
        if (this.shuffle == on) return;
        this.shuffle = on;
        if (songs.isEmpty()) { playOrder = List.of(); playPos = -1; return; }
        int keep = currentIndex();
        rebuildOrderKeeping(keep < 0 ? 0 : keep);
        playPos = indexOfLogical(keep < 0 ? 0 : keep);
    }

    public void toggleShuffle() { setShuffle(!shuffle); }

    /** OFF → ALL → ONE → OFF. */
    public RepeatMode cycleRepeat() {
        repeat = switch (repeat) {
            case OFF -> RepeatMode.ALL;
            case ALL -> RepeatMode.ONE;
            case ONE -> RepeatMode.OFF;
        };
        return repeat;
    }

    public void setRepeat(RepeatMode mode) {
        repeat = mode == null ? RepeatMode.OFF : mode;
    }

    // ------------------------------------------------------------- helpers

    private void rebuildOrderKeeping(int keepLogical) {
        List<Integer> order = new ArrayList<>(songs.size());
        if (shuffle) {
            List<Integer> rest = new ArrayList<>();
            for (int i = 0; i < songs.size(); i++) if (i != keepLogical) rest.add(i);
            Collections.shuffle(rest, random);
            order.add(keepLogical);
            order.addAll(rest);
        } else {
            for (int i = 0; i < songs.size(); i++) order.add(i);
        }
        playOrder = order;
    }

    private int indexOfLogical(int logical) {
        for (int i = 0; i < playOrder.size(); i++) if (playOrder.get(i) == logical) return i;
        return -1;
    }
}
