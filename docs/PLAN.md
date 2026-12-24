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

## STEP 5 — Item 4 record: Ambient scenes & Visual Mode (2026-12-24)

**Relax gained a 6th section — "Scenes":** six decorative Canvas visuals
(`Aurora Drift · Rain on Glass · Ocean Swell · Starfield · Ember Drift ·
Morning Mist`) drawn by one shared renderer, over a picker row of six chips,
a hint line, and the **Open Visual Mode (fullscreen)** button. Scenes are
pure decoration: they read nothing from and write nothing to the one shared
`PlaybackService` (never playback, never volume), and each scene says so in
the section hint.

| Piece | What it really does |
| --- | --- |
| `service/AmbientScenes` | the six scenes as data (palette, particle count, speed, seed) plus the pure motion maths: `xAt`/`yAt` are deterministic in scene+index+time (the drift is provably real — two times never return the same value) and `animate(reduceMotion)` is the single reduce-motion decision |
| `ui/AmbientSceneCanvas` | StackPane + Canvas + one `AnimationTimer`; the timer runs **only** between `activate()` and `deactivate()` (leaving the Relax page or closing Visual Mode stops it), Reduce motion draws one still frame and never starts the timer, toggling the setting live is picked up by `refreshMotion()` without rewinding the scene time |
| `ui/VisualModeOverlay` | fullscreen over the existing Stage (remembers and restores the prior fullscreen state); chrome (scene label, song status, six scene chips, Exit button) auto-hides after 4 s and wakes on mouse move/press; Esc exits; opening it suspends the Relax preview so only **one** scene timer ever runs, and closing it resumes the preview |
| Relax `scenes` section | 6th chip/section (`KEYS` + `showSection`); switching away from it deactivates the canvas like every other section's timers |
| Launch flags (demo only, never persisted) | `--visual[=scene]` opens fullscreen Visual Mode on that scene, `--section=scenes` opens the Scenes section (page alias `"scenes"` → 3) |

**Verification bug (found and fixed in this step):** the first captured shot
showed a blank preview — the backdrop through an empty canvas. Runtime
tracing proved the timer was running (600+ pulses) while the canvas stayed
`0×0`: `Node.resize()` (what `resizeRelocate` calls) never reaches a
`Canvas`'s own width/height properties, so `drawFrame` early-returned on
every frame. `layoutChildren` now sets `canvas.setWidth/setHeight` directly
(and only when the size actually changed, since resizing clears the canvas);
the still-frame and timer paths both repaint immediately after.

**Files:** new `service/AmbientScenes`, `ui/AmbientSceneCanvas`,
`ui/VisualModeOverlay`, `test/SceneTests`; `RelaxView` gained the 6th
section (`buildScenes`, `refreshSceneChips`, `setSceneMotion`,
`suspendScenes`, `refresh`, `stopTransient` hooks); `AuraPlayerApp` wired
the overlay into the app root, the `--visual`/`--section=scenes` flags,
reduce motion, and dispose.

**Verification (2026-12-24):** `mvn clean test` → **228 / 228 green, BUILD
SUCCESS** (+12 new `SceneTests`); real-window screenshots pixel-verified:

| Shot | Pixel check |
| --- | --- |
| i4-scenes `--section=scenes` | ✅ nav active rows 330–378 (Relax, center 354); aurora ribbons drawn in the preview canvas (545 unique colours inside the canvas rect vs 137 when blank), "Aurora Drift" chip active, hint + Visual Mode button present |
| i4-visual `--visual=<scene>` | ✅ fullscreen 1920×1020, foreground + pixel-ownership guard pass; scene renders edge-to-edge with chrome visible (scene label, six chips, "Exit Visual Mode · Esc") |
| i4-visual-embers `--visual=embers` | ✅ fullscreen Ember Drift — proves the launch flag picks the scene (chrome auto-hid after its 4 s, as designed) |
| imgdiff | ✅ same scene at two moments → 3754 sampled cells differ (the animation is real motion); Starfield vs Ember Drift → 576 differ (scenes are visually distinct) |
| launch logs | ✅ no application exceptions (only benign force-kill Maven errors) |

Capture note: live clicks during the capture windows switched the scene in
the chrome shot (user interaction at the machine, acknowledged); the
`--visual=<scene>` flag itself is proven by the Ember Drift shot.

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
| 7 | ✅ this commit | Item 4 — 6 ambient Canvas scenes, fullscreen Visual Mode, reduce-motion (+ tests) |
| 8 | Item 6 | language/artist/occasion on `Song` + migration tests, filter chips, My Music import/DnD |
| 9 | Item 9 | class splits, logging, backup/restore, Credits page, Java screenshot tool, jpackage, GitHub Actions |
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
