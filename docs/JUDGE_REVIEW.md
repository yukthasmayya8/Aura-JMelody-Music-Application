# AURA Member 1 — Strict Judge Review, Fixes, and Viva Bank

Self-review by the "strict faculty evaluator" pass. Verdict first, evidence after.

**Overall: PASS with documented limitations.** Real playback, real controls, theme
synchronised to actual PLAYING state — all demonstrated by a running app, a screenshot,
and a MediaPlayer integration test. Weaknesses below were found, the serious ones fixed.

## The 15 evaluator questions
1. **Genuine app or just a UI?** Genuine — `MediaPlayer` plays local WAVs/MP3s; progress
   and duration come from the media (screenshot: 0:02/0:16). ✅
2. **Real audio?** Yes — integration test drives a real MediaPlayer to PLAYING. ✅
3. **All controls functional?** Play/Pause/Resume/Stop/Seek(release)/Volume/Prev/Next/Open
   File all call the service; disabled when inapplicable (no decorative buttons). ✅*
4. **Progress reflects actual playback?** Slider/labels bind to `currentTimeProperty`,
   and the binding pauses while the user drags. ✅
5. **Lifecycle correct?** PREPARING→READY→PLAYING/PAUSED/STOPPED/COMPLETED/ERROR published
   from MediaPlayer callbacks only — never faked. ✅
6. **Resources disposed?** Old player `stop()+dispose()` on switch/stop/close. ✅
7. **Two tracks at once?** Impossible by construction: single `mediaPlayer` field,
   disposed before a new one is created. ✅
8. **Loading/error states?** "Preparing…" + spinner; plain-English errors for missing/
   corrupt/unpermitted/download failures. ✅
9. **Theme from actual song?** Only on PLAYING, from `Song.themeKey→genre→moods`. ✅
10. **Theme reset?** STOPPED/COMPLETED/ERROR/EMPTY → Default (unit + integration tested). ✅
11. **User-friendly?** Dark premium card, ≥12px text, clear status pill + header state. ✅
12. **Different from a basic player?** Playback-Synchronised Adaptive Soundspace (below). ✅
13. **Integrable with the team?** Single shared service + contracts + `INTEGRATION.md`. ✅
14. **Maintainable?** Layered packages, pure `ThemeController.decide`, Javadoc contracts. ✅
15. **Scope creep?** No Home/Explore/Library/login/DB. Demo queue strip is hideable
    (`setQueueVisible(false)`) for the integrated app. ✅

\* Buttons verified via service-level integration test + running app (see TEST_PLAN).

## Weaknesses found & fixed during review
| # | Found | Fix |
|---|---|---|
| 1 | Fat jar crashed: "JavaFX runtime components are missing" (Application subclass as jar main) | Added non-Application `aura.Launcher` delegating to the app; manifest points to it. Re-verified by running the jar. |
| 2 | Compile error in `FileAudioCacheService` (`Optional<File>` typed as `File`) | Fixed type; full rebuild. |
| 3 | Queue strip clipped below window at 125% display scaling (screenshot evidence) | Compact artwork/card, scrollable content shell, smaller default window. Re-screenshotted. |
| 4 | Hint label ellipsised (prefWidth > card inner width) | Shortened text + width 520 within card. |
| 5 | `@TempDir` deletion failure in integration test (Windows MediaPlayer lock) | `Files.createTempDirectory`, documented in code; test passes 1/1. |

## Remaining honest limitations (say these yourself before faculty finds them)
- Demo tracks are generated sine-wave melodies (royalty-free/offline by design) — the
  player itself plays any real MP3/WAV via Open File or the team queue.
- Click-level tests (rapid switching, stop-while-preparing, corrupt file) are
  code-guarded (generation tokens + error handling) but not all were mouse-click tested.
- Artwork loads from `artworkPath` when the team model provides it; demo songs use the
  placeholder disc. Missing artwork never errors the player.
- Download path (http caching) is permission-gated and unit-tested for refusal; a live
  download was not demoed (offline-first design).

## Novelty pitch (30 seconds)
Playback-Synchronised Adaptive Soundspace: the atmosphere is bound to the shared
playback engine — it changes only when audio is *actually* playing, holds on pause,
applies a new track's theme only at the moment that track starts, and resets to
Default on stop/finish/error. Mapping is deterministic (`themeKey→genre→mood→Default`)
with the reason shown on screen. We do not claim dynamic backgrounds are new, and
there is no AI/ML anywhere.

## Viva bank (likely faculty questions)
- **Why JavaFX MediaPlayer over javax.sound?** Real format support (MP3/AAC/WAV),
  built-in duration/position/end-of-media events, JavaFX property binding for UI sync.
- **How do you prevent two songs playing together?** One service, one `mediaPlayer`
  field; dispose-before-create; generation token invalidates stale callbacks.
- **Why is STOPPED different from PAUSED?** Pause preserves position + theme; stop
  resets position and theme (state table in `ThemeController.decide`).
- **Why doesn't the theme change when I click a song?** Clicking only previews
  metadata; theme reacts solely to the PLAYING state — that distinction IS the novelty.
- **How can another screen play music?** It calls the same injected `PlaybackService.play(song)`;
  this view and theme observe it. No second MediaPlayer exists.
- **Where is history recorded?** `HistoryService` from `onPlaying`, once per session
  (`historyRecorded` guard) — never on click/preview.
- **What if the file is corrupt / download fails?** Media error properties + cache
  `IOException` → ERROR state with a plain-English message; theme resets to Default.
- **Thread safety?** Cache/network on a daemon worker; all UI/property updates on the
  FX Application Thread (`Platform.runLater` where needed).
