package aura.activity;

import java.util.List;

/**
 * A Draw Along lesson (pure logic — no JavaFX): one guide path plus the
 * honest one-line instruction shown under the lesson thumbnails.
 *
 * <p>Item 8 turns the four bare guide buttons into a lesson catalogue: the
 * Create page renders {@link #all()} as thumbnail cards, and every hint is a
 * real how-to line for that shape — nothing here is generated at runtime and
 * no lesson promises an outcome.
 */
public record Lesson(String id, String name, String hint, GuidePath path) {

    /** The full built-in lesson set — 6 traces, each with its own how-to line. */
    public static List<Lesson> all() {
        return List.of(
                new Lesson("wave", "Wave",
                        "Start at the left edge and ride two smooth swells — keep the pen moving with the beat.",
                        GuidePath.wave()),
                new Lesson("spiral", "Spiral",
                        "Begin at the centre and unwind outwards, letting each loop grow a little wider.",
                        GuidePath.spiral()),
                new Lesson("heart", "Heart",
                        "Dip down from the top notch, round the left lobe, and close the shape where you started.",
                        GuidePath.heart()),
                new Lesson("star", "Star",
                        "Walk the five points in order — a sharp turn at every other vertex.",
                        GuidePath.star()),
                new Lesson("loops", "Loops",
                        "Three cursive loops travelling right: loop up, cross, move on, repeat.",
                        GuidePath.loops()),
                new Lesson("zigzag", "Zigzag",
                        "Alternating peaks with hard turns — easy to trace, hard to keep on tempo.",
                        GuidePath.zigzag()));
    }
}
