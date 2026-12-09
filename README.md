# AURA — JMelody Music Application

A JavaFX desktop music player with real audio playback and a **playback-synchronised
dynamic background**: the atmosphere changes only when a track is *actually playing*.

## Features

- Real playback with JavaFX `MediaPlayer` — Play, Pause, Resume, Stop, Seek, Volume
- Previous/Next over a genuine queue, track switching with full player disposal
- Accurate progress and duration from the real media; seek commits on release
- Player states: No track, Preparing, Ready, Playing, Paused, Stopped, Completed, Error
- Cache-first audio loading (local file first; downloads only when permitted), fully async
- Dynamic background driven by the playing song's metadata, with the reason shown on screen
- Built-in royalty-free demo tracks (generated locally — works offline), plus *Open Audio File…* for your own MP3/WAV files

## Dynamic background

Theme selection priority (deterministic): `themeKey` → `genre` → first matching `mood` → Default.

| State | Background |
|---|---|
| Selecting / previewing a song | Unchanged |
| Preparing / Ready | Unchanged |
| Playing | Applied from the playing song |
| Paused | Retained |
| Resumed | Retained |
| Stopped / Completed / Error / No track | Default navy restored |

Themes: Calm (deep blue), Classical (midnight blue), Focus (muted teal),
Happy (purple-blue), Energetic (indigo-violet), Pop (bright), Default (dark navy).

## Requirements

- JDK 17 or newer
- Maven 3.9 or newer

## Run

```bat
mvn javafx:run

:: single runnable jar (JDK still required)
mvn package
java -jar target\aura-player.jar
```

You can also queue a file at startup: `java -jar target\aura-player.jar "C:\music\song.mp3"`,
or use **Open Audio File…** inside the app.

## Tests

```bat
mvn test
```

23 tests, including a real-`MediaPlayer` integration test
(play → pause → resume → seek → stop, with theme assertions).

## Project structure

```
src/main/java/aura/
  AuraPlayerApp.java        entry point (creates the single shared services)
  Launcher.java             runnable-jar entry point
  shared/                   Song model, CacheStatus
  playback/                 PlaybackService, AudioCacheService, HistoryService
  theme/                    ThemeService, ThemeController, Theme
  ui/                       PlayerView (reusable player screen)
  demo/                     built-in demo tracks and catalog
src/test/java/aura/         unit and integration tests
```

Built only with Java and JavaFX APIs — no HTML, CSS files, JavaScript, or web frameworks.
