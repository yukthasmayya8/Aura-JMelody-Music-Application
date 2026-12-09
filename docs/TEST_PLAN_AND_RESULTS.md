# AURA Member 1 — Test Plan and Results

Executed on Windows 11, Temurin JDK 21, Maven 3.9.9, JavaFX 21.0.2.
Rule followed: **nothing is marked passed unless it was actually executed.**

## Automated tests (JUnit 5) — `mvn test`

| Suite | Tests | Covers |
|---|---|---|
| `theme.DefaultThemeServiceTest` | 7 | themeKey > genre > first matching mood > Default; case/space-insensitive; null song; reason strings |
| `theme.ThemeControllerTest` | 5 | PLAYING applies · PAUSED retains · PREPARING/READY retain · STOPPED/COMPLETED/ERROR/EMPTY → Default |
| `playback.FileAudioCacheServiceTest` | 4 | local cache hit; refuse download when not permitted; missing file readable error; null song |
| `playback.PlaybackServiceClampTest` | 2 | volume clamped [0,1]; seek clamped [0,duration], unknown/zero-safe |
| `shared.SongAndDemoTest` | 4 | moods defensive copy + unmodifiable; equality by id; demo WAVs generated (>200 KB, valid RIFF); catalog ↔ files |
| `playback.PlaybackIntegrationTest` | 1 | **Real MediaPlayer lifecycle** (see below) |

**Result (final run, 2026-12-09): `Tests run: 23, Failures: 0, Errors: 0, Skipped: 0` — BUILD SUCCESS.**

### Real-MediaPlayer integration test
Starts the JavaFX toolkit, plays the generated *Midnight Calm* WAV through the actual
`PlaybackService`, and asserts: state reaches PLAYING; real duration ≈16 s; history
recorded exactly once; theme = Calm; pause → PAUSED + theme retained; resume →
PLAYING + no duplicate history; seek(5 s) → position ≥4 s; stop → STOPPED + Default theme.
> Windows note: JUnit `@TempDir` auto-delete failed once because MediaPlayer briefly
> locks the WAV after dispose — the test now uses `Files.createTempDirectory` (documented in-code).

## Manual / run verification (actually executed)
- `mvn javafx:run` equivalent fat jar: `java -jar target\aura-player.jar --play-first`
  → window launches, track auto-plays, `[history] started: Midnight Calm …` logged,
  screenshot `screenshots/aura-player-playing.png` shows Playing state, 0:02/0:16 real
  progress, Calm theme + reason caption. ✅
- Launch state: Default navy theme, first track previewed, no audio yet. ✅ (seen in run)
- Theme changes NOT on queue click (preview only, by construction — selection calls no
  service method) and IS on PLAYING (integration test above). ✅
- Rebuild after fixes: `mvn package` BUILD SUCCESS (fat jar ~10.5 MB). ✅

## Honest limitations / not executed
- Pause/resume/seek/stop *by clicking buttons* were verified via the integration test
  driving the same service methods the buttons call, plus the running app reaching
  PLAYING — not by synthetic mouse clicks.
- Rapid track-switching, stop-while-preparing, corrupt-file and network-failure paths
  are guarded in code (generation tokens, error properties) and unit-covered where
  feasible, but were not all manually click-tested; they are listed as demo-day risks
  in `JUDGE_REVIEW.md`.
- No specification `.docx` was present in the workspace (empty folder at start), so
  requirements were taken from the task prompt itself — see `MASTER_PROMPT_MEMBER1.md`.
