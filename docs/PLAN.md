# AURA Companion Edition — Implementation Plan

> **Product thesis:** people rarely watch a music app while listening. AURA
> becomes a *companion* beside the music: eyes open → always-on-top Companion
> Dock (notes, tasks, focus timer); eyes closed → near-black Relax mode where
> the music itself guides breathing; all ages → Easy / Kids / Travel modes and
> themes. **Pitch:** *"Other apps play music. AURA plays music and looks after
> you while it plays."* Every decision below serves this thesis.

---

## STEP 0 — Verification record (2026-12-20)

| Check | Result |
| --- | --- |
| Code + `git log` read | 6 phases shipped (`4a49934`), catalogue commit `8e41e2b`; nav = 7 buttons in `AuraPlayerApp`; activities in `PlayDoView`; `org.json` imported nowhere |
| `mvn clean test` (clean build, JDK 21 / JavaFX 21) | **156 / 156 tests green, BUILD SUCCESS** |
| Every page opened with `mvn javafx:run` (`--page=…` flags) | table below |
| Audible playback | heard locally in earlier sessions; spectrum bars move with audio |
| Not verifiable here | TLS trust on other JDK/networks, jpackage installer, GitHub Actions on push, any mobile build |

### Page walk (`--page` launch flag, real window captured)

All 11 states: AURA window bound (1343×972), app started, **no application
exceptions in any launch log**, active-nav cyan row pixel-verified:

| Page | State |
| --- | --- |
| home | ✅ nav 147–226 (Home active) |
| player | ✅ nav 208–256 (Player active) |
| journey | ✅ nav 269–317 (Journey active, demo journey generated) |
| library | ✅ nav 391–439 (Library active) |
| gallery | ✅ nav 452–500 (Artwork active) |
| listening | ✅ nav 513–561 (Listening active) |
| playdo (Sketch Studio) | ✅ nav 330–378 (Play & Do active) |
| playdo `--activity=along` | ✅ nav 330–378 + Draw Along guide rendered |
| playdo `--game=beat` | ✅ nav 330–378 |
| playdo `--game=ripple` | ✅ nav 330–378 |
| playdo `--game=garden` | ✅ nav 330–378 |

---

## STEP 1 — Page & feature inventory (KEEP / MERGE / REMOVE)

### Current pages (nav indices from `AuraPlayerApp`)

| Current page / feature | Decision | Reason |
| --- | --- | --- |
| **Home** (hero, search, mood chips, Stretch Me, song cards) | **KEEP** | landing pad; gains the mood check-in row |
| **Player / Now Playing** (Live Aura, transport, focus, fingerprint, queue) | **KEEP** | core of the thesis; dock mirrors its controls |
| **Mood Journey** | **KEEP → move under Relax** | a calming flow; belongs to Relax, not top-level nav |
| **Play & Do → Sketch Studio** | **KEEP → Create** | creation tool, not a game |
| **Play & Do → Draw Along** | **KEEP → Create** | creation tool; gets the 2.0 upgrade |
| **Play & Do → Breathing** | **KEEP → Relax** | superseded/extended by Relax's Breathing Volume |
| **Play & Do → Beat Catcher / Ripple Pond / Mood Garden** | **KEEP → Relax › Unwind** | games live under Unwind per spec |
| **Play & Do → Memory Rhythm** | **MERGE → Relax › Unwind** | it is a game; keeps its tests, moves home |
| **Play & Do → Song Quiz** | **REMOVE** | depends on the currently playing song, weakest fit with the companion thesis, no dedicated tests; its mood-suggestion strings are updated, nothing test-side is deleted |
| **My Library** (Favourites, Recently Played, playlists, notes) | **KEEP** | gains My Music import + filter chips |
| **My Artwork** (sketch gallery) | **KEEP → Create › My Artwork** | output of Sketch Studio |
| **My Listening** (streaks, 7-day chart, daily challenge) | **KEEP → Insights** | renamed; absorbs Daily Challenge |
| **Daily Challenge** | **MERGE → Insights** | single place for stats + goals |
| **Focus Session** (on Player) | **KEEP → Companion + Sessions** | 25/5 pomodoro lives with the dock; summary shows notes/tasks/focus minutes |
| **Fingerprint Poster** | **KEEP** | signature feature of Now Playing |
| **Stretch Me** | **KEEP** | feeds Sessions' honest reasons |

### New navigation (max 8)

