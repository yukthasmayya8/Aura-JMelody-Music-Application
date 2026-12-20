# AURA — JMelody Music Application

**AURA is a desktop music player that does more than play audio: the whole
screen breathes with the song that is actually playing, and while the music
runs you can draw, trace, tap rhythms, breathe and tend a mood garden —
without ever interrupting playback.**

## The problem

Music players are static: you press play, a progress bar moves, and nothing
else changes. Listening is an emotional activity — a calm song and an
energetic song *feel* different — but the interface never reflects that.
Worse, most modern players push accounts, ads and cloud sync, and give you
nothing to *do* while a song plays.

## The solution

AURA is built strictly with **Java 17 + JavaFX + Maven** (no HTML, CSS,
JavaScript, Python or web frameworks) and delivers:

1. **Real playback** — one shared `PlaybackService` wrapping a JavaFX
   `MediaPlayer`: play/pause/seek/volume, queue with shuffle & repeat,
   rate and equaliser presets, sleep timer with fade-out, favourites,
   playlists, search and keyboard shortcuts.
2. **A living background** — an aurora drawn on a JavaFX `Canvas` every
   50 ms from the *current theme colours + real spectrum energy*. Themes
   change only when a song actually plays; pause slows the motion, stop
   returns it to rest. No video file is involved.
3. **Something to do while you listen** — the **Play & Do** page: Sketch
   Studio, Draw Along (trace a guide path in time with the music), Beat
   Catcher, Ripple Pond, Mood Garden, Breathing, Memory Rhythm and Song
   Quiz — all mood-matched, all reading the same playback state. Activities
   never create their own player and never pause your music.
4. **Honest, private data** — My Listening computes minutes, streaks and a
   7-day chart from `data/stats.json` *on this device*. No account, no
   analytics, nothing leaves your computer.
5. **Famous open-licensed songs** — a curated catalogue of fifteen
   well-known vocal tracks (public domain / Creative Commons): vintage
   Hindi film classics by Geeta Dutt, Mohammed Rafi, Shamshad Begum,
   Kishore Kumar and Lata Mangeshkar, Kannada krithis by the Bombay
   Sisters, plus gospel and folk favourites — each with its licence
   stored and shown per song. Each MP3 downloads once into a local cache
   and is reused offline afterwards.

## Screenshots

Every image below is a real, unedited capture of the running application.

| Page | What you are looking at |
| --- | --- |
| **Home** — hero, mood shortcuts, search, and the Stretch Me recommendations with honest reasons from your own history | ![Home](screenshots/home.png) |
| **Player** — real playback with Live Aura spectrum, theme line, transport, focus session and fingerprint poster | ![Player](screenshots/player.png) |
| **Mood Journey** — a generated six-step queue from Calm to Energetic, one reason per step | ![Mood Journey](screenshots/mood-journey.png) |
| **My Library** — Favourites, kept on this device | ![My Library](screenshots/my-library.png) |
| **My Library → Recently Played** — everything you just played, double-click to replay | ![Recently Played](screenshots/library-recently-played.png) |
| **My Artwork** — every sketch you saved, re-rendered from its stroke history | ![My Artwork](screenshots/my-artwork.png) |
| **My Listening** — daily challenge, streaks and a real 7-day minutes chart | ![My Listening](screenshots/my-listening.png) |
| **Play & Do → Sketch Studio** — tools, palette, undo/redo, save to gallery while music plays | ![Sketch Studio](screenshots/sketch-studio.png) |
| **Play & Do → Draw Along** — trace the guide path in time with the song, then score your trace | ![Draw Along](screenshots/draw-along.png) |
| **Play & Do → Beat Catcher** — tap each lane the moment its note reaches the hit line (Phase 5) | ![Beat Catcher](screenshots/beat-catcher.png) |
| **Play & Do → Ripple Pond** — music drops rings into the pond; tap to send your own and score a resonance when the fronts meet (Phase 5) | ![Ripple Pond](screenshots/ripple-pond.png) |
| **Play & Do → Mood Garden** — a garden that grows while the music plays (Phase 5) | ![Mood Garden](screenshots/mood-garden.png) |

## Feature overview

