# AURA — Member 1: Player UI, Playback Controls & Dynamic Background

**AURA — Your Personal Soundspace** · JavaFX desktop app (real audio, no simulation)

This module is one member's part of the 4-member AURA team project:

| Part | Owner | Status in this repo |
|---|---|---|
| **A. Player UI + B. Playback engine + C. Dynamic background** | **Member 1 (this repo)** | ✅ Complete, working, tested |
| Home / Explore / discovery, genre-mood browsing, Surprise Me | Member 4 (+ others) | Not in this repo (out of scope) |
| My Library / Favourites / Recently Played screens | Other members | Not in this repo (out of scope) |
| Shared `Song`, `PlaybackService`, `AudioCacheService`, `HistoryService`, `ThemeService` contracts | Team-shared | Defined once here (`aura.shared/playback/theme`) with integration guide — see `docs/INTEGRATION.md` |

**Technology (strict):** Java only, JavaFX controls/layouts, JavaFX Media/MediaPlayer,
Maven. No HTML/CSS files/JavaScript/web frameworks — the UI is built entirely with
JavaFX APIs in Java code.

---

## 1. Installation (Windows 11)

1. Install **JDK 17 or 21** (e.g. Eclipse Temurin 21) and **Maven 3.9+**.
   Verify in a new terminal:
   ```
   java -version
   mvn -version
   ```
2. Open this folder (`JAVA PROJECT`) in VS Code / IntelliJ / Eclipse.
3. (Optional, only if your team agreed a different Java version) change `<java.version>` in `pom.xml`.

## 2. Run it

```
run.bat                      :: Windows launcher (uses mvn javafx:run)
:: or directly:
mvn javafx:run
:: or build a single runnable jar for a demo machine (JDK still required):
mvn clean package
java -jar target\aura-player.jar
```

You can also queue your own file at startup: `mvn javafx:run -Djavafx.run.mainClass=...` is
not needed — just pass a path argument, e.g. `run.bat "C:\music\song.mp3"`, or use
**Open Audio File…** inside the app.

## 3. Demonstration sequence (2 minutes, in this order)

1. **Launch** → Default dark-navy atmosphere, first demo track previewed, controls ready.
   *Point out: nothing is playing yet, and the background is still Default.*
2. **Click "Neon Pulse" in the queue** → title/artist/artwork preview updates, **background does NOT change**, no audio. *(Selection ≠ playback.)*
3. **Press Play** → short "Preparing…" → real audio starts, progress/duration come from the
   real MediaPlayer, and the background cross-fades to the **Energetic indigo-violet** theme.
   The caption reads: *“Energetic atmosphere — themeKey='energetic' on “Neon Pulse””*.
4. **Pause** → audio pauses, position kept, **theme stays Energetic**. **Resume** → continues.
5. **Drag the seek slider** → seeks the real media; drag volume → loudness changes.
6. **Press Next** → old player is disposed, new track prepares/plays, theme switches only
   when the new track actually starts (try *Focus Flow* → muted teal, *Midnight Calm* → deep blue).
7. **Press Stop** (or let a track end) → playback stops, **Default navy theme is restored**.
8. **Open Audio File…** → pick any `.mp3`/`.wav` on the PC → Play → your real song plays
   (Default theme, because the file carries no theme metadata — explainable fallback).

The four built-in demo tracks are locally generated WAV tones (no copyrighted audio,
works offline). They exist so the demo never depends on downloads or licences.

## 4. The novelty (faculty pitch — 30 seconds)

> **Playback-Synchronised Adaptive Soundspace.** Most players are static, or change
> colour when you *click* a song. AURA's atmosphere is bound to the shared playback
> engine: it changes **only when JavaFX confirms audio is actually playing**, stays
> put on pause, follows track switches only at the moment the new track starts, and
> resets to Default on stop/finish/error. The mapping is deterministic from the
> song's real metadata — `themeKey → genre → mood → Default` — and the UI shows the
> exact reason for every colour. (We do **not** claim dynamic backgrounds are new,
> and there is no AI emotion detection — the innovation is the synchronisation
> contract with the playback state machine.)

Worked examples to quote: *Neon Pulse* has genre **Pop** but themeKey **energetic** →
Energetic theme (priority rule 1 wins). A user-opened MP3 with no metadata → Default.

## 5. Project structure

```
JAVA PROJECT/
├─ pom.xml / run.bat
├─ MASTER_PROMPT_MEMBER1.md        ← final prompt for this part + plan (prompt-engineer output)
├─ README.md                       ← this file
├─ docs/
│  ├─ INTEGRATION.md               ← plugging in the team's shared classes (read first when merging)
│  ├─ TEST_PLAN_AND_RESULTS.md
│  └─ JUDGE_REVIEW.md              ← strict evaluator review + fixes
├─ src/main/java/aura/
│  ├─ AuraPlayerApp.java           ← standalone shell (team app replaces this, keeps PlayerView)
│  ├─ shared/Song.java, CacheStatus.java
│  ├─ playback/PlaybackService.java        ← the ONE MediaPlayer lifecycle (token-guarded)
│  │           AudioCacheService.java, FileAudioCacheService.java (cache-first, async)
│  │           HistoryService.java, InMemoryHistoryService.java
│  │           PlaybackState.java
│  ├─ theme/ThemeService.java, DefaultThemeService.java (priority + reasons)
│  │        ThemeController.java (state→theme table), Theme.java
│  ├─ ui/PlayerView.java           ← reusable player screen (all states, cross-fade bg)
│  └─ demo/DemoAudioGenerator.java, DemoCatalog.java
└─ src/test/java/aura/…            ← JUnit 5 (theme, controller, cache, clamps, demo audio)
```

## 6. Tests

```
mvn test
```
See `docs/TEST_PLAN_AND_RESULTS.md` for the full plan and the recorded results of the
run in this repo (plus the manual checklist executed against the running app).

## 7. Viva essentials

Technical Q&A, the strict judge review, and honest limitations live in
`docs/JUDGE_REVIEW.md` (§ viva bank) — read it before the faculty demo.