| # | Nav item | Contains |
| --- | --- | --- |
| 0 | **Home** | hero, mood check-in → Session starter, search, Stretch Me, song cards |
| 1 | **Now Playing** | current player page (Live Aura, fingerprint, queue, seek + Moment Pin markers) |
| 2 | **Library** | Favourites, Recently Played, playlists, **My Music** folder import, filter chips |
| 3 | **Relax** | Mood Journey, Breathing Volume, Wind-down timer, Stress Buster, **Unwind** (Beat Catcher, Ripple Pond, Mood Garden, Memory Rhythm), ambient scene picker |
| 4 | **Create** | Sketch Studio, Draw Along 2.0, My Artwork |
| 5 | **Companion** | Quick notes (search/tag/edit/export), tasks, Moment Pins, dock toggle, focus timer + summary |
| 6 | **Insights** | My Listening stats + streaks + 7-day chart + Daily Challenge (merged) |
| 7 | **Settings** | themes, Easy/Kids/Travel modes, font scale, accessibility, reduce motion, phone preview, backup/restore, Credits & Licences, About |

Old → new mapping: `0 Home→0`, `1 Player→1`, `2 Journey→Relax`, `3 Play&Do→ split (Create + Relax›Unwind)`, `4 Library→2`, `5 Gallery→Create`, `6 Listening→6`, new: Companion(5), Settings(7).

---

## STEP 2 — Item 2 record: Relax Mode + navigation restructure (2026-12-20)

**Nav is now 7 buttons** (Settings arrives with Item 5): `0 Home · 1 Player ·
2 My Library · 3 Relax · 4 Create · 5 Companion · 6 Insights`. Play & Do was
dissolved: Sketch Studio + Draw Along + My Artwork → **Create**, the four
music games → **Relax › Unwind**, the old breathing circle superseded by
**Breathing Volume**, Song Quiz removed (per STEP 1 decisions).

| Page / section | Contents |
| --- | --- |
| Relax › Mood Journey | `MoodJourneyView` embedded (generate/play a mood-to-mood queue) |
| Relax › Breathe | Breathing Volume: 4-4 / box / 4-7-8; the shared volume swells with the phase (floor 55%); refuses to start while a focus session or wind-down owns the volume and says why |
| Relax › Wind down | 15/30/45/60-min sleep timer on the ONE service; continues if you leave the page |
| Relax › Stress Buster | bubble pond (`StressBusterGame`): taps pop, floats are never a fail state, clock waits for PLAYING |
| Relax › Unwind | Memory Rhythm, Beat Catcher, Ripple Pond, Mood Garden + "✦ Match my mood" |
| Relax mode | near-black full-window overlay, auto-hides chrome after 4 s stillness, Esc/exit leaves, breathing drives the circle |
| Create › Sketch Studio | tools/palette/undo-redo/save PNG (moved unchanged) |
| Create › Draw Along | trace guides, pace dot only moves while PLAYING |
| Create › My Artwork | gallery of saved sketches |

**Volume-writer invariant:** exactly one writer at a time — focus session,
wind-down fade, or breathing; each refuses/stop-with-reason when another owns
it. Manual volume changes re-base the breath ceiling (`FocusTimer` contract).

**Timers stop on leave:** leaving Relax stops breathing (volume restored),
the stress pond and the games; leaving Create stops the Draw Along pace dot;
`stop()` on window close disposes overlay, breathing, focus and the dock.
The wind-down deliberately keeps running — it belongs to the music.

**Files:** new `service/BreathingPatterns`, `service/BreathingTimer`,
`activity/StressBusterGame`, `activity/StudioView`, `activity/UnwindView`,
`ui/RelaxView`, `ui/CreateView`, `ui/RelaxOverlay`; deleted
`activity/PlayDoView`; `AuraPlayerApp` rewired (pages, nav, flags
`--section=`, `--relaxmode`, `--page=relax|create` aliases).

**Verification (2026-12-20):** `mvn clean test` → **190 / 190 green, BUILD
SUCCESS** (18 new `RelaxTests`); 15 real-window screenshots pixel-verified
(active-nav row, section chip start-x, near-black fraction):

| Shot | Pixel check |
| --- | --- |
| home (7 buttons) | ✅ nav active 147–226 (Home) |
| click Relax from home | ✅ active nav 330–376 (Relax) after real mouse click |
| relax journey / breathe / wind / stress / unwind | ✅ nav 330–378 + chip start-x 281 / 441 / 549 / 685 / 833 |
| `--game=beat` / `ripple` / `garden` | ✅ nav Relax; canvas cyan bars / rings / 263 green plant px |
| `--relaxmode` | ✅ 92 % near-black with breathing chrome awake (auto-hide verified by first capture: 100 % black after 4 s) |
| create sketch / along / artwork | ✅ nav active 392–438 (Create); palette greens, guide cyan |
| launch logs | ✅ no application exceptions (only benign force-kill Maven errors) |

