# AURA — JMelody Music Application

A JavaFX desktop music player with real `MediaPlayer` playback and a
**playback-synchronised dynamic background** — the atmosphere follows the
song that is *actually playing*, not the song merely selected.

## Quick start

Requirements: JDK 17+ and Maven 3.9+.

```bat
mvn javafx:run
```

Then try this:

1. Press **Play** — the track starts and the background changes to its theme.
2. Click another song in the queue — only the details preview; the theme
   does not change until you press **Play**.
3. **Pause** keeps the theme; **Stop** (or track end) restores the default navy.
4. Use **Open Audio File…** to play your own MP3/WAV/M4A/AAC/AIFF file.

## Features

- Play, pause, resume, stop, seek (commits on release), and volume — all bound
  to the real JavaFX `MediaPlayer` (progress and duration are never simulated).
- Previous/Next over the queue, with the old player disposed on every switch.
- Complete player states: no track, preparing, ready, playing, paused,
  stopped, completed, and error — with controls enabled only when applicable.
- Cache-first loading: local files are used directly; remote audio is
  downloaded only when the track permits it, always off the UI thread.
- Built-in royalty-free demo tracks are generated locally on first run,
  so the app works fully offline.

## Dynamic background

Theme selection is deterministic, in this priority order:
`themeKey` → `genre` → first matching `mood` → Default.
The player screen shows the exact reason for each theme
(e.g. *“Energetic atmosphere — themeKey='energetic' on …”*).

| Playback state | Background |
|---|---|
| Selecting / previewing | Unchanged |
| Preparing / Ready | Unchanged |
| Playing | Theme of the playing song |
| Paused / Resumed | Retained |
| Stopped / Completed / Error | Default navy |

Themes: Calm, Classical, Focus, Happy, Energetic, Pop, and Default.

## Tests

```bat
mvn test
```

23 tests, including an integration test that drives a real `MediaPlayer`
through play → pause → resume → seek → stop with theme assertions.

## Project structure

The whole project is 4 files:

```
pom.xml                                  build configuration (JavaFX + JUnit)
src/main/java/aura/AuraPlayerApp.java    entire application:
                                           AuraPlayerApp, Song, PlaybackService,
                                           ThemeService, PlayerView, demo tracks
src/test/java/aura/AuraTests.java        all unit and integration tests
README.md                                this file
```

## Notes

- **Java only.** All application and test code is Java, using JavaFX
  (`javafx-controls`, `javafx-media`) for the UI and audio. No HTML, CSS
  files, JavaScript, or web frameworks.
- The generated `audio/` and `target/` folders appear after the first run;
  they are build/runtime output, not project files.