| Area | What works today |
| --- | --- |
| Playback | Play / pause / stop, prev / next, seek, volume, queue auto-advance, shuffle, repeat (off / one / all), playback rate, equaliser presets, sleep timer with volume fade, **Open Audio File…** (MP3, WAV, M4A, AAC, AIFF) |
| Queue & library | Queue strip with instant filter and select-to-preview, search by title/artist/mood, playlists, favourites, Recently Played — all persisted as JSON under `data/` |
| Living background | Deterministic theme priority (`themeKey` → genre → mood → default), applied only on real playback; aurora animation driven by spectrum energy |
| Live Aura | Spectrum visualiser fed by JavaFX `AudioSpectrumListener`, tinted with the current theme accent |
| Mood Journey | Pick a start and target mood → a short queue that steps between them, each step explained in one line; **Play Journey** plays it through |
| Stretch Me | A Familiar → Surprise slider; every recommendation carries an honest reason drawn from your own play history |
| Play & Do | Sketch Studio (pen/eraser, palette, undo/redo, clear, save PNG → My Artwork), Draw Along (guide on/off, clear, score my trace), Breathing, Memory Rhythm, Song Quiz, Beat Catcher (lane rhythm tap), Ripple Pond, Mood Garden (click to water) — **Match my mood** picks one for you |
| My Listening | Minutes actually listened (PLAYING only), day streak, songs played, challenges earned, 7-day bar chart, top songs, daily challenge with progress |
| Song Fingerprint | A shareable PNG poster rendered from the spectrum captured while a track played (manual button + automatic at track end) |
| Focus Session | Focus / break durations with a Start Focus timer shown on the Player |
| Keyboard | Space = play/pause, Ctrl+←/→ = previous/next track, Ctrl+↑/↓ = volume, Ctrl+S = shuffle, Ctrl+T = repeat cycle, Ctrl+F = jump to Home search, Ctrl+Z / Ctrl+Y = sketch undo/redo |
| Privacy | No account, no network calls other than the one-time track download; stats stay in `data/` |

## Architecture

```mermaid
flowchart TB
    subgraph shell["AuraPlayerApp — window shell"]
        Sidebar["Sidebar navigation"]
        Mini["Mini-player bar"]
        Pages["Page stack (ScrollPane-wrapped)"]
    end

    subgraph ui["aura.ui — one node per page"]
        Home["HomeView"]
        Player["PlayerView"]
        Journey["MoodJourneyView"]
        PlayDo["PlayDoView"]
        Library["LibraryView"]
        Gallery["GalleryView"]
        Listening["ListeningView"]
    end

    subgraph core["aura.service — the single shared engine"]
        Playback["PlaybackService (one JavaFX MediaPlayer)"]
        Queue["PlayQueue"]
        Stretch["StretchMe"]
        Focus["FocusSession · SleepTimer · EqualizerPresets"]
        SpectrumRec["SpectrumRecorder"]
        Cache["FileAudioCacheService → ~/.aura/cache"]
    end

    subgraph theme["aura.theme — playback-synchronised look"]
        Themes["ThemeService (deterministic priority)"]
        Canvas["Canvas aurora redrawn every 50 ms"]
    end

    subgraph store["aura.store — JSON files under data/"]
        Stats["ListeningStats"]
        Challenge["DailyChallenge"]
        Garden["MoodGarden"]
        Other["PlaylistStore · NotesStore · JsonMini"]
    end

    subgraph activity["aura.activity — Play & Do (reads state, never owns it)"]
        Sketch["Sketch Studio + GalleryStore"]
        Along["Draw Along: GuidePath · Pacing · StrokeScorer · Sobel"]
        Games["Beat Catcher · Ripple Pond · Mood Garden"]
        Peak["PeakDetector (spectral-flux onsets)"]
        Print["FingerprintPoster"]
    end

    Catalog["DemoCatalog — Internet Archive + Incompetech (open licences)"]

    Sidebar --> Pages
    Pages --> ui
    ui --> core
    PlayDo --> activity
    Catalog --> Cache --> Playback
    Playback --> SpectrumRec
    Playback --> Peak
    SpectrumRec --> Print
    Playback --> Themes --> Canvas
    core --> store
```

