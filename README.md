# AURA — JMelody Music Application

AURA is a JavaFX desktop music player with real `MediaPlayer` playback, a
living animated background that moves with the *actually playing* song's
mood, a Mood Journey that builds a queue between two moods, and a local
library of favourites and recently played tracks — plus **Play & Do**, mood-matched activities
you can use while the music keeps playing. The catalogue uses famous
open-licensed vocal songs (*Take Me Out to the Ball Game*, *Amazing Grace*,
*Code Monkey*…); each downloads once through the existing Java cache
service and is then reused locally. No database.

## Screenshots

**Home** — landing page with search, mood shortcuts, and playable vocal-song cards:

![AURA Home](screenshots/home.png)

**Player** — real vocal song playing over the living animated Happy background, Live Aura visualizer, favourite toggle:

![AURA Player](screenshots/player.png)

**Mood Journey** — a six-song queue moving from Calm to Energetic, with a reason per song:

![Mood Journey](screenshots/mood-journey.png)

**Play & Do** — draw, breathe, memory-rhythm and quiz activities matched to your current mood, while music plays:

![Play and Do](screenshots/play-do.png)

**My Library** — favourites and recently played, stored on this device:

![My Library](screenshots/my-library.png)

## What's new in this demo

- One window with a sidebar: **Home**, **Player**, **Mood Journey**, **Play & Do**, **My Library**.
  Unfinished screens are not shown — every visible button works.
- **Mood Journey**: pick a start and target mood; AURA generates a short
  queue that moves between them, explains each step in one line, and plays
  through it automatically.
- **Live Aura**: a spectrum visualizer driven by JavaFX
  `AudioSpectrumListener`, tinted with the current theme accent.
- Famous, commonly-listened vocal songs with open licences (verified in
  Internet Archive metadata): *Take Me Out to the Ball Game* (1908,
  Public Domain), *Amazing Grace* (CC BY-NC-ND 4.0), *Code Monkey* by
  Jonathan Coulton (Public Domain), Brad Sucks songs (CC BY-NC 4.0 /
  CC BY-SA 3.0), *Hallelujah, I'm a Bum* (CC BY-NC-SA 4.0), and Kevin
  MacLeod's *Gymnopedie No 1* (CC BY 3.0). Cached locally after first play.
- **Play & Do (innovation):** people listen while working, so AURA gives
  them something to do *with* the music — Sketch Pad (colours follow the
  mood), Breathing circle for Calm/Classical, Memory Rhythm tap game for
  Focus, Song Quiz for Happy/Energetic, plus **Match my mood** auto-pick.
  Music never stops; the page only reads playback state/theme.
- **Living background (video-like, no video file):** drifting aurora blobs
  in the current mood colours; speed/pulse follow actual PLAYING and the
  spectrum energy. Pause slows it, Stop returns to near-still Default.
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

1. **Home (0:00)** — Search or tap a mood chip, then press **▶ Play** on a
   vocal song card (e.g. *Code Monkey*). The Player opens, real singing
   starts, and the whole background becomes a moving purple Happy aurora.
   Clicking/previewing alone never changes the background.
2. **Controls (0:30)** — Pause (theme stays), Resume, drag Seek and Volume,
   click ♥ to favourite the track, then **Stop** (default navy returns).
3. **Mood Journey (1:00)** — Choose From **Calm** To **Energetic**,
   **Generate Journey**, read the six reasons, then **Play Journey**.
   The player opens and advances through the queue automatically.
4. **My Library (1:40)** — Open **My Library**: the favourited track is
   under *Favourites* and everything just played is under
   *Recently Played*. Double-click any row to play it.
5. **Play & Do (1:50)** — While a song plays, open **Play & Do** →
   **Match my mood** (or pick Sketch/Breathing/Memory/Quiz). Draw, breathe,
   tap the rhythm back, or guess the song — music keeps playing.
6. **Close (2:00)** — Favourites and history persist in the local `data/`
   folder and are still there after relaunch.

## How the dynamic background works

Theme priority (deterministic): `themeKey` → `genre` → first matching
`mood` → Default. It applies only on actual playback: selecting a song
never changes it, pause retains its colours (motion slows), and
stop/completion/error restore the default navy theme at rest.
The animated aurora is drawn every 50 ms on a JavaFX Canvas from the
theme colours plus spectrum energy — it is not a video file.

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

- Catalogue tracks are famous vocal MP3s with the explicit open licences
  listed above; attribution is stored on each song. First playback of
  each track needs internet; later plays use the local cache. On
  networks/JDKs that reject the source certificate, the player shows a
  clear TLS/download error instead of faking playback.
- JavaFX `MediaPlayer` on this platform rejects OGG files, so the
  catalogue uses MP3 only (verified by a local MediaPlayer probe).
- Mood Journey builds from the built-in catalogue only.
- Favourites and history are stored locally in `data/` on this device.
- An earlier Internet Archive search-based Home/Explore implementation
  (`HomeView`/`CatalogueService` in `musicplayer.*` packages) remains
  in the repository history/files but is not the demo Home page; the
  demo Home uses the curated catalogue above.
- Live Aura bars respond to real music; on a machine with no audible
  output/silent device they can stay near the floor despite playback.

## Contributors

- **SHRAVYA** — Player UI, playback engine, dynamic background, Mood Journey,
  Live Aura visualizer, integration and build fixes.
- **shreekala** — My Library: favourites and recently played.
- **Yuktha S Mayya** — initial repository; Home and Discovery screen.
- **VidhushaNaik11** — Explore and Personalisation (genres, moods, Surprise Me).

Built strictly with Java and JavaFX only (all app + activity code is Java; no HTML/CSS/JS/Python) — no HTML, CSS files, JavaScript, or web
frameworks.
