# FINAL MASTER PROMPT — AURA Member 1 (Player UI, Playback Controls & Dynamic Background)

> Written by the "expert prompt engineer" pass. This is the exact prompt to give to any AI
> developer (or follow manually) to build **only Member 1's part** of AURA. The code in this
> repository was built by following this prompt, then judge-reviewed and fixed.

---

## COPY-PASTE MASTER PROMPT STARTS HERE

**ROLE**
Act as a senior Java architect, expert JavaFX developer, JavaFX Media/MediaPlayer audio
engineer, UI/UX designer, software tester, integration engineer, and strict academic
project evaluator. Build Member 1's part of **AURA — Your Personal Soundspace** as a
complete, real, demo-ready Java desktop module. No static mock-ups, no simulated playback.

**CONTEXT — READ BEFORE CODING**
1. Team project: 4 members. Shared contracts are `Song`, `PlaybackService`,
   `AudioCacheService`, `HistoryService`, `ThemeService` — reuse them, never duplicate.
2. If the team's shared classes already exist in the repo, use their exact signatures.
   If not (standalone demo), create them once in `aura.shared`, `aura.playback`,
   `aura.theme` with the documented contracts so teammates can replace/adapt them.
3. Inspect the existing build (Java version, Maven/Gradle, JavaFX version, package
   structure) before writing code. Do not invent requirements outside this prompt.

**EXACT SCOPE — IMPLEMENT ONLY**
A. Complete Player UI: header/branding, artwork-or-placeholder, title, artist,
   album/collection, playback status, elapsed time, seek slider, total duration,
   Play/Pause, Stop, volume, previous/next ONLY if a genuine queue exists,
   clear error/feedback messages, and all states: No track / Preparing / Ready /
   Playing / Paused / Stopped / Completed / Error / Unavailable.
B. Real playback engine on JavaFX `MediaPlayer`: cache-first load → prepare → play,
   pause, resume, stop (reset position), seek (only when ready, commit on release),
   volume (actual MediaPlayer volume), track switching with old-player disposal,
   stale-callback protection. Never fake playback, progress, or duration.
C. Dynamic background: theme follows the **actually playing** track only.

**OUT OF SCOPE — DO NOT BUILD**
Home/Explore discovery, genre/mood browsing screens, Surprise Me, My Library,
Favourites/Recently Played screens, login/accounts/cloud DBs, a second playback
service, Member 4's Explore module. (A small demo-queue strip for standalone demo /
track-switching demonstration is allowed and must be hideable in the integrated app.)

**MANDATORY TECHNOLOGY**
Java (team-agreed version; this build targets Java 17+), JavaFX controls/layouts/shapes,
JavaFX Media/MediaPlayer, Maven. STRICTLY FORBIDDEN: HTML, CSS files, JavaScript,
TypeScript, React/Angular/Vue, Python, Node, Firebase, MongoDB, PHP, any web app.
Build the UI only with JavaFX APIs (inline `-fx-` style strings set from Java are JavaFX
API usage, not external CSS files). Result must be a Windows desktop application.

**SHARED Song MODEL (fields, no competing Song class)**
`id, title, artist, albumOrCollection, genre, moods, sourceItemId, sourceFileName,
sourceUrl, localCachePath, licenseAttribution, themeKey, cacheStatus`
(+ optional `artworkPath/artworkUrl` extension). Moods defensively copied, never null.

**PLAYBACK ARCHITECTURE**
- One shared `PlaybackService` instance for the whole app; every screen observes it.
- Observable: current Song, state, duration, current time, error, volume.
- Operations: `play(song), pause(), resume(), stop(), seek(Duration), setVolume(0..1)`.
- Cache-first flow, fully async off the JavaFX thread: local cached file →
  `AudioCacheService` (download only if `downloadPermitted`, http/https only,
  validate non-empty) → create `Media`/`MediaPlayer` → wait ready → play.
  Show "Preparing…" during cache/prepare. Downloads never on the FX thread.
- Lifecycle rules: dispose old MediaPlayer on switch/stop; never two players;
  generation-token guard so stale async callbacks cannot touch the new track's UI;
  ignore duplicate Play while Preparing/Playing the same song; stop-while-preparing
  cancels callbacks; restart-from-beginning after Stop/Completed.
- `HistoryService.recordStartedPlayback` ONLY from MediaPlayer's onPlaying,
  at most once per play session (guard flag).
- All property/control updates on the JavaFX Application Thread. Dispose on close.