Design rule that holds everywhere: **there is exactly one
`PlaybackService`.** Views and activities only *read* playback state,
theme and spectrum. No activity ever creates a `MediaPlayer`, ever pauses
the music, or leaves an `AnimationTimer` running after its page is closed.

## Run

Requirements: **JDK 17+** (built and tested on JDK 21) and **Maven 3.9+**.

```bat
git clone https://github.com/yukthasmayya8/Aura-JMelody-Music-Application.git
cd Aura-JMelody-Music-Application
mvn test            # 156 unit/integration tests
mvn javafx:run      # launches AURA
```

On the **first** playback of a catalogue track (internet required) the MP3
is downloaded once into `~/.aura/cache` and reused offline after that. To
play your own files use **Open Audio File…** on the Player page.

### Demo launch flags (used by the demo script and screenshots)

| Flag | Effect |
| --- | --- |
| `mvn javafx:run -Djavafx.args="--play-first"` | start playing the first queue track on launch |
| `... --page=home\|player\|journey\|playdo\|library\|gallery\|listening` | open directly on that page |
| `... --journey-demo` | generate a real Mood Journey on open |
| `... --activity=along` | open Draw Along |
| `... --game=beat\|ripple\|garden` | open a Phase 5 game |

Example: `mvn javafx:run -Djavafx.args="--page=playdo --game=beat --play-first"`.

## 2-minute demo script

1. **Home (0:00)** — Press **▶ Play featured song**, or hit a mood chip and
   press **▶ Play** on a card (try *Code Monkey*). Real singing starts and
   the entire background becomes a moving theme-coloured aurora. Merely
   previewing or clicking never changes the background — only playback does.
2. **Player (0:30)** — Pause (colours stay, motion slows), resume, drag
   seek and volume, click ♥ to favourite, try **Shuffle/Repeat**, the rate
   and EQ dropdowns, then **Stop** (background returns to rest).
3. **Mood Journey (1:00)** — Choose From **Calm** To **Energetic**, press
   **Generate Journey**, read the six one-line reasons, then **Play
   Journey** — the player walks the queue automatically and the step
   indicator follows along.
4. **My Library / My Listening (1:30)** — The ♥'d track is under
   **Favourites**; everything just played is under **Recently Played**
   (press **Play** on any row to hear it again). **My Listening** shows
   the real minutes you have listened, your streak and the 7-day chart.
5. **Play & Do (1:50)** — While a song plays, open **Play & Do**: draw in
   **Sketch Studio** (save it → **My Artwork**), trace **Draw Along** and
   press **Score my trace**, or play **Beat Catcher** / **Ripple Pond** /
   **Mood Garden** — the music never stops.
6. **Close (2:00)** — Favourites, history, sketches and stats persist in
   `data/` and are still there after relaunch.

## Tests

```bat
mvn test
```

**156 tests, all green.** They cover the pure logic of every feature:
queue/shuffle/repeat behaviour, playlists and notes, undo/redo and stroke
rendering, Draw Along's dual path/edge scoring, Sobel edges, tempo pacing,
Stretch Me reasons, spectral-flux peak detection, Mood Garden growth,
streaks and listening stats, gallery file names, theme selection, cache
rules, open-licensed catalogue metadata, Mood Journey generation — plus a
real-`MediaPlayer` integration test using a hermetic local fixture (play →
pause → resume → seek → stop, queue auto-advance, theme assertions). Unit
tests never touch the network.

## Limitations

- **First play needs internet.** Each catalogue MP3 downloads once into
  `~/.aura/cache`. On some JDK/network combinations the source certificate
  (Internet Archive or Incompetech) is not trusted — AURA then shows an
  explicit download/TLS error instead of faking playback. Re-running on a
  JDK with updated CA trust, or a different network, resolves it.
- **MP3 only for catalogue tracks.** JavaFX `MediaPlayer` on this platform
  rejects OGG (verified with a local probe), so the catalogue ships MP3
  URLs. Local files in WAV/M4A/AAC/AIFF play through **Open Audio File…**.
- **The catalogue is the built-in fifteen open-licensed songs** (vintage
  Hindi film classics, Kannada krithis, gospel/folk and royalty-free
  instrumentals). Mood Journey and Stretch Me build from that catalogue
  only; there is no streaming service or folder-wide music scanner yet.
