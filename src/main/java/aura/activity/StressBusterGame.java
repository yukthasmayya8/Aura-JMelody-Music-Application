package aura.activity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Stress Buster (pure logic, Item 2): soft bubbles rise from the bottom of a
 * pond while the music plays; a tap pops the bubble under your finger. There
 * is no fail state — a bubble that floats off the top simply counts as
 * "floated away", which is the whole point of the exercise. The clock only
 * advances while the shared service is PLAYING (the pond waits with the
 * music), exactly like the other Relax games. No JavaFX here — unit-testable.
 */
public final class StressBusterGame {

    /** Seconds between spawns. */
    public static final double SPAWN_EVERY_SEC = 0.85;
    /** Never more than this many bubbles on screen at once. */
    public static final int MAX_LIVE = 10;
    /** Logical canvas size (matches the Canvas the view creates). */
    public static final double WIDTH = 760;
    public static final double HEIGHT = 300;

    /** An immutable bubble: position, size and rise speed. */
    public record Bubble(double x, double y, double radius, double speed) {}

    private final List<Bubble> bubbles = new ArrayList<>();
    private double elapsed;
    private double sinceSpawn;
    private int spawnCount;
    private int popped;
    private int floated;

    /** Start a fresh pond (called when the section is opened). */
    public void reset() {
        bubbles.clear();
        elapsed = 0;
        sinceSpawn = 0;
        spawnCount = 0;
        popped = 0;
        floated = 0;
    }

    /**
     * Advance the pond by {@code dt} seconds: spawn on the cadence, move every
     * bubble up, remove the ones that floated off the top (counted, never a
     * penalty). Non-positive dt is ignored.
     */
    public void update(double dt) {
        if (dt <= 0 || Double.isNaN(dt)) return;
        elapsed += dt;
        sinceSpawn += dt;
        while (sinceSpawn >= SPAWN_EVERY_SEC) {
            sinceSpawn -= SPAWN_EVERY_SEC;
            spawn();
        }
        for (int i = bubbles.size() - 1; i >= 0; i--) {
            Bubble b = bubbles.get(i);
            double y = b.y - b.speed() * dt;
            if (y + b.radius() < 0) {
                bubbles.remove(i);
                floated++;
            } else {
                bubbles.set(i, new Bubble(b.x(), y, b.radius(), b.speed()));
            }
        }
    }

    /**
     * Pop the topmost bubble under the point (newest drawn last, so a tap
     * pops what the eye sees on top). Returns true when something popped.
     */
    public boolean tap(double x, double y) {
        for (int i = bubbles.size() - 1; i >= 0; i--) {
            Bubble b = bubbles.get(i);
            if (Math.hypot(x - b.x(), y - b.y()) <= b.radius() * 1.15) {
                bubbles.remove(i);
                popped++;
                return true;
            }
        }
        return false;
    }

    private void spawn() {
        if (bubbles.size() >= MAX_LIVE) return; // cap honoured; the interval is consumed
        int i = spawnCount++;
        double x = 60 + (i * 173) % (int) (WIDTH - 120); // deterministic spread, never clipped
        double radius = 20 + (i % 4) * 7;               // 20–41 px
        double speed = 26 + (i % 5) * 9;                // 26–62 px/s
        bubbles.add(new Bubble(x, HEIGHT + radius, radius, speed));
    }

    // ------------------------------------------------------------- observable

    /** Live bubbles, newest last (the view renders them in this order). */
    public List<Bubble> bubbles() {
        return Collections.unmodifiableList(bubbles);
    }

    public int getLive() { return bubbles.size(); }
    public int getPopped() { return popped; }
    public int getFloated() { return floated; }
    public double getElapsed() { return elapsed; }
}
