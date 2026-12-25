# AURA — JMelody Music Application

AURA is a JavaFX desktop music application built with **Java 17 + JavaFX 21 + Maven**.
It focuses on a clean, dark neon-purple music experience with real playback, a persistent mini-player, and a devotional/Carnatic demo catalog.

## What this version includes

- **Real playback** (one shared PlaybackService): play/pause/next/previous, seek, volume, shuffle, repeat, queue, rate/equalizer/sleep timer (existing app features).
- **Clean neon-purple desktop UI** (Java/JavaFX only): sidebar navigation, content area, and a persistent mini-player bar.
- **Devotional + variety demo catalog** (Internet Archive/open-licensed audio, no bundled audio files):
  - Bombay Sisters — Haridasa Krithis (Carnatic devotional, raga-based)
  - Puttur Narasimha Nayak — *Satyavantara Sangha*, *Haribhajane Maado*, *Vijaya Kavacha* (Dasara Pada / devotional)
  - Variety tracks for demo: *Code Monkey* (Jonathan Coulton), *Making Me Nervous* / *Fake It* (Brad Sucks), *Gymnopedie No. 1* (Kevin MacLeod)
- **Official album recordings only** for the devotional catalog (no live performances, no explanation tracks).
- **No HTML/CSS/JS** added to the project source (Java-only UI changes).

## Notes

- Audio is streamed/downloaded from Internet Archive or source URLs by the app's existing cache/playback flow (not stored in this repo).
- Song licences/attribution are kept in the catalog entries.
- The project also contains existing AURA modules/features (library, relax, create, companion, insights, settings) from the original codebase.

## Tech stack

- Java 17
- JavaFX 21 (javafx-controls, javafx-media)
- Maven
- JUnit 5 (tests)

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