**DYNAMIC BACKGROUND — SIGNATURE FEATURE: "Playback-Synchronised Adaptive Soundspace"**
Theme priority (deterministic, explainable): 1) `Song.themeKey` 2) `Song.genre`
3) first matching entry of `Song.moods` 4) Default. Case/space-insensitive.
Themes: Calm=peaceful deep blue, Classical=midnight blue, Focus=muted teal,
Happy=vibrant purple-blue, Energetic=bold indigo-violet, Pop=bright modern,
Default=balanced dark navy. Every theme keeps text/buttons readable.
Behaviour table (this exact table is the novelty — state it in the viva):
selecting/highlighting NEVER changes theme · Preparing/Ready retain current theme ·
PLAYING applies the song's theme · PAUSED retains · Resume reapplies same theme ·
switch applies new theme only when new track reaches PLAYING · STOPPED/COMPLETED/
ERROR/EMPTY reset to Default · missing metadata → Default · smooth cross-fade, no flash.
Logic lives in `ThemeService`/`ThemeController`, separate from the player UI.
Never claim AI/ML emotion detection; never invent metadata a Song doesn't contain;
never claim dynamic backgrounds "never existed before" — the novelty is synchronising
the theme to *actual playback state*, not selection.

**ERROR & EDGE CASES (handle all, show plain-English message + recovery)**
No song selected (controls disabled) · unsupported/corrupt format · missing cached
file · cache download failure · unpermitted/unavailable source · preparation failure ·
rapid switching · repeated Play clicks · stop while preparing · seek before ready ·
completion · close during playback · missing artwork/artist/title/theme metadata ·
stale callbacks · network unavailable. Never show false success/state.

**UI/UX**
Premium dark navy/charcoal, blue-cyan-purple accents from the active theme, rounded
card/buttons, clear typography (≥13px), generous spacing, working controls only.
Controls inactive with no playable track. Seek slider updates from the real
MediaPlayer position and commits only on user release (no fighting the binding).

**TESTING (execute, never claim un-run tests passed)**
Unit: theme priority/reasons, ThemeController state table, cache local-hit/permission,
seek/volume clamping, demo-audio generation, Song defensiveness.
Manual/integration checklist: launch, empty state, real audio plays, pause/resume,
stop, seek, volume, duration/progress accuracy, switching + disposal, completion,
error display, all 8 theme behaviours, single MediaPlayer/shared Song/no duplicates.

**STRICT JUDGE PASS (after building)**
Ask the 15 evaluator questions (real app? real audio? controls? progress truth?
lifecycle? disposal? double-play? loading/error? theme follows actual song? theme
reset? usability? novelty? integrability? maintainability? scope creep?). Fix every
meaningful weakness, rebuild, retest. Document failures honestly — never hide them.

**DELIVERABLES**
Buildable Maven project; reusable `PlayerView`; Playback/Cache/Theme/History
integration; README (Windows 11 install/run, demo script, novelty pitch, viva Q&A);
test plan+results; judge review; integration guide; screenshots of the running app
(e.g. `--play-first` demo flag → Playing state + changed theme).

**ACCEPTANCE = CORRECTNESS → FUNCTIONALITY → INTEGRATION → USABILITY → VISUALS → NOVELTY**
Done only when: builds ✓, launches ✓, real audio plays ✓, all controls work ✓,
themes follow actual playback ✓, errors handled ✓, shared architecture respected ✓,
demonstrable without simulation ✓.

## COPY-PASTE MASTER PROMPT ENDS HERE

---

## Implementation plan actually followed (this repository)

| Phase | Work |
|---|---|
| 1. Inspect | Folder was empty; no spec `.docx`, no existing code/JDK → standalone module with documented shared contracts + integration guide |
| 2. Shared contracts | `aura.shared.Song/CacheStatus`, `aura.playback.*`, `aura.theme.*` — single definitions, interfaces for team replacement |
| 3. Engine | `PlaybackService` (token-guarded MediaPlayer lifecycle), `FileAudioCacheService` (cache-first, async, permission-gated) |
| 4. Theme | `DefaultThemeService` (priority + reason strings), `ThemeController` (state table above) |
| 5. UI | `PlayerView` (all 9 states, cross-fade background, release-to-seek, demo queue strip, Open File) |
| 6. Demo data | `DemoAudioGenerator` creates 4 royalty-free local WAV tones (no downloads/licensing risk) covering Calm/Energetic/Focus/Happy |
| 7. Verify | Maven build + JUnit tests + `--play-first` screenshot run; judge review in `docs/JUDGE_REVIEW.md`, fixes applied |
