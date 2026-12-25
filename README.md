# AURA — JMelody Music Application

**AURA is a desktop music player that does more than play audio: the whole
screen breathes with the song that is actually playing, and while the music
runs you can draw, trace, tap rhythms, breathe and tend a mood garden —
without ever interrupting playback.**

## Who is it for

- **Listeners who want a player that stays on their machine** — no account,
  no ads, no cloud sync; your files, favourites and stats live in `data/`
  on this device only.
- **Kids (and the adults setting up for them)** — Kids Mode restricts the
  queue to the verified public-domain subset and hides everything else.
- **People who like making things while they listen** — sketch, trace
  guided lessons in time with the music, play rhythm games, keep notes and
  moment pins from a dock that never steals the music.
- **Java/JavaFX learners** — a complete desktop app (real audio, Canvas
  visualisation, generated PNGs, JSON persistence) built with the standard
  JavaFX stack only: no web tech anywhere.

## The problem

Music players are static: you press play, a progress bar moves, and nothing
else changes. Listening is an emotional activity — a calm song and an
energetic song *feel* different — but the interface never reflects that.
Worse, most modern players push accounts, ads and cloud sync, and give you
nothing to *do* while a song plays.

## The solution

AURA is built strictly with **Java 17 + JavaFX 21 + Maven** (no HTML, CSS,
JavaScript, Python or web frameworks) and delivers an eight-page app —
**Home · Player · My Library · Relax · Create · Companion · Insights ·
Settings** — built around one rule: **there is exactly one
`PlaybackService`.** Every page only reads playback state (or adjusts
volume); nothing creates a second player, and every animation timer stops
when its page closes.

Highlights:

1. **Real playback** — play/pause/seek/volume, queue with shuffle & repeat,
   rate and equaliser presets, sleep timer with fade-out, favourites,
   playlists, search, keyboard shortcuts, and your own files via My Music
   import (folder button, drag-and-drop, `--import=<path>`).
2. **A living background** — an aurora drawn on a JavaFX `Canvas` from the
   *current theme colours + real spectrum energy*. Themes change only when
   a song actually plays; pause slows the motion, stop returns it to rest.
3. **Sessions & journeys** — mood check-in presets and a generated
   Mood Journey, each step explained in one honest line drawn from real
   catalogue metadata (tempo, mood, language where it exists).
4. **Relax & Create** — guided breathing (4-4 / box / 4-7-8) with
   breath-synced volume, six music-reactive ambient scenes, unwind games,
   Sketch Studio, and **Draw Along 2.0**: six lessons with rendered
   thumbnails, a demo pen, a ghost guide and three difficulties.
5. **Companion dock** — quick notes, tasks and moment pins in an
   always-on-top dock, plus a focus timer; it reads the player, never
   drives it.
6. **Honest sharing** — a per-song **Song Card PNG**, licence-gated audio
   copy-out (PD/CC0/CC BY/CC BY-SA allowed; NC/ND refused *with the
   recorded licence quoted back*), and playlist export to JSON/M3U
   (metadata only — never audio bytes) behind a Playlists tab.
7. **Private, local data** — Insights computes minutes, streaks and a
   7-day chart from `data/stats.json` *on this device*. No database, no
   analytics, nothing leaves your computer.
8. **Famous open-licensed songs** — a curated catalogue of fifteen
   well-known vocal tracks (public domain / Creative Commons): vintage
   Hindi film classics by Geeta Dutt, Mohammed Rafi, Shamshad Begum,
   Kishore Kumar and Lata Mangeshkar, Kannada krithis by the Bombay
   Sisters, plus gospel, folk and royalty-free instrumentals — each with
   its licence stored and shown per song. Each MP3 downloads once into a
   local cache and is reused offline afterwards.

## Screenshots

