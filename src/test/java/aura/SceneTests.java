package aura;

import aura.service.AmbientScenes;
import aura.service.AmbientScenes.Scene;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Item 4 — Ambient scenes: the six-scene registry, the reduce-motion policy
 * and the pure particle drift that both Canvas renderers draw from. The
 * claim-word guard keeps the scene copy decoration-only, exactly like
 * SessionTests keeps the session copy honest.
 */
class SceneTests {

    /** Words no honest, non-medical copy in AURA may ever contain. */
    private static final Pattern CLAIM_WORDS = Pattern.compile(
            "(?i)\\b(clinically proven|cure[sd]?|treats?|heals?|relieves?|anxiety|"
                    + "depression|prescription|dosage|stress relief|boosts mood)\\b");

    private static final Pattern HEX = Pattern.compile("^#[0-9a-fA-F]{6}$");

    // ------------------------------------------------------------- registry

    @Test void exactlySixScenesWithUniqueIds() {
        List<Scene> all = AmbientScenes.all();
        assertEquals(6, all.size(), "the spec promises six ambient scenes");
        Set<String> ids = new HashSet<>();
        for (Scene s : all) assertTrue(ids.add(s.id()), "duplicate scene id: " + s.id());
    }

    @Test void sceneCopyIsPresentAndClaimFree() {
        for (Scene s : AmbientScenes.all()) {
            assertFalse(s.name().isBlank(), s.id() + " needs a name");
            assertFalse(s.hint().isBlank(), s.id() + " needs a hint");
            assertFalse(s.name().toLowerCase().contains("therapy"), s.name());
            var m = CLAIM_WORDS.matcher(s.name() + " — " + s.hint());
            if (m.find()) {
                org.junit.jupiter.api.Assertions.fail(
                        s.id() + " contains a claim word: '" + m.group() + "'");
            }
        }
    }

    @Test void palettesAreRealHexColours() {
        for (Scene s : AmbientScenes.all()) {
            assertTrue(s.palette().size() >= 3, s.id() + " needs a real palette");
            for (String c : s.palette()) {
                assertTrue(HEX.matcher(c).matches(), s.id() + " has an invalid colour: " + c);
            }
        }
    }

    @Test void motionParametersAreReal() {
        for (Scene s : AmbientScenes.all()) {
            assertTrue(s.particles() >= 1, s.id() + " must draw something");
            assertTrue(s.speed() > 0, s.id() + " must be able to move");
            assertNotEquals(0L, s.seed(), s.id() + " needs a real seed");
        }
    }

    @Test void unknownSceneFallsBackToFirstInsteadOfThrowing() {
        Scene first = AmbientScenes.all().get(0);
        assertEquals(first, AmbientScenes.byId("no-such-scene"));
        assertEquals(first, AmbientScenes.byId(null));
        assertEquals(first, AmbientScenes.byId("  "));
        assertEquals(0, AmbientScenes.index("nope"));
    }

    @Test void nextIdCyclesThroughAllSixAndWraps() {
        String id = AmbientScenes.all().get(0).id();
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 6; i++) {
            id = AmbientScenes.nextId(id);
            assertTrue(seen.add(id), "cycle repeated at " + id);
        }
        assertEquals(AmbientScenes.all().get(0).id(), id, "the cycle must wrap home");
    }

    @Test void indexAndByIdAgreeForEveryScene() {
        List<Scene> all = AmbientScenes.all();
        for (int i = 0; i < all.size(); i++) {
            assertEquals(i, AmbientScenes.index(all.get(i).id()));
            assertEquals(all.get(i), AmbientScenes.byId(all.get(i).id().toUpperCase()));
        }
    }

    // ------------------------------------------------------ reduce motion

    @Test void reduceMotionTurnsAnimationOff() {
        assertTrue(AmbientScenes.animate(false), "default: the scene moves");
        assertFalse(AmbientScenes.animate(true), "Reduce motion: one still frame");
    }

    // ------------------------------------------------------------ drift

    @Test void positionsAreFiniteAndInsideTheUnitSquare() {
        double[] times = { 0, 1.5, 90.25 };
        for (Scene s : AmbientScenes.all()) {
            for (int i = 0; i < s.particles(); i++) {
                for (double t : times) {
                    double x = AmbientScenes.xAt(s, i, t);
                    double y = AmbientScenes.yAt(s, i, t);
                    assertTrue(Double.isFinite(x) && Double.isFinite(y),
                            s.id() + "[" + i + "]@" + t + " must be finite");
                    assertTrue(x >= 0 && x <= 1, s.id() + "[" + i + "] x=" + x);
                    assertTrue(y >= 0 && y <= 1, s.id() + "[" + i + "] y=" + y);
                }
            }
        }
    }

    @Test void sameInputsAlwaysGiveTheSamePosition() {
        for (Scene s : AmbientScenes.all()) {
            for (int i = 0; i < s.particles(); i++) {
                assertEquals(AmbientScenes.xAt(s, i, 7.25), AmbientScenes.xAt(s, i, 7.25));
                assertEquals(AmbientScenes.yAt(s, i, 7.25), AmbientScenes.yAt(s, i, 7.25));
            }
        }
    }

    @Test void timeReallyMovesEveryParticle() {
        // yAt drifts linearly with time (speed > 0), so a later time can never
        // land on the same pixel — a "still" scene would fail this test.
        for (Scene s : AmbientScenes.all()) {
            for (int i = 0; i < s.particles(); i++) {
                assertNotEquals(AmbientScenes.yAt(s, i, 0), AmbientScenes.yAt(s, i, 1.5),
                        s.id() + "[" + i + "] must drift with time");
            }
        }
    }

    @Test void particlesSpreadAcrossTheWholeFrame() {
        // With 0..n indices the base positions must not all clump together.
        for (Scene s : AmbientScenes.all()) {
            double minX = 1, maxX = 0, minY = 1, maxY = 0;
            for (int i = 0; i < s.particles(); i++) {
                double x = AmbientScenes.xAt(s, i, 0);
                double y = AmbientScenes.yAt(s, i, 0);
                minX = Math.min(minX, x);
                maxX = Math.max(maxX, x);
                minY = Math.min(minY, y);
                maxY = Math.max(maxY, y);
            }
            if (s.particles() > 1) {
                assertTrue(maxX - minX > 0.05, s.id() + " spreads horizontally");
                assertTrue(maxY - minY > 0.05, s.id() + " spreads vertically");
            }
        }
    }
}
