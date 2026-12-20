package aura;

import aura.service.AboutText;
import aura.service.SessionPlanner;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Item 3 — Sessions: mood check-in presets, the honest summary line, and the
 * About disclaimer. The claim-word guard is the load-bearing test here — it
 * fails the build if anyone ever lets a health/therapeutic claim into the
 * presets or the About text.
 */
class SessionTests {

    /** Words no honest, non-medical copy in AURA may ever contain. */
    private static final Pattern CLAIM_WORDS = Pattern.compile(
            "(?i)\\b(clinically proven|cure[sd]?|treats?|heals?|relieves?|anxiety|"
                    + "depression|prescription|dosage|stress relief|boosts mood)\\b");

    private static void assertNoClaims(String where, String text) {
        assertNotNull(text, where + " must exist");
        assertFalse(text.isBlank(), where + " must not be blank");
        var m = CLAIM_WORDS.matcher(text);
        if (m.find()) {
            org.junit.jupiter.api.Assertions.fail(
                    where + " contains a claim word: '" + m.group() + "' in: " + text);
        }
    }

    // ------------------------------------------------------- session presets

    @Test void everyMoodOffersAtLeastTwoPresets() {
        for (String mood : SessionPlanner.MOODS) {
            List<SessionPlanner.Preset> presets = SessionPlanner.presets(mood);
            assertTrue(presets.size() >= 2, mood + " needs a real choice: " + presets.size());
            for (SessionPlanner.Preset p : presets) {
                assertNotNull(p.id(), "preset id");
                assertNotNull(p.label(), "preset label");
                assertTrue(p.studyMin() >= 1 && p.breakMin() >= 1,
                        "blocks are minutes ≥ 1: " + p);
            }
        }
    }

    @Test void presetIdsAreUniqueAcrossAllMoods() {
        Set<String> ids = new HashSet<>();
        for (String mood : SessionPlanner.MOODS) {
            for (SessionPlanner.Preset p : SessionPlanner.presets(mood)) {
                assertTrue(ids.add(p.id()), "duplicate preset id: " + p.id());
            }
        }
        assertEquals(2 * SessionPlanner.MOODS.size(), ids.size());
    }

    @Test void presetReasonsAreHonestDescriptions() {
        for (String mood : SessionPlanner.MOODS) {
            for (SessionPlanner.Preset p : SessionPlanner.presets(mood)) {
                assertNoClaims("reason of " + p.id(), p.reason());
                // A reason must describe the split itself, not promise effects.
                assertTrue(p.reason().contains(String.valueOf(p.studyMin()))
                                || p.reason().toLowerCase().contains("block")
                                || p.reason().toLowerCase().contains("split"),
                        "reason should describe the blocks: " + p.reason());
            }
        }
    }

    @Test void unknownOrNullMoodFallsBackInsteadOfDeadEnding() {
        List<String> focusedIds = SessionPlanner.presets("focused").stream()
                .map(SessionPlanner.Preset::id).toList();
        assertEquals(focusedIds, SessionPlanner.presets("warp-speed").stream()
                .map(SessionPlanner.Preset::id).toList());
        assertEquals(focusedIds, SessionPlanner.presets(null).stream()
                .map(SessionPlanner.Preset::id).toList());
        assertEquals(focusedIds, SessionPlanner.presets("  FOCUSED  ").stream()
                .map(SessionPlanner.Preset::id).toList(), "lookup trims + ignores case");
    }

    @Test void moodChipLabelsAllResolve() {
        assertEquals(List.of("Focused", "Calm", "Restless", "Tired"), SessionPlanner.MOODS);
        for (String mood : SessionPlanner.MOODS) {
            assertFalse(SessionPlanner.presets(mood).isEmpty(), "chip dead-end: " + mood);
        }
    }

    // ------------------------------------------------------- honest summaries

    @Test void zeroZeroSaysLessThanAMinute() {
        assertEquals("Stopped after less than a minute.",
                SessionPlanner.summaryLine(0, 0, 0, 0));
    }

    @Test void summaryOnlyReportsMeasuredNumbers() {
        assertEquals("2 cycles · 50 min focused",
                SessionPlanner.summaryLine(2, 50, 0, 0));
        assertEquals("1 cycle · 25 min focused · 1 note added · 1 task completed",
                SessionPlanner.summaryLine(1, 25, 1, 1));
        assertEquals("3 cycles · 75 min focused · 4 notes added · 2 tasks completed",
                SessionPlanner.summaryLine(3, 75, 4, 2));
    }

    @Test void zeroDeltasAreOmittedNotPadded() {
        String line = SessionPlanner.summaryLine(1, 25, 0, 0);
        assertFalse(line.contains("note"), line);
        assertFalse(line.contains("task"), line);
    }

    @Test void negativeDeltasAreClampedNeverInvented() {
        String line = SessionPlanner.summaryLine(1, -5, -3, -2);
        assertFalse(line.contains("-"), "no negative numbers leak out: " + line);
        assertTrue(line.contains("0 min focused"), line);
    }

    // ------------------------------------------------------- About + honesty

    @Test void disclaimerSaysPlainlyWhatAuraIsNot() {
        String d = AboutText.DISCLAIMER;
        assertTrue(d.contains("not a medical"), d);
        assertTrue(d.contains("no health or therapeutic claims"), d);
        assertTrue(d.contains("nothing in it is medical advice"), d);
        assertTrue(d.contains("count real time, nothing more"), d);
    }

    @Test void aboutNeverUploadsAndNeverClaims() {
        assertNoClaims("VERSION", AboutText.VERSION);
        assertNoClaims("ABOUT", AboutText.ABOUT);
        assertNoClaims("DISCLAIMER", AboutText.DISCLAIMER);
        assertTrue(AboutText.ABOUT.contains("no accounts, no uploads"), AboutText.ABOUT);
        assertTrue(AboutText.ABOUT.contains("data/"), AboutText.ABOUT);
    }

    @Test void disclaimerPointsToPeopleWhenUnwell() {
        // Honest boundaries: the app defers to professionals, never replaces them.
        assertTrue(AboutText.DISCLAIMER.contains("talk to a professional"),
                AboutText.DISCLAIMER);
        assertFalse(CLAIM_WORDS.matcher(AboutText.DISCLAIMER).find());
    }
}
