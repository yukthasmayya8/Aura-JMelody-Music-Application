# AURA — JMelody Music Application

<p align="center">
  <strong>A JavaFX desktop music player that synchronizes its visual atmosphere with real playback.</strong>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Java-17%2B-orange?style=for-the-badge&logo=openjdk&logoColor=white" alt="Java 17+">
  <img src="https://img.shields.io/badge/JavaFX-21.0.2-blue?style=for-the-badge&logo=java&logoColor=white" alt="JavaFX 21.0.2">
  <img src="https://img.shields.io/badge/Maven-3.9%2B-red?style=for-the-badge&logo=apachemaven&logoColor=white" alt="Maven">
  <img src="https://img.shields.io/badge/License-TBD-lightgrey?style=for-the-badge" alt="License TBD">
</p>

AURA is a polished desktop soundspace built with Java and JavaFX. It combines real `MediaPlayer` playback with deterministic, explainable themes that change only when a track actually starts playing.

## ✨ Highlights

- **Real audio playback** — JavaFX `MediaPlayer` controls duration, progress, seeking, pause, resume, stop, and volume.
- **Playback-synchronised themes** — Calm, Classical, Focus, Happy, Energetic, Pop, or Default atmospheres follow actual playback.
- **Preview without playback** — selecting a queue item changes the details but not the theme or audio state.
- **Offline demo catalog** — four royalty-free WAV tracks are generated locally with only the JDK.
- **Local-file support** — open MP3, WAV, M4A, AAC, AIFF, or AIF files.
- **Cache-first loading** — local audio is reused; permitted remote downloads are handled in a background task.
- **Safe track switching** — stale callbacks and old `MediaPlayer` instances cannot interfere with the next track.
- **Complete playback states** — empty, preparing, ready, playing, paused, stopped, completed, and error.
- **JUnit 5 coverage** — theme, cache, clamp, demo, lifecycle, and real-media integration tests.

## 🖥️ Preview

The interface provides:

- A dynamic gradient background and artwork area
- A track title, artist, album or collection, and playback status
- A seek bar with a real current position and duration
- Play/Pause, Stop, Previous, Next, and Volume controls
- A queue for previewing and selecting tracks
- A human-readable explanation for the active visual theme

## 🚀 Quick Start

### Prerequisites

- **JDK 17 or newer**
- **Apache Maven 3.9 or newer**
- A desktop environment with JavaFX/graphics support

Verify the tools:

```bash
java -version
mvn -version
```

### Run

```bash
git clone https://github.com/yukthasmayya8/JMelody-Music-Application-.git
cd JMelody-Music-Application-
mvn javafx:run
```

To launch and immediately start the first queue item:

```bash
mvn javafx:run -Djavafx.args="--play-first"
```

You can also provide a local audio file:

```bash
mvn javafx:run -Djavafx.args="path/to/song.mp3"
```

## 🎧 Using AURA

1. Choose a track in the queue to preview its details.
2. Press **Play** to load and start the selected audio.
3. Use **Pause** or **Resume** to control playback.
4. Drag the seek bar and release it to seek to a new position.
5. Adjust the volume with the volume slider.
6. Press **Stop** or allow a track to finish to return to the Default atmosphere.
7. Use **Open Audio File…** to add a local audio file to the queue.

### Playback and Theme Behavior

| Playback state | Audio behavior | Visual atmosphere |
|---|---|---|
| Selecting / previewing | No playback | Existing theme is unchanged |
| Preparing / Ready | Loading or prepared | Existing theme is retained |
| Playing | Media is playing | The track's resolved theme is applied |
| Paused / Resumed | Position is retained | The current theme is retained |
| Stopped | Player is disposed | Default dark-navy atmosphere |
| Completed / Error | Playback ends or fails | Default dark-navy atmosphere |

Theme resolution uses this priority order:

1. `themeKey`
2. `genre`
3. First matching `mood`
4. Default

Matching is case-insensitive and ignores surrounding whitespace. Theme aliases include `chill`, `study`, `upbeat`, and `workout`.

## 🧪 Testing

Run the complete test suite:

```bash
mvn test
```

The suite covers:

- Theme priority and fallback behavior
- Theme controller state decisions
- Local and remote audio cache resolution
- Volume and seek clamping
- Defensive song metadata handling
- Demo WAV generation and catalog integrity
- A real JavaFX `MediaPlayer` lifecycle test

The real-media integration test starts JavaFX, generates a demo WAV, and verifies play → pause → resume → seek → stop behavior. A desktop display is required for this test.

## 🏗️ Project Structure

```text
JMelody-Music-Application-
├── pom.xml                                  Maven + JavaFX + JUnit configuration
├── README.md                                Project documentation
└── src
    ├── main/java/aura/AuraPlayerApp.java    Application, models, services, and UI
    └── test/java/aura/AuraTests.java       Unit and integration tests
```

The application is intentionally compact: the main application source contains the entry point, song model, playback service, theme service/controller, player view, demo catalog, and demo audio generator.

## 🔧 Architecture

- **`AuraPlayerApp`** initializes demo audio, queue data, playback, themes, and the JavaFX stage.
- **`Song`** holds track metadata and cache state using a builder API.
- **`PlaybackService`** owns the shared `MediaPlayer` and publishes observable playback state and progress.
- **`FileAudioCacheService`** resolves local files or explicitly permitted downloads outside the UI thread.
- **`ThemeService` / `ThemeController`** deterministically map songs to explainable themes based on playback state.
- **`PlayerView`** renders the UI and binds controls to the shared playback and theme services.
- **`DemoAudioGenerator`** creates legal, royalty-free, local WAV demo tracks on first use.

## 📦 Runtime Output

Generated runtime directories are created outside source control as needed:

```text
audio/       Generated demo tracks
 target/       Maven build output
 ~/.aura/cache/  Downloaded or cached remote audio
```

## 🧰 Troubleshooting

### JavaFX does not start

Confirm that Java 17+ is active:

```bash
java -version
mvn -version
```

Run the application from the repository root so relative demo paths resolve correctly.

### Maven cannot download dependencies

Check internet/proxy settings and try:

```bash
mvn clean test
```

### A local file does not play

The file may use a codec unsupported by JavaFX on the current operating system. WAV and MP3 files are the safest starting points. Ensure the file exists and is not corrupted.

### Demo audio is missing or empty

Delete the generated `audio` directory and restart AURA; the application recreates demo WAV files.

## 🤝 Contributing

Contributions are welcome.

1. Fork the repository.
2. Create a feature branch:

   ```bash
   git checkout -b feature/your-feature
   ```

3. Commit focused changes.
4. Run `mvn test`.
5. Open a pull request with a clear description and test evidence.

## 📄 License

No license file has been added to this repository yet. Until one is provided, the repository's default copyright terms apply. The built-in demo audio is generated locally and contains no external copyrighted recording.

## 🙌 Author

**SHRAVYA**  
Email: [shravyaa967@gmail.com](mailto:shravyaa967@gmail.com)

---

<p align="center">Built with Java, JavaFX, and Maven.</p>
