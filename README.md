# AURA — JMelody Music Application

AURA is a JavaFX desktop music application built with **Java 17 + JavaFX 21 + Maven**.
It provides a clean, neon-purple music-player UI with real playback and a curated demo music catalog.

## What this version includes

- **Real playback** (shared `PlaybackService`): play/pause/next/previous, seek, volume, shuffle, repeat, queue, and the existing player controls.
- **Clean JavaFX UI** (Java-only): sidebar navigation, content pages, and persistent mini-player.
- **Multiple themes/background moods**: Auto (follows song mood/theme) plus selectable themes (Midnight Purple, Lavender, Warm Sunset, Ocean Blue, Rose, Forest Calm, etc.).
- **Demo music catalog** (Internet Archive/open-licensed, no bundled audio files):
  - Bombay Sisters — Haridasa Krithis (Carnatic, raga-based)
  - Puttur Narasimha Nayak — Satyavantara Sangha / Haribhajane Maado / Vijaya Kavacha (Dasara Pada / devotional)
  - Variety tracks: Code Monkey (Jonathan Coulton), Making Me Nervous / Fake It (Brad Sucks), Gymnopedie No. 1 (Kevin MacLeod)
- **Official album recordings only** for the catalog (no live performances, no explanation tracks).

## Screenshots (current)

| Home | Player |
|---|---|
| ![Home](screenshots/home.png) | ![Player](screenshots/player.png) |

| Library | Relax |
|---|---|
| ![Library](screenshots/library.png) | ![Relax](screenshots/relax.png) |

| Create | Companion |
|---|---|
| ![Create](screenshots/create.png) | ![Companion](screenshots/companion.png) |

| Insights | Settings |
|---|---|
| ![Insights](screenshots/insights.png) | ![Settings](screenshots/settings.png) |

## Tech stack

- Java 17
- JavaFX 21 (`javafx-controls`, `javafx-media`)
- Maven
- JUnit 5

## Run

### In Eclipse
1. `File > Import > Maven > Existing Maven Projects`
2. Select this project folder.
3. Right-click project > `Run As > Maven build...`
4. Goals: `javafx:run`

### Command line
```powershell
mvn javafx:run
```

## Notes

- Audio is streamed/cached from source URLs by the app's playback/cache flow (no audio files committed to this repo).
- Licence/attribution is stored in catalog entries.
- Existing AURA modules (Library, Relax, Create, Companion, Insights, Settings) remain in the codebase.
