# AURA — JMelody Music Application

AURA is a JavaFX desktop music player with real `MediaPlayer` playback, a
dynamic background that follows the *actually playing* song, a Mood Journey
that builds a queue between two moods, and a local library of favourites
and recently played tracks. The demonstration catalogue uses real MP3s
from Incompetech under CC BY 3.0; each track downloads once through the
existing Java cache service and is then reused locally. No database.

## Screenshots

**Player** — Live Aura visualizer, playback-synchronised Calm theme, favourite toggle:

![AURA Player](screenshots/player.png)

**Mood Journey** — a six-song queue moving from Calm to Energetic, with a reason per song:

![Mood Journey](screenshots/mood-journey.png)

**My Library** — favourites and recently played, stored on this device:

![My Library](screenshots/my-library.png)

## What's new in this demo

- One window with a sidebar: **Player**, **Mood Journey**, **My Library**.
  Unfinished screens are not shown — every visible button works.
- **Mood Journey**: pick a start and target mood; AURA generates a short
  queue that moves between them, explains each step in one line, and plays
  through it automatically.
- **Live Aura**: a spectrum visualizer driven by JavaFX
  `AudioSpectrumListener`, tinted with the current theme accent.
- Built-in catalogue of real open-licensed MP3s by Kevin MacLeod
  (Incompetech, CC BY 3.0) across Calm, Classical, Focus, Happy, and
  Energetic. Tracks are cached locally after their first download.
- Favourite (♥) button on the player, wired to My Library.
- Build fixed for a fresh clone: the missing `org.json` dependency used by
  `CatalogueService` is now declared in `pom.xml`.

## Run

Requirements: JDK 17+ and Maven 3.9+.

```bat
mvn javafx:run
```

No account or database is needed. On first playback of a catalogue track,
the app downloads that MP3 once (internet required for that first play)
into its local cache under your Java user home (`.aura/cache`) and then
reuses it offline. To play your own audio, use **Open Audio File…** in
the player (MP3, WAV, M4A, AAC, AIFF).

## 2-minute demo script

1. **Player (0:00)** — Click a queue song: details preview, background
   unchanged. Press **Play**: audio starts, background cross-fades to the
   song's theme, and the caption explains why (e.g. `themeKey='calm'`).
2. **Controls (0:30)** — Pause (theme stays), Resume, drag Seek and Volume,
   click ♥ to favourite the track, then **Stop** (default navy returns).
3. **Mood Journey (1:00)** — Choose From **Calm** To **Energetic**,
   **Generate Journey**, read the six reasons, then **Play Journey**.
   The player opens and advances through the queue automatically.
4. **My Library (1:40)** — Open **My Library**: the favourited track is
   under *Favourites* and everything just played is under
   *Recently Played*. Double-click any row to play it.
5. **Close (2:00)** — Favourites and history persist in the local `data/`
   folder and are still there after relaunch.

## How the dynamic background works

Theme priority (deterministic): `themeKey` → `genre` → first matching
`mood` → Default. It applies only on actual playback: selecting a song
never changes it, pause retains it, and stop/completion/error restore
the default navy theme.

## Tests

```bat
mvn test
```

27 tests, including theme selection, cache rules, open-licensed catalogue
metadata, Mood Journey generation, and a real-`MediaPlayer` integration
test using a hermetic local fixture (play → pause → resume → seek →
stop, queue auto-advance, and theme assertions). Unit tests do not depend
on the network.

## Limitations

- Catalogue tracks are real Incompetech MP3s licensed CC BY 3.0 to
  Kevin MacLeod; attribution is stored on each song and shown in player
  metadata. First playback of each track needs internet; later plays use
  the local cache. On networks/JDKs that reject the source certificate,
  the player shows a clear TLS/download error instead of faking playback.
- JavaFX `MediaPlayer` on this platform rejects OGG files, so the
  catalogue uses MP3 only (verified by a local MediaPlayer probe).
- Mood Journey builds from the built-in catalogue only.
- Favourites and history are stored locally in `data/` on this device.
- The Home/Discovery and Explore code from earlier team work is present
  in the repository but is not wired into this demo shell.
- Live Aura bars respond to real music; on a machine with no audible
  output/silent device they can stay near the floor despite playback.

## Contributors

- **SHRAVYA** — Player UI, playback engine, dynamic background, Mood Journey,
  Live Aura visualizer, integration and build fixes.
- **shreekala** — My Library: favourites and recently played.
- **Yuktha S Mayya** — initial repository; Home and Discovery screen.
- **VidhushaNaik11** — Explore and Personalisation (genres, moods, Surprise Me).

Built with Java and JavaFX only — no HTML, CSS files, JavaScript, or web
frameworks.