- **All state is local** in `data/` (favourites, playlists, notes, stats,
  sketches, challenge progress). There is no account or sync.
- **Live Aura bars need audible output.** On a machine whose audio device
  reports silence the bars can sit near the floor even while playback is
  active.
- The original repository's earlier Explore/Personalisation screens remain
  in the git history; the shipped sidebar shows only pages that fully work.

## Future scope

- Local folder scanner + m3u playlist import/export.
- More activities (lyrics karaoke, drum pad) and additional game modes.
- Theme skins and background intensity control.
- Shareable fingerprint posters straight to a chosen folder.
- Packaging (jpackage installers) and an in-app About/Licences window.

## Contributors

From `git shortlog` across the whole history:

| Contributor | Commits | Role |
| --- | ---: | --- |
| **SHRAVYA** | 27 | Player UI, playback engine, dynamic background, Mood Journey, Live Aura, Sketch Studio, Draw Along, Phase 4 signature features, Phase 5 games, tests, build |
| **Yuktha S Mayya** | 5 | Initial repository; Home and Discovery screen |
| **shreekala** | 3 | My Library: favourites and recently played |
| **VidhushaNaik11** | 1 | Explore and Personalisation (genres, moods, Surprise Me) |

Built strictly with Java and JavaFX only — no HTML, CSS, JavaScript,
Python or web frameworks.

## Music licences

Every track stores its licence on the song object and shows it in the UI.
Audio is never bundled in this repository; each track streams once from its
source and is cached locally.

| Song | Artist | Licence / attribution |
| --- | --- | --- |
| Take Me Out to the Ball Game | Harvey Hindermeyer (1908 recording) | U.S. Library of Congress / Internet Archive — Public Domain (CC0 mark) |
| Amazing Grace | The Beach Family Gospel Band | Wycliffe Bible Translators — CC BY-NC-ND 4.0 via Internet Archive |
| Code Monkey | Jonathan Coulton | Jonathan Coulton — Public Domain (CC0 mark) via Internet Archive |
| Fake It | Brad Sucks | Brad Sucks — CC BY-NC 4.0 via Internet Archive |
| In Your Face | Brad Sucks | Brad Sucks — CC BY-NC 4.0 via Internet Archive |
| Making Me Nervous | Brad Sucks | Brad Sucks — CC BY-NC 4.0 via Internet Archive |
| Total Breakdown | Brad Sucks | Brad Sucks — CC BY-SA 3.0 via Internet Archive |
| Hallelujah, I'm a Bum | Derek Piotr & Dana Borusky | Derek Piotr, Dana Borusky — CC BY-NC-SA 4.0 via Internet Archive |
| Gymnopedie No 1 | Kevin MacLeod | Music by Kevin MacLeod (incompetech.com), licensed under CC BY 3.0 |
| Aankhon Hi Aankhon Mein (C.I.D., 1956) | Geeta Dutt & Mohammed Rafi | VintageSense Indian Vintage Music Collection — CC BY-NC-ND 3.0 via Internet Archive |
| Boojh Mera Kya Naam Re (C.I.D., 1956) | Shamshad Begum | VintageSense Indian Vintage Music Collection — CC BY-NC-ND 3.0 via Internet Archive |
| Aaraam Taaram (Awaaz, 1956) | Kishore Kumar | VintageSense Indian Vintage Music Collection — CC BY-NC-ND 3.0 via Internet Archive |
| Terey Bin Soona Soona Laagey (Anuraag, 1956) | Lata Mangeshkar | VintageSense Indian Vintage Music Collection — CC BY-NC-ND 3.0 via Internet Archive |
| Nodide Venkata Ninna | Bombay Sisters | Bombay Sisters — Krithis of Jagannathadasa (Sangeetha Live Cassettes) — Public Domain Mark 1.0 via Internet Archive |
| Namo Namo Venkatesa | Bombay Sisters | Bombay Sisters — Krithis of Jagannathadasa (Sangeetha Live Cassettes) — Public Domain Mark 1.0 via Internet Archive |

User-selected local files are labelled *“User-selected local file”* and
keep their own rights.