Every image below is a real capture of the running application (the Song
Card PNG is rendered by the app's own `SongCard` code).

| Page | What you are looking at |
| --- | --- |
| **Home** — hero, mood shortcuts, search, Stretch Me recommendations with honest reasons from your own history | ![Home](screenshots/home.png) |
| **Player** — real playback, Live Aura spectrum, transport, focus session, fingerprint poster | ![Player](screenshots/player.png) |
| **Player → share row** — Song Card + Save audio file… with the licence reason shown inline | ![Player share](screenshots/player-share.png) |
| **Player → licence refusal** — Amazing Grace (CC BY-NC-ND): Save disabled, recorded licence quoted | ![Licence refused](screenshots/player-share-licence-refused.png) |
| **Song Card PNG** — 1080×1080 card rendered locally by AURA | ![Song Card](screenshots/song-card.png) |
| **Mood Journey** — a generated six-step queue from Calm to Energetic, one reason per step | ![Mood Journey](screenshots/mood-journey.png) |
| **My Library → Playlists** — create/rename/delete, Add songs, Play all, Export JSON/M3U, Import; share = metadata only | ![Playlists](screenshots/library-playlists.png) |
| **My Library → filters** — Language / Occasion / Artist chips over real metadata | ![Filters](screenshots/library-filter-language.png) |
| **My Music import** — your own audio files join the library | ![My Music](screenshots/mymusic-import.png) |
| **Create → Draw Along 2.0** — lesson thumbnails, ghost guide, demo pen, difficulties | ![Draw Along 2.0](screenshots/create-along-2.png) |
| **Create → Sketch Studio** — tools, palette, undo/redo, save to gallery while music plays | ![Sketch Studio](screenshots/sketch-studio.png) |
| **My Artwork** — every sketch you saved, re-rendered from its stroke history | ![My Artwork](screenshots/my-artwork.png) |
| **Relax → Beat Catcher** — tap each lane the moment its note reaches the hit line | ![Beat Catcher](screenshots/beat-catcher.png) |
| **Insights** — minutes actually listened, streaks, 7-day chart, daily challenge | ![Insights](screenshots/my-listening.png) |
| **Settings** — Backup & restore (zip of `data/`) and Credits | ![Settings](screenshots/settings-backup-credits.png) |

## Feature overview

| Area (sidebar order) | What works today |
| --- | --- |
| **0 · Home** | Featured song, mood shortcuts, search, Stretch Me (Familiar → Surprise slider, every recommendation carrying an honest reason from your own history), Mood Journey generator (start → target mood, one explanatory line per hop, **Play Journey**), session presets from the mood check-in |
| **1 · Player** | Play/pause/stop, prev/next, seek, volume, shuffle, repeat (off/one/all), playback rate, equaliser presets, sleep timer with volume fade, Live Aura spectrum, focus-session timer, Song Fingerprint PNG poster, **share row** (Song Card PNG + licence-gated Save audio file…), Open Audio File… (MP3, WAV, M4A, AAC, AIFF) |
| **2 · My Library** | Four tabs — Favourites, Recently Played, My Music (import your own files via folder button / drag-and-drop / `--import=<path>`), **Playlists** (new/rename/delete, Add songs from catalogue ∪ favourites ∪ history ∪ My Music, Play all, per-row Play/Remove, Export JSON/M3U, Import with honest skip counts). Language / Occasion / Artist filter chips over real metadata; chips hide on the Playlists tab where they would filter nothing visible |
| **3 · Relax** | Guided breathing (4-4, box, 4-7-8) with breath-synced volume ramps through the one shared player, wind-down sequence, stress-buster games (Beat Catcher, Ripple Pond, Mood Garden), six ambient Canvas scenes + fullscreen Visual Mode, near-black unwind overlay, reduce-motion support |
| **4 · Create** | Sketch Studio (pen/eraser, palette, undo/redo, save PNG → My Artwork) and **Draw Along 2.0** — 6 lessons (Wave, Spiral, Heart, Star, Loops, Zigzag) with rendered thumbnails, an animated demo pen, Solid→Ghost→Off guides, Easy/Normal/Hard difficulties feeding the real scorer tolerance, pace dot driven by actual playback, dual path+edge trace scoring |
| **5 · Companion** | Always-on-top dock: quick notes, tasks, moment pins, focus timer. Dock and pages only read playback state; the dock never pauses the music, and its timers stop when it closes |
| **6 · Insights** | Minutes actually listened (PLAYING only), day streak, songs played, challenges earned, 7-day bar chart, top songs, daily practice challenge with progress |
| **7 · Settings** | 8 themes, Easy/Kids/Travel modes (Kids = PD-only queue; Travel = offline gate), font scale, reduce motion, phone-width preview (`--phone`), dock position/size, **Backup & restore** (zip of `data/`), Credits page with real licences. No dead buttons — unfinished features are hidden, not hyped |
| Cross-cutting | Licence gate on audio copy-out (`LicencePolicy` decides from the recorded licence alone; PD/CC0/CC BY/CC BY-SA pass, NC/ND refused with the licence quoted back); Song Card PNG (pure Java2D); playlist JSON (`.aura-playlist.json` v1) + M3U (metadata only); one-time MP3 download to `~/.aura/cache`, then offline; keyboard shortcuts (Space, Ctrl+←/→, Ctrl+↑/↓, Ctrl+S, Ctrl+T, Ctrl+F, Ctrl+Z/Y) |

## Architecture

```mermaid
flowchart TB
    subgraph shell["AuraPlayerApp — window shell"]
        Sidebar["Sidebar navigation (8 pages)"]
        Mini["Mini-player bar"]
        Pages["Page stack (ScrollPane-wrapped)"]
    end

    subgraph ui["aura.ui + root views — one node per page"]
        Home["Home (Journey · Stretch Me · Sessions)"]
        Player["PlayerView (transport · spectrum · share row)"]
        Library["LibraryView (4 tabs)"]
        Playlists["PlaylistsPanel"]
        Relax["Relax (breathing · scenes · games)"]
        Create["StudioView (Sketch · Draw Along 2.0)"]
        Companion["Companion dock + Notes"]
        Insights["Insights (stats · streaks · challenge)"]
        Settings["Settings (modes · themes · backup)"]
    end

    subgraph core["aura.service — the single shared engine"]
        Playback["PlaybackService (one JavaFX MediaPlayer)"]
        Queue["PlayQueue"]
        Export["LicencePolicy gate → AudioExport · PlaylistIo"]
        Focus["FocusSession · SleepTimer · EqualizerPresets"]
        SpectrumRec["SpectrumRecorder"]
        Cache["FileAudioCacheService → ~/.aura/cache"]
    end

    subgraph theme["aura.theme — playback-synchronised look"]
        Themes["ThemeService (deterministic priority)"]
        Canvas["Canvas aurora redrawn every 50 ms"]
    end

    subgraph store["aura.store — local JSON under data/ (no database)"]
        Stats["ListeningStats"]
        Challenge["DailyChallenge"]
        Garden["MoodGarden"]
        Other["PlaylistStore · NotesStore · JsonMini"]
    end

    subgraph activity["aura.activity — Create & Relax (reads state, never owns it)"]
        Sketch["Sketch Studio + GalleryStore"]
        Along["Draw Along 2.0: Lesson · GuidePath · DemoPen · Pacing · StrokeScorer · Sobel"]
        Games["Beat Catcher · Ripple Pond · Mood Garden"]
        Peak["PeakDetector (spectral-flux onsets)"]
        Cards["SongCard PNG · FingerprintPoster"]
    end

    Catalog["DemoCatalog — Internet Archive + Incompetech (open licences)"]

    Sidebar --> Pages
    Pages --> ui
    ui --> core
    Relax --> activity
    Create --> activity
    Catalog --> Cache --> Playback
    Playback --> SpectrumRec
    Playback --> Peak
    SpectrumRec --> Cards
    Playback --> Themes --> Canvas
    core --> store
```

Design rule that holds everywhere: **there is exactly one
`PlaybackService`.** Views, the dock, scenes and activities only *read*
playback state, theme and spectrum, or adjust volume. No activity ever
creates a `MediaPlayer`, ever pauses the music, or leaves an
`AnimationTimer` running after its page is closed.

## Run

Requirements: **JDK 17+** (built and tested on JDK 21) and **Maven 3.9+**.

```bat
git clone https://github.com/yukthasmayya8/Aura-JMelody-Music-Application.git
cd Aura-JMelody-Music-Application
mvn test            # 286 unit/integration tests
mvn javafx:run      # launches AURA
```

On the **first** playback of a catalogue track (internet required) the MP3
is downloaded once into `~/.aura/cache` and reused offline after that. To
play your own files use **Open Audio File…** on the Player page or import
them under **My Library → My Music**.

### Demo launch flags (used by the demo script and screenshots)

| Flag | Effect |
| --- | --- |
| `mvn javafx:run -Djavafx.args="--play-first"` | start playing the first queue track on launch |
| `... --page=home\|player\|library\|relax\|create\|companion\|insights\|settings` | open directly on that page (`playdo`/`drawalong` aliases route to Create) |
| `... --section=along` / `--activity=along` | open Draw Along 2.0 on the Create page |
| `... --journey-demo` | generate a real Mood Journey on open |
| `... --game=beat\|ripple\|garden` | open an unwind game |
| `... --mode=kids\|easy\|travel --theme=<id> --font=<scale> --phone` | start with a mode / theme / font scale / phone-width preview |
| `... --session=<preset>` / `--visual[=<scene>]` / `--dock` | session preset, Visual Mode scene, show the Companion dock |
| `... --import=<path>` | import a local audio file into My Music on launch |

Example: `mvn javafx:run -Djavafx.args="--page=create --activity=along --play-first"`.

## 2-minute demo script

1. **Home (0:00)** — Press **▶ Play featured song**, or hit a mood chip and
   press **▶ Play** on a card (try *Code Monkey*). Real singing starts and
   the entire background becomes a moving theme-coloured aurora. Merely
   previewing or clicking never changes the background — only playback does.
2. **Player + sharing (0:30)** — Pause (colours stay, motion slows), resume,
   seek, favourite ♥, Shuffle/Repeat. Scroll to the **share row**: on this
   public-domain track **Save audio file…** is enabled; press **Next** to a
   CC BY-NC-ND track and watch Save disable itself with the recorded
   licence quoted as the reason. **Song Card** renders a 1080×1080 PNG
   either way.
3. **Mood Journey (1:00)** — Choose From **Calm** To **Energetic**, press
   **Generate Journey**, read the six one-line reasons, then **Play
   Journey** — the player walks the queue automatically.
4. **My Library (1:25)** — Filter chips narrow by language/occasion;
   **My Music** shows an imported file; the **Playlists** tab holds your
   playlists (Export JSON/M3U writes metadata-only files; Import counts
   its skips honestly instead of faking success).
5. **Create (1:45)** — While a song plays, open **Create → Draw Along 2.0**:
   pick the *Loops* thumbnail, press **▶ Watch demo pen**, switch the guide
   to **Ghost**, set **Hard**, trace it, and **Score my trace** — the pace
   dot only moved while the music played.
6. **Insights + Settings (1:55)** — Real minutes/streak/7-day chart;
   **Settings → Backup & restore** zips `data/`; change theme/font/mode
   live. Everything persists in `data/` after relaunch.

## Tests

```bat
mvn test
```

**286 tests, all green** (`mvn clean test` → BUILD SUCCESS, verified
2026-12-25). They cover the pure logic of every feature: queue/shuffle/
repeat, playlists, notes and JSON round-trips, undo/redo and stroke
rendering, Draw Along's dual path/edge scoring, demo-pen maths, lesson
catalogue, Sobel edges, tempo pacing, Stretch Me reasons, Journey
generation, spectral-flux peak detection, Mood Garden growth, streaks and
listening stats, gallery file names, theme selection, cache rules,
**licence/export policy (catalogue allow-set = exactly the 6 PD/CC0/CC BY/
CC BY-SA ids, byte-identical copies, never-clobber, honest refusals)**,
Song Card/playlist file formats, Item 6 metadata migration, settings
modes, session presets, scene maths — plus a real-`MediaPlayer`
integration test using a hermetic local fixture (play → pause → resume →
seek → stop, queue auto-advance, theme assertions). Unit tests never
touch the network.

## Limitations

- **First play needs internet.** Each catalogue MP3 downloads once into
  `~/.aura/cache`. On some JDK/network combinations the source certificate
  is not trusted — AURA then shows an explicit download/TLS error instead
  of faking playback. Re-running on a JDK with updated CA trust, or a
  different network, resolves it.
- **MP3 only for catalogue tracks.** JavaFX `MediaPlayer` on this platform
  rejects OGG (verified with a local probe), so the catalogue ships MP3
  URLs. Local files in WAV/M4A/AAC/AIFF play via Open Audio File… / My
  Music import.
- **The catalogue is the built-in fifteen open-licensed songs.** Journey,
  Stretch Me and Kids Mode build from that catalogue (Kids Mode: the
  verified public-domain subset only, which is deliberately thin). There
  is no streaming service and no folder-wide auto-scanner — import is
  explicit, per folder/file.
- **Audio copy-out follows the recorded licence, not your preference.**
  PD/CC0/CC BY/CC BY-SA may be copied; NC/ND tracks refuse with the reason
  shown. Playlist JSON/M3U export carries metadata and local paths only —
  never audio bytes.
- **All state is local** in `data/` (favourites, playlists, notes, tasks,
  pins, stats, sketches, challenge progress). No database, no account,
  no sync.
- **Live Aura bars need audible output.** On a machine whose audio device
  reports silence the bars can sit near the floor even while playback is
  active.

## Mobile readiness (documented path — not claimed)

AURA is a **desktop** JavaFX app; no mobile build exists and none is
claimed. The `--phone` flag previews a phone-width layout on the desktop
for layout checking only. The documented route to mobile is **Gluon
Mobile** (same JavaFX/Canvas codebase, Gluon Attach services for native
APIs) — that port has **not** been built or verified, and the current UI
has not been touch-tested. Treat mobile as a roadmap item, not a feature.

## Future scope

- Gluon Mobile build (see above) and touch-first layout pass.
- Folder-wide library scan (today: explicit per-folder/file import).
- More catalogue tracks from CC0/PD sources only, each with recorded
  licence metadata.
- Additional activities (lyrics sing-along, drum pad) and game modes.
- Theme skins and background-intensity control.

## Contributors

From `git shortlog -sne` across the whole history (counts include this
README commit):

| Contributor | Commits | Role |
| --- | ---: | --- |
| **SHRAVYA** | 41 | Everything in the current app: playback engine, sidebar pages, dynamic background, Companion dock, Relax/Create activities, Draw Along 2.0, sessions, scenes, settings, import & filters, licence-gated export, class-split tooling, tests, build |
| **Yuktha S Mayya** | 5 | Initial repository; Home and Discovery screen |
| **shreekala** | 3 | My Library: favourites and recently played |
| **VidhushaNaik11** | 1 | Explore and Personalisation (genres, moods, Surprise Me) |
| **Count note** | — | Run `git shortlog -sne` yourself — the numbers above are generated from it, never estimated |

Built strictly with Java and JavaFX only — no HTML, CSS, JavaScript,
Python or web frameworks.

## Music licences

Every track stores its licence on the song object and shows it in the UI.
Audio is never bundled in this repository; each track streams once from
its source and is cached locally. **Export policy:** PD / CC0 / CC BY /
CC BY-SA tracks may be copied out of AURA; anything NC/ND (or with no
recorded licence) is refused, with the reason quoted from the stored
licence — the gate never guesses.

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

User-selected local files are labelled *"User-selected local file"* and
keep their own rights.