---

## STEP 3 — Item 5 record: Settings (2026-12-20)

**Nav is now 8 buttons:** `0 Home · 1 Player · 2 My Library · 3 Relax ·
4 Create · 5 Companion · 6 Insights · 7 Settings` (`--page=settings|prefs|options`).

| Section | What it really does |
| --- | --- |
| Appearance | 8 swatches — **Auto + 7 theme keys**; clicking a swatch pins it on the one shared `ThemeController` (`setPinnedTheme`), Auto unpins and the song decides again |
| Mode | Normal / Easy / Kids / Travel chips, one at a time, with a live "N of M tracks listed" count and an honest per-mode description |
| Font size | 80–150 % slider; `root` is laid out at scene/scale and rendered at scale, so text+layout zoom together while the window keeps its size (pages reflow, never clip); Easy Mode floors the effective scale at 110 % |
| Accessibility | Reduce motion stops the Live Aura animation and makes theme changes instant swaps; breathing guidance and the games keep moving — they are content, not decoration |
| Phone preview | pages area becomes a 390 × 844 frame (explicit min so the frame really is phone-wide, rounded clip so wider children cannot bleed); the navigation stays outside the frame |
| footer | "Saved automatically to data/settings.json · nothing leaves this device" |

**Persistence:** `SettingsStore` → `data/settings.json`, every value validated
(theme keys, modes, font clamped 0.80–1.50); a corrupt file is kept as
`settings.invalid`, defaults load, and the warning is surfaced — never silent.

**Kids Mode = verified PD subset only** — `isKidFriendly` accepts
"public domain" / "cc0" / "pd mark" in the licence string (CC BY / NC / ND
excluded). `filterFor` lists it, `trackPolicy` gates the ONE `PlaybackService`
at `startTrack` entry: publishes the reason as an error message and touches
nothing else (no state change, the playing track is never stopped by the gate
itself). Library favourites are not hidden — they are blocked at playback with
the same written reason.

**Travel Mode = offline** — listing prefers the cached predicate and
`FileAudioCacheService.setOfflineMode(true)` refuses network hops in
`resolve()` (local files and cache hits still resolve; the IOException message
names Travel Mode).

**Easy Mode** = bigger nav padding/font on every `showPage` + the font floor.
**Mode changes** re-filter the shared queue in place (views hold it by
reference; `PlayerView` gets `setQueue` again), refresh Home (with honest
empty-state hints: "no downloaded tracks yet", "no public-domain tracks — AURA
never fakes a kids catalogue"), and stop the current track only if the new
mode forbids it, with a written reason.

**Files:** new `store/SettingsStore`, `ui/SettingsView`; `theme/ThemeService`
gained `byKey()/keys()` + `ThemeController.setPinnedTheme`; `PlaybackService`
gained `setTrackPolicy`; `FileAudioCacheService` gained offline mode;
`PlayerView`/`RelaxOverlay` gained reduce-motion hooks; `HomeView` gained
`refreshCatalogue()/setEmptyHint`; `AuraPlayerApp` wired (8th nav, page #7,
`fitRoot` scale transform, phone-preview `centerWrap`, `modeChanged`
consumer). Demo-only launch flags `--mode= --theme= --font= --phone` apply to
one run and never rewrite the saved file.

**Verification (2026-12-20):** `mvn clean test` → **204 / 204 green, BUILD
SUCCESS** (14 new `SettingsTests`); 9 real-window screenshots pixel-verified:

| Shot | Pixel check |
| --- | --- |
| i5-settings | ✅ nav active 574–622 (Settings, 8th); 8 swatches on ONE row (x304–1231); Auto border x304–408 |
| i5-theme `--theme=classical` | ✅ selected border moved to swatch index 3 (x658–762); status line text changed |
| i5-kids / i5-travel | ✅ nav 598; chip selection + description + count lines changed (diff vs default) |
| i5-easy `--mode=easy` | ✅ Home active; nav button 68 px tall vs 46 px default |
| i5-font `--font=1.35` | ✅ Home active; nav 62 px = 46 × 1.35 (zoom is real) |
| i5-phone `--phone` | ✅ cyan frame borders 487 px apart = 390 logical @1.25 scale; page content clipped to the frame |
| i5-playertheme vs i5-playerdefault | ✅ player accent cyan when Auto, gone when Classical is pinned (pin reaches the player) |
| launch logs | ✅ no application exceptions (only benign force-kill Maven errors) |

---

## STEP 4 — Item 3 record: Sessions (2026-12-20)

**Home gained a "Session starter" section:** four mood chips —
`Focused · Calm · Restless · Tired` — each showing two preset cards
(a real study/break split), a status line, and a **Companion →** button.
A preset starts the ONE `FocusTimer` the app already owns (the same timer the
Companion Dock drives); starting a second session while one runs is refused
with a written reason, never a silent no-op.

| Section | What it really does |
| --- | --- |
| Mood chips | 4 chips from `SessionPlanner.MOODS`; picking one rebuilds its two preset cards below; an unknown/null mood falls back to the Focused set instead of dead-ending |
| Preset cards | `SessionPlanner.presets(mood)` — ids unique across all moods, minutes ≥ 1, and every `reason` describes what the split does *inside AURA* ("short blocks are easier to start") — never what it does for body or mind |
| Status line | idle → "pick a mood, then a preset" / running → "Focus session running — Study 15:00" / stopped → the honest summary; the running listener updates it live |
| About card (Settings) | `AboutText.VERSION/ABOUT/DISCLAIMER` is the single source of truth: what AURA is, that nothing leaves the device, and plainly what it is **not** ("not a medical, health or wellness device … no health or therapeutic claims … talk to a professional, not to AURA") |

**Honest summaries — `FocusTimer.Ledger`:** the timer takes a
`setLedger(supplier)` snapshot of the local quick-notes/tasks counts when a
session **starts**, and diffs them when it **stops** (clamped ≥ 0, so a
mid-session delete can never report negative work). The summary text is built
by `SessionPlanner.summaryLine(cycles, focusMinutes, notesAdded,
tasksCompleted)`: `0/0` → "Stopped after less than a minute.", zero deltas are
omitted entirely — only numbers the timer and the stores actually measured
can appear.

**Demo-only launch flags (never persisted):** `--session=<mood>` preselects
the check-in, `--sessionstart=<mood>` also starts preset #1, and
`--sessionstop=<mood>` starts then stops immediately so the honest
"less than a minute" summary can be photographed.

**Files:** new `service/SessionPlanner`, `service/AboutText`,
`test/SessionTests`; `FocusTimer` gained `Ledger`/`setLedger` + start snapshot
/ stop diff; `HomeView` gained the section (`selectMood`, `rebuildPresets`,
`startPreset`, `refreshSessions`, `preselectMood`, `startFirstPreset`);
`SettingsView` gained `aboutCard()`; `AuraPlayerApp` wired the ledger, the
8-arg `HomeView`, `refreshSessions()` on Home show, and the session flags.

**Verification (2026-12-20):** `mvn clean test` → **216 / 216 green, BUILD
SUCCESS** (+12 new `SessionTests`, including a claim-word regex guard that
fails the build if any health/therapeutic claim word appears in user-facing
copy); 5 real-window screenshots pixel-verified:

| Shot | Pixel check |
| --- | --- |
| i3-home | ✅ nav active rows 148–194 (Home, center 171); Session starter section present |
| i3-mood | ✅ nav 171; home-vs-mood image diff shows real check-in/preset content changes |
| i3-started `--sessionstart=restless` | ✅ nav 171; Restless selected, both presets, "Focus session running — Study 15:00" |
| i3-stopped `--sessionstop=restless` | ✅ nav 171; honest "Stopped after less than a minute." summary |
| i3-about `--page=settings` + wheel-down | ✅ nav active 574–622 (Settings, 8th); About card with the disclaimer visible |
| launch logs | ✅ no application exceptions (only benign force-kill Maven errors) |

---

## STEP 5 — Item 4 record: Ambient Scenes + Visual Mode (2026-12-24)

**Relax gained a 6th section, "Scenes":** six ambient Canvas visuals —
`Aurora Drift · Rain on Glass · Ocean Swell · Starfield · Ember Drift ·
Morning Mist` — each pure decoration over the music: scenes only read the
shared `PlaybackService` page state, never touch playback or volume, and one
`AnimationTimer` runs at a time (the preview suspends while fullscreen
Visual Mode is open and resumes when it closes).

| Section | What it really does |
| --- | --- |
| Scene registry | `AmbientScenes` — pure Java (no JavaFX): the six scenes as palette/particles/speed/seed records, `byId` fallback for unknown ids, `nextId` cycle, `animate(reduceMotion)` policy, and deterministic `xAt`/`yAt` drift (same scene+index+time always the same position; two different times never equal — the tests prove motion is real) |
| Preview (Relax › Scenes) | `AmbientSceneCanvas` — StackPane + Canvas; `activate()`/`deactivate()` bracket the section's visibility so the timer never outlives the view; chip click switches scene and caption |
| Fullscreen Visual Mode | `VisualModeOverlay` — the same renderer fullscreen on the existing stage (no second window): centered chrome (scene name, song line, 6-chip picker, exit button) auto-hides after 4 s of stillness, any mouse move/press wakes it, Esc or the exit button leaves, `setOnHidden` resumes the preview |
| Reduce motion (Settings) | `AmbientScenes.animate(false)` → one still frame, timer never starts; toggled live via `refreshMotion()`; fades drop too |
| Canvas sizing fix | JavaFX `Canvas` is **not resizable** — `Node.resize()`/`resizeRelocate()` are no-ops for it (verified in jshell: `canvas.resize(100,50)` leaves `getWidth()==0`), so `layoutChildren()` sets the Canvas `width`/`height` **properties**; before this fix the preview drew nothing (blank backdrop) |

**Demo-only launch flags (never persisted):** `--section=scenes` (alias
`--page=scenes`) opens the section, `--visual[=scene]` opens fullscreen
Visual Mode on a named scene — used for the screenshots below.

**Files:** new `service/AmbientScenes`, `ui/AmbientSceneCanvas`,
`ui/VisualModeOverlay`, `test/SceneTests`; `RelaxView` gained the `scenes`
section + `suspendScenes`/`sceneId`/`refreshMotion` lifecycle;
`AuraPlayerApp` wired `--visual[=scene]`, the open-visual runnable and
`dispose()` on window close.

**Verification (2026-12-24):** `mvn clean test` → **228 / 228 green, BUILD
SUCCESS** (+12 new `SceneTests`: registry completeness, unknown-id fallback,
cycle, reduce-motion policy, deterministic drift, motion provably changes);
3 real-window screenshots pixel-verified:

| Shot | Pixel check |
| --- | --- |
| i4-scenes `--section=scenes` | ✅ nav active rows 330–378 (center 354 = Relax, 4th of 8); Scenes chip active; 6 scene chips; preview canvas painting aurora (box samples `#103A52`/`#175B65` = aurora palette blends over `#0B1026`, backdrop-only `#191E33` count 0 in the box after the sizing fix); Visual Mode button + honest caption |
| i4-visual-ocean `--visual=ocean` | ✅ fullscreen 1920×1020, pixel ownership verified pre-shutter; 0 aurora-ish px vs 29 231 ocean-ish px (topmost band y=360 = ocean geometry); chrome awake: 2 590 white text + 3 778 cyan chip px, Ocean Swell selected |
| i4-visual-rain `--visual=rain` | ✅ chrome awake (2 381 white / 4 038 cyan), Rain on Glass selected, streaks across the full frame; **41.4 %** of pixels differ from the ocean shot (whole-frame bbox) — two genuinely different scenes |
| launch logs | ✅ no application exceptions (only benign force-kill Maven errors) |

**Capture note:** one earlier capture showed a different scene than the
`--visual=<scene>` flag requested (attributed at the time to stray clicks
at the machine); it did not reproduce on the final build, and the capture
script now wakes the chrome with a fixed pre-shutter click at an empty
point (100,100) — both final shots match their flag (ocean palette vs rain
streaks, 41.4 % of pixels apart).

---

## STEP 6 — Item 6 record: My Music import + language/occasion/artist filters (2026-12-24)

**My Library gained a third tab and real filter chips:** users can now add
their own audio files (folder button, drag-and-drop, or the demo
`--import=<path>` flag) and narrow any tab by Language / Occasion / Artist.

| Section | What it really does |
| --- | --- |
| `Song` metadata | optional `language`, `occasion`, `durationMillis` (null/0 defaults) — pre-Item-6 JSON files (keys absent) load unchanged; `withMetadata()` copies an existing Song with new values so migration never drops a field |
| Startup migration | `LibraryMigration.fillMissingMetadata` joins stored favourites/history against the catalogue **by song id** and fills only missing values — idempotent (2nd run changes 0), never overwrites, never touches a corrupt file (preserved byte-for-byte for recovery), unknown ids untouched |
| Catalogue policy | `DemoCatalog.track()` takes language from source metadata only (English/Apache/Hindi/Kannada, null for instrumentals); occasion is derived and documented: genre contains "Devotional" → Devotional, else mood Calm → Relaxation, else mood Focus → Study/Focus, else null (an editorial filter label, not a factual claim) |
| Import engine | `MyMusicImport` pure Java: extensions mp3/wav/aac/m4a/aiff/flv/mp4, recursive deterministic collection (sorted, missing paths contribute nothing), `stableId = "local-" + UUID.nameUUIDFromBytes(realPath)` (same file via different path spellings → same id; never collides with catalogue ids), filename-fallback title, plan with per-file skip reasons ("unsupported file type", "already in My Music", "already added in this import"), honest `summary()` → "Added N, skipped M — reasons" |
| Import service | `MyMusicService` + `data/mymusic.json` through `LocalLibraryStore`; **Remove never deletes the user's file** (test proves the file still exists after removal) |
| Probe | each planned file is probed with JavaFX `MediaPlayer` **on a daemon worker thread** (off the FX thread, verified): ready/error events drive a bounded latch; title/artist/album come from ID3 tags when present, otherwise the file name — unknown fields stay null/0, never guessed; timeout or error = honest skip, never a fake title. Experiments proved a plain `Media` object never loads (duration stays UNKNOWN even with the toolkit up) and WAV `LIST INFO` tags are not exposed — both findings are encoded in the shipped design and tests |
| Filter chips | `LibraryChips` pure logic: OR inside a group, AND across groups, empty set = no filter, null/unknown never matches a filtered group; the UI shows a chip group only when the live library (favourites ∪ history ∪ imports) has ≥2 distinct values, drops selections whose value disappeared, and hides one-value groups (a chip that cannot change the list is not shown) |
| Chip UI | Language / Occasion / Artist rows above the list; selected chip = cyan; count line updates live ("Recently Played (20, 5 shown)") because `applyFilter()` now refreshes count + empty state, not just the lists |
| My Music tab | honest hint ("Removing a song here only removes it from AURA — the file itself is never deleted"), Import folder… (`DirectoryChooser`), page-level drag-and-drop of files **and** folders, background walk/plan/probe with a real `ProgressIndicator`, cells show duration (`m:ss` from the probe), Play queues the visible list, missing files show "File missing" and disable Play |
| Demo flag | `--import=<path>` runs the exact same pipeline at launch (screenshots/demo; never persisted) — native dialogs cannot be scripted, the flag exercises the real code path |

**Files:** new `service/MyMusicImport`, `service/LibraryMigration`,
`service/LibraryChips`, `MyMusicService`, `test/MyMusicTests`;
modified `model/Song`, `store/SongJson`, `LocalLibraryStore`,
`service/SongSearch` (haystack += language/occasion),
`ui/PlayerView` (catalogue policy + 15 track call sites),
`LibraryView` (3rd tab, chips, import, DnD), `AuraPlayerApp`
(migration before services, `--import=` flag).

**Verification (2026-12-24):** `mvn clean test` → **249 / 249 green, BUILD
SUCCESS** (+21 new `MyMusicTests`: old-JSON load, round-trip, migration
fill/idempotent/field-preservation/corrupt-safe/unknown-id, stableId,
title fallback, plan skips, summary, recursive collection, chip AND/OR +
unknown handling, search over language/occasion, store round-trip,
service dedup + remove-never-deletes, catalogue policy for all 15 tracks,
and **two real Media probes** — a javax.sound-synthesised WAV's duration and
an ID3-tagged MP3's title/artist/album, both created off the FX thread with
`@Timeout`, skipped with a stated reason only if the FX toolkit is
unavailable); 3 real-window screenshots pixel-verified with PIL:

| Shot | Pixel check |
| --- | --- |
| library-chips `--page=library` | ✅ 41 371 chip-fill px in the chips row (Language: Apache/English/Kannada · Occasion: Devotional/Relaxation · Artist: 5 values), 0 cyan px (nothing selected); all three tabs visible; stale favourite shows the honest "Unavailable (not cached / source unavailable)" |
| library-filter-language (tab + chip clicks) | ✅ Kannada chip cyan (2 519 px vs 0 in the unfiltered shot), count line reads **"Recently Played (20, 5 shown)"**, and the 5 rows are exactly the kannada-krithi-12/13 entries counted in `data/history.json`; 23 760 sampled list px differ from the unfiltered shot |
| mymusic-import `--import=…\i6-audio` | ✅ yellow status line **"Added 3, skipped 1 — 1 unsupported file type from chosen files"** (556 yellow px vs 9 in shot A); three WAVs listed with probed durations 0:07 / 0:03 / 0:12 matching the generated 7.25 s / 3.5 s / 12.5 s files; `sub\tone-two.wav` found by the recursive walk; `notes.txt` skipped with a reason; honest "Unknown artist" (untagged WAV) |
| launch logs | ✅ no application exceptions (only benign force-kill Maven errors) |

**Bug found by the screenshots:** the first filter capture showed the
filtered list but a stale count line (chips called `applyFilter()` only).
Fixed by extracting `updateCountAndEmptyState()` and calling it from
`applyFilter()`, so search **and** chips update the count live; the final
shot above is the re-capture after the fix.

---

## STEP 9 — Item 9 record: class splits, logging, backup/restore, Credits, tooling (2026-12-25)

**The plumbing item:** AURA gained real backup/restore, a generated Credits
page, a Java screenshot tool, and honest packaging/CI scaffolding — plus two
class splits that make the codebase navigable.

| Section | What it really does |
| --- | --- |
| Catalogue split | `DemoCatalog` extracted out of `PlayerView` (1 395 → 1 264 lines) into `aura/catalog/DemoCatalog.java`; `AuraPlayerApp`, `AuraTests` and `MyMusicTests` now call `aura.catalog.DemoCatalog.songs()` — one catalogue, one home, no behaviour change (suite stayed green through the move) |
| Logging | `aura/util/AuraLog.java` — thin `java.util.logging` wrapper (namespaced logger, consistent format); replaces the one remaining `System.err` print in the app path |
| Backup engine | `aura/util/DataBackup.java` exports the whole `data/` folder to a plain `.zip` and restores it: **PK magic-byte check** on restore (a non-zip file is refused, never treated as success), **zip-slip refusal** ("Refusing unsafe entry: …" thrown unchanged through the catch — no path may escape `data/`), **atomic per-file restore** (temp file + move, so a failed entry cannot half-overwrite), round-trip = byte-identical files |
| Backup UI | Settings → **Backup & restore** card: `Back up data…` / `Restore from backup…` via `FileChooser`, live status line ("Backed up 7 files to …", honest failure text on error) |
| Credits | `aura/service/Credits.java` builds the Settings → **Credits & licences** text **from the licences stored on the real catalogue and the real dependencies** — every line is generated, none written by hand; unlicensed tracks are listed without a licence rather than given one, repeated licences group into one line |
| Screenshot tool | `aura/tools/ScreenshotTool.java` — pure `Robot` + `ImageIO` main (`--out`, `--x/--y/--w/--h` region args) so screenshots stop depending on PowerShell once packaged |
| Packaging script | `scripts/jpackage.ps1` — jpackage command line for a Windows installer; **NOT VERIFIED here** (jpackage is not on this machine's PATH), stated in the script header, not claimed as working |
| CI | `.github/workflows/ci.yml` — `mvn -B clean test` on push; **not executed here** (no Actions run on this machine), shipped as config only, not as a passing badge |

**Files:** new `catalog/DemoCatalog`, `util/AuraLog`, `util/DataBackup`,
`service/Credits`, `tools/ScreenshotTool`, `test/QualityTests`,
`scripts/jpackage.ps1`, `.github/workflows/ci.yml`; modified `ui/PlayerView`
(catalogue removed), `ui/SettingsView` (backup + credits cards),
`AuraPlayerApp`, `AuraTests`, `MyMusicTests` (import path).

**Two real bugs the new tests caught (both fixed before commit):**
1. restoring a **non-zip** file reported success — now refused by the PK
   magic-byte check;
2. the catch-all rewrap **hid** the zip-slip refusal message — unsafe-entry
   refusals are now rethrown unchanged, so the user sees why.

**Third bug found by screenshot:** the Credits `TextArea` rendered
unreadable (JavaFX draws the text area body from `-fx-control-inner-background`,
which my `-fx-background-color` never touched — light text on light bg).
Fixed and re-captured.

**Verification (2026-12-25):** `mvn clean test` → **261 / 261 green, BUILD
SUCCESS** (+12 new `QualityTests`: backup round-trip, empty-folder zip,
honest failure on missing folder, corrupt-zip leaves data untouched,
zip-slip refused before any write, deterministic repeatable restore,
credits list every real licence, never invent a licence, group repeats,
catalogue stands alone after the split, screenshot tool reports real screen
size + parses region args without a capture); 1 real-window screenshot
pixel-verified with PIL:

| Shot | Pixel check |
| --- | --- |
| settings-backup-credits `--page=settings --wheel` | ✅ Credits box inner bg = **#0e1430** (102 703 px) with 4 775 light text px (readable after the style fix); Backup & restore buttons visible (10 834 light px); both cards fully in frame |

---

## Data & JSON migration plan (no data loss)

| File | Change |
| --- | --- |
| `data/notes.json` (Phase 1 song notes) | **unchanged** — flat map format kept as-is |
| `data/quicknotes.json`, `data/tasks.json`, `data/pins.json` | **new** — companion quick notes / tasks / moment pins (Item 1) |
| `data/settings.json` | **new** — theme, modes, font scale, reduce-motion, phone preview, dock position/size |
| `data/library.json` (favourites/history/playlists) | `Song` gains optional `language`, `occasion` — absent in old JSON → default `null`, old files load unchanged |
| `data/stats.json`, `challenge`, sketches | unchanged schema |
| backup/restore | zip of `data/` (item 9) |

## Licence rules (items 6 & 7)

- New catalogue songs only from source metadata that states a licence; the
  Hindi (CC BY-NC-ND 3.0) and Kannada (PD Mark) tracks in `8e41e2b` are the
  template. Never invent artist/language/licence.
- Export-to-folder policy: **enabled** for PD / CC0 / CC BY / CC BY-SA;
  **disabled with tooltip** for NC/ND variants.

---

## Commit plan (one signed green commit per row)

| # | Commit | Contents |
| --- | --- | --- |
| 1 | ✅ `8e41e2b` | Kannada & Hindi famous-artist catalogue + README + screenshots + scroll fix |
| 2 | ✅ `c2aa80d` | this file — STEP 0 verification record + STEP 1 plan |
| 3 | ✅ `28ddeaa` | Item 1 — Companion Dock: notes/tasks stores, always-on-top dock, focus timer, Notes page, Moment Pins (+ tests) |
| 4 | ✅ `1d7ee48` | Item 2 — Relax Mode: 7-button nav restructure, Relax/Create pages, Breathing Volume (4-4/box/4-7-8), wind-down, Stress Buster, near-black overlay, Unwind games (+ tests) |
| 5 | ✅ `b7d9442` | Item 5 — Settings: 8-button nav, theme pin ×8, Easy/Kids/Travel modes (PD-only + offline gate), font scale, reduce motion, phone preview (+ 14 tests) |
| 6 | ✅ `9b6244c` | Item 3 — Mood check-in → Session presets, honest summaries, About disclaimer (+ tests) |
| 7 | ✅ `f6b8b1b` | Item 4 — 6 ambient Canvas scenes, fullscreen Visual Mode, reduce-motion (+ tests) |
| 8 | ✅ this commit | Item 6 — `Song` language/occasion/duration + migration, filter chips, My Music import/DnD (+21 tests) |
| 9 | ✅ this commit | Item 9 — class splits, logging, backup/restore, Credits page, Java screenshot tool, jpackage, GitHub Actions (+12 tests) |
| 10 | README | rewrite last: pitch, feature table, who-is-it-for, screenshots, Mermaid, demo, real counts, mobile-readiness (Gluon path, not claimed) |
| 11 | Item 7 | licence-gated download, Song Card PNG, playlist JSON/M3U (+ policy tests) |
| 12 | Item 8 | Draw Along 2.0: 6+ lessons, demo pen, thumbnails, ghost guide, difficulties |

Extra (not a plan row): a local run on 2026-12-24 found Sketch Studio's
freehand stroke crashing on the first drag (`livePoints.get(-1)` — the press
handler cleared the list without seeding it); fixed and covered by the green
suite in its own signed commit `d698cdf`.

## Risks & mitigations

- **One shared `PlaybackService`** — dock, scenes, breathing and wind-down only
  read state / ramp volume through it; every timer stops on close/leave.
- **No dead buttons** — unfinished items are hidden, not disabled-with-hype.
- **Kids catalogue may stay thin** — ship Kids Mode over the verified PD subset
  and say so in Limitations (user-approved).
- **Screenshot verification** stays pixel-based (nav-button rows) until the
  Java screenshot tool lands in item 9.
- Environment limits are reported as *not verified*, never assumed.

## Definition of Done (final gate)

Fresh clone → `mvn clean test` green → `mvn javafx:run` works, and a user can:
play music · jot a work note and tick a task without leaving the app ·
shrink to the Dock · close their eyes in Relax mode with breathing guided by
the music · switch theme · switch to Easy Mode · filter by language or artist.
