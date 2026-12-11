<div align="center">

# AURA — JMelody Music Application

### A JavaFX Desktop Music Player with Playback-Synchronized Visual Themes

![Java](https://img.shields.io/badge/Java-17%2B-orange)
![JavaFX](https://img.shields.io/badge/JavaFX-21.0.2-blue)
![Maven](https://img.shields.io/badge/Maven-3.9%2B-red)
![Project](https://img.shields.io/badge/Project-Academic%20Micro%20Project-blueviolet)

**Music playback with a visual atmosphere that changes along with the music.**

</div>

AURA (JMelody Music Application) is a desktop music player developed using Java and JavaFX. It combines audio playback, music-library browsing, and dynamic visual themes in one application.

The player uses JavaFX `MediaPlayer` for actual audio playback. It also includes a theme-resolution system that uses track metadata to select the visual atmosphere. Other features include local audio-file support, an offline demonstration catalogue, audio caching, queue management, and playback-state handling.

---

## Quick Overview

### Quick Start

**Requirements:** JDK 17+, Maven 3.9+, and a desktop environment with JavaFX graphics support.

```bash
git clone https://github.com/yukthasmayya8/Aura-JMelody-Music-Application.git
cd Aura-JMelody-Music-Application
mvn javafx:run
```

To start with the first available track:

```bash
mvn javafx:run -Djavafx.args="--play-first"
```

To open a local audio file:

```bash
mvn javafx:run -Djavafx.args="path/to/song.mp3"
```

### Key Features

- Real audio playback using JavaFX `MediaPlayer`.
- Play, pause, resume, stop, previous, and next controls.
- Music-library browsing and track selection.
- Dynamic themes based on track metadata.
- Queue preview without automatically starting playback.
- Support for common local audio formats.
- Locally generated demonstration audio for offline use.
- Cache-first audio loading and background downloads.
- Playback lifecycle and error handling.
- Automated tests using JUnit 5.

---

## Screenshots and Demo

AURA has a visual interface with different themes, so screenshots of the running application are useful for understanding the project.

**Home Screen**

<!-- Add the actual home-screen screenshot to the repository and replace the path below. -->
<!-- ![AURA Home Screen](docs/screenshots/home-screen.png) -->

**Music Library**

<!-- ![AURA Music Library](docs/screenshots/music-library.png) -->

**Playback and Dynamic Themes**

<!-- ![AURA Playback and Themes](docs/screenshots/playback-themes.png) -->

**Application Demo**

<!-- Add a GIF demonstrating track selection, playback controls, and theme changes. -->
<!-- ![AURA Demo](docs/screenshots/aura-demo.gif) -->

---

## 1. Features and Functionalities

### 1.1 Audio Playback Management

AURA uses JavaFX `MediaPlayer` to manage actual audio playback.

The playback system supports:

- Play and pause operations.
- Resume playback from the previously retained position.
- Stop playback and dispose of the active player.
- Previous and next track navigation.
- Real-time playback progress tracking.
- Track duration retrieval.
- Seeking to a selected playback position.
- Volume adjustment through a slider.
- Playback completion and error handling.

The playback implementation manages the active media-player instance and makes playback state and progress information available to the interface.

### 1.2 Playback-Synchronized Visual Themes

AURA changes its visual appearance according to the theme resolved for the currently playing track.

The available themes include:

| Theme | Description |
|---|---|
| Calm | A relaxed visual atmosphere. |
| Classical | An atmosphere associated with classical music. |
| Focus | A visually focused environment. |
| Happy | A bright and positive atmosphere. |
| Energetic | A vibrant visual atmosphere. |
| Pop | A pop-oriented visual atmosphere. |
| Default | The default dark-navy appearance. |

Theme selection uses track metadata such as `themeKey`, `genre`, and `mood`. The theme-resolution process is explained in Section 3.

### 1.3 Music Library and Queue Management

AURA provides separate views for the main application and the music library.

Users can browse available tracks, inspect their information, and select songs from the collection.

The queue supports:

- Browsing available tracks.
- Previewing track information.
- Selecting a track.
- Previous and next track navigation.

Selecting a queue item updates the displayed track information without automatically starting playback. This allows users to explore the collection without interrupting the currently playing track.

### 1.4 Offline Demonstration Catalogue

AURA includes a built-in demonstration catalogue containing locally generated WAV audio.

The demonstration files are generated using the Java Development Kit through the `DemoAudioGenerator` component.

This provides:

- A ready-to-use collection for testing the player.
- No dependency on external music downloads for the built-in tracks.
- Local audio generation during application initialization when required.
- Audio files that can be used for playback and testing.

### 1.5 Local Audio File Support

Users can import audio files directly from their system through the **Open Audio File...** functionality.

Supported file extensions include:

- MP3
- WAV
- M4A
- AAC
- AIFF
- AIF

Imported files can be added to the playback queue and played through the application's playback system.

Actual codec support depends on the JavaFX media implementation and the operating system.

### 1.6 Cache-First Audio Loading

AURA uses a cache-first approach when resolving audio resources.

The `FileAudioCacheService` handles audio-file resolution and reuses locally available resources wherever possible.

Its responsibilities include:

- Checking for an existing local audio resource.
- Reusing available cached files.
- Handling permitted remote audio downloads.
- Performing download-related work through background tasks.
- Providing the resolved audio resource to the playback system.

Background loading keeps longer-running file operations away from the JavaFX UI thread, helping the interface remain responsive.

### 1.7 Playback Lifecycle and State Management

The application handles multiple playback states to keep the interface and media player in sync.

| State | Description |
|---|---|
| Empty | No active track is available. |
| Preparing | The selected audio resource is being loaded. |
| Ready | The media player is prepared for playback. |
| Playing | Audio playback is active. |
| Paused | Playback is temporarily suspended. |
| Stopped | Playback has been stopped and the player disposed. |
| Completed | The current track has finished playing. |
| Error | An error occurred during media preparation or playback. |

The playback implementation manages transitions between these states and makes the relevant information available to the interface.

### 1.8 Safe Track Switching

Switching tracks involves more than creating a new media player. Events and callbacks from an earlier player must not affect the newly selected track.

AURA includes safeguards for:

- Disposing of previous `MediaPlayer` instances.
- Preventing stale callbacks from modifying the current playback state.
- Keeping the active player consistent during track transitions.
- Ensuring playback-related interface updates correspond to the current media session.

These safeguards help avoid incorrect playback information when users move between tracks.

---

## 2. Application Interface

The JavaFX interface includes the following components:

| Interface Component | Functionality |
|---|---|
| Home View | Main application interface and player experience. |
| Library View | Displays the available music collection. |
| Dynamic Background | Displays gradient-based visual atmospheres. |
| Artwork Area | Provides the track artwork display region. |
| Track Information | Displays title, artist, and album or collection. |
| Playback Status | Communicates the current playback state. |
| Seek Bar | Displays playback progress and supports seeking. |
| Play/Pause Controls | Starts, pauses, and resumes playback. |
| Stop Control | Stops playback and disposes of the active player. |
| Previous/Next Controls | Navigates through the playback queue. |
| Volume Slider | Adjusts playback volume. |
| Track Queue | Allows users to browse and preview tracks. |
| Theme Explanation | Displays a human-readable explanation of the active visual theme. |
| Audio File Selection | Opens supported local audio files. |

---

## 3. Theme Resolution and Playback Behaviour

### 3.1 Theme Resolution Priority

AURA determines the visual theme using track metadata in the following priority order:

1. `themeKey` — Explicit theme information provided for the track.
2. `genre` — Theme identification based on the track's genre.
3. First matching `mood` — Theme identification using the first recognized mood.
4. Default — Used when no supported theme can be resolved.

Theme matching follows these rules:

- Matching is case-insensitive.
- Surrounding whitespace is ignored.
- Supported aliases are recognized during theme resolution.
- The default theme is used when no valid match is found.

Supported aliases include:

| Alias | Theme Interpretation |
|---|---|
| `chill` | Calm |
| `study` | Focus |
| `upbeat` | Happy / energetic |
| `workout` | Energetic |

### 3.2 Playback and Theme Behaviour

The theme is determined by the track that is actually playing, not merely by the track selected in the queue.

| Playback State | Audio Behaviour | Visual Atmosphere |
|---|---|---|
| Selecting / Previewing | No playback initiated. | Existing theme remains unchanged. |
| Preparing / Ready | Audio is loading or prepared. | Existing theme is retained. |
| Playing | Media is actively playing. | Resolved track theme is applied. |
| Paused | Playback is suspended. | Current theme is retained. |
| Resumed | Playback continues from the retained position. | Current theme is retained. |
| Stopped | Player is disposed. | Default dark-navy atmosphere. |
| Completed | Playback has ended. | Default dark-navy atmosphere. |
| Error | Playback or preparation has failed. | Default dark-navy atmosphere. |

---

## 4. Technology Stack

| Technology | Version | Purpose |
|---|---|---|
| Java | 17+ | Primary programming language. |
| JavaFX | 21.0.2 | Desktop user interface and media playback. |
| Apache Maven | 3.9+ | Project build and dependency management. |
| JUnit 5 | As configured in `pom.xml` | Automated unit and integration testing. |

---

## 5. Architecture and Implementation

AURA's implementation is divided into application views, catalogue and track-related components, playback management, audio caching, and theme handling.

### 5.1 Application Entry Point — `AuraPlayerApp`

`AuraPlayerApp` initializes the application and brings together its primary components.

Its responsibilities include:

- Initializing the demonstration audio catalogue.
- Setting up queue data.
- Initializing playback and theme functionality.
- Creating and configuring the JavaFX stage.
- Setting up the application interface.
- Managing application startup.

### 5.2 Home Interface — `HomeView`

`HomeView` provides the main application screen.

It contains the primary player experience, including the track display, playback-related controls, and visual presentation.

### 5.3 Music Library — `LibraryView`

`LibraryView` handles the music-library interface.

It allows users to browse the available collection and select tracks. Track selection and actual playback remain separate operations.

### 5.4 Catalogue Management — `CatalogueService`

`CatalogueService` handles music-catalogue operations and provides access to the available track information.

It supports the organization and retrieval of catalogue entries used by the application's views and playback functionality.

### 5.5 Song Model — `Song`

`Song` represents an individual music track.

It maintains track metadata and associated audio information, including cache-related details. The model uses a builder-based API to construct song instances.

### 5.6 Playback Management

The playback implementation manages the active JavaFX `MediaPlayer` instance.

Its responsibilities include:

- Creating and managing the active media player.
- Controlling playback operations.
- Publishing playback-state information.
- Tracking current playback position and duration.
- Supporting seeking and volume adjustment.
- Handling completion and error callbacks.
- Managing player disposal during track transitions.
- Preventing outdated callbacks from affecting a new track.

### 5.7 Audio Cache Management — `FileAudioCacheService`

`FileAudioCacheService` manages audio-resource resolution.

It checks locally available resources before using permitted remote downloads. Download-related work is performed through background tasks rather than blocking the JavaFX interface.

### 5.8 Theme Management — `ThemeService` and `ThemeController`

Theme handling has two main parts.

**ThemeService**

- Resolves a track's theme from its metadata.
- Applies the `themeKey → genre → mood → Default` priority.
- Handles case-insensitive matching.
- Supports configured aliases.
- Provides a default fallback.

**ThemeController**

- Handles theme changes based on playback state.
- Keeps the existing theme during queue preview and preparation.
- Applies the resolved theme when playback begins.
- Returns to the default atmosphere after stopping, completion, or playback errors.

### 5.9 Demonstration Audio — `DemoAudioGenerator`

`DemoAudioGenerator` creates the application's built-in demonstration WAV files locally using the JDK.

This provides demonstration audio without requiring externally sourced music recordings.

---

## 6. Project Structure

The source is organized into separate Java classes for the application views, catalogue, track representation, and supporting functionality.

```text
Aura-JMelody-Music-Application/
│
├── pom.xml
├── README.md
│
└── src/
    ├── main/
    │   └── java/
    │       └── aura/
    │           ├── AuraPlayerApp.java
    │           ├── HomeView.java
    │           ├── LibraryView.java
    │           ├── CatalogueService.java
    │           ├── Song.java
    │           └── ...
    │
    └── test/
        └── java/
            └── aura/
                └── ...
```

The tree highlights the principal application classes rather than listing every source file. Additional classes and test files are maintained in their respective source directories.

---

## 7. Getting Started

### 7.1 Prerequisites

The following software is required to build and run AURA:

- JDK 17 or newer.
- Apache Maven 3.9 or newer.
- A desktop environment with JavaFX and graphics support.

Verify the installed versions:

```bash
java -version
mvn -version
```

### 7.2 Clone the Repository

```bash
git clone https://github.com/yukthasmayya8/Aura-JMelody-Music-Application.git
```

### 7.3 Navigate to the Project Directory

```bash
cd Aura-JMelody-Music-Application
```

### 7.4 Run the Application

```bash
mvn javafx:run
```

To launch the application and start the first available track:

```bash
mvn javafx:run -Djavafx.args="--play-first"
```

To launch the application with a local audio file:

```bash
mvn javafx:run -Djavafx.args="path/to/song.mp3"
```

---

## 8. Using AURA

1. **Open the application:** Launch AURA and explore the home screen.
2. **Browse the library:** Open the library view to explore available tracks.
3. **Select a track:** Choose a song to preview its information.
4. **Start playback:** Press Play to begin audio playback.
5. **Pause or resume:** Use the playback controls to pause or continue the current track.
6. **Seek:** Drag the seek bar to move to a different playback position and release it.
7. **Adjust volume:** Use the volume slider to change the audio level.
8. **Navigate tracks:** Use Previous and Next to move through the queue.
9. **Open local audio:** Use the Open Audio File option to select a supported file from the system.

---

## 9. Testing and Verification

AURA includes a JUnit 5 test suite covering its core functionality and selected integration scenarios.

Run the complete test suite using:

```bash
mvn test
```

### 9.1 Test Coverage

| Test Area | Verification |
|---|---|
| Theme Resolution | Theme priority, matching, aliases, and fallback behaviour. |
| Theme Controller | Playback-state-based theme decisions. |
| Audio Cache | Local and remote audio-cache resolution. |
| Volume Management | Volume-value clamping. |
| Seeking | Seek-position clamping. |
| Song Metadata | Defensive handling of song metadata. |
| Demo Audio | WAV generation and catalogue integrity. |
| Media Integration | JavaFX `MediaPlayer` lifecycle operations. |

### 9.2 Real-Media Integration Test

The real-media integration test initializes JavaFX, generates demonstration WAV audio, and exercises the media-player lifecycle.

The test verifies the following sequence:

```text
Play
  |
  v
Pause
  |
  v
Resume
  |
  v
Seek
  |
  v
Stop
```

The test exercises actual JavaFX media-player behaviour rather than relying exclusively on simulated playback states.

**Environment requirement:** A desktop display with JavaFX graphics support is required to execute this integration test. Headless environments may not provide the required graphics support.

---

## 10. Runtime Output and Storage

AURA generates certain runtime directories as needed.

| Directory | Purpose |
|---|---|
| `audio/` | Stores locally generated demonstration tracks. |
| `target/` | Contains Maven build output. |
| `~/.aura/cache/` | Stores downloaded or cached remote audio resources. |

These directories are separate from the main Java source implementation.

---

## 11. Troubleshooting

### 11.1 JavaFX Does Not Start

- Verify that JDK 17 or newer is active.
- Check the installed Maven version.
- Ensure that the application is launched from the repository root.
- Confirm that the environment supports JavaFX graphics.

Check the installed versions:

```bash
java -version
mvn -version
```

### 11.2 Maven Cannot Download Dependencies

Check the following:

- Internet connectivity.
- Proxy configuration.
- Maven settings.
- Dependency repository availability.

Try rebuilding the project:

```bash
mvn clean test
```

### 11.3 A Local Audio File Does Not Play

The selected file may use a codec unsupported by JavaFX on the current operating system.

WAV and MP3 are recommended starting formats.

Also verify that:

- The file exists at the specified location.
- The file is not corrupted.
- The audio format is supported by the installed JavaFX media implementation.

### 11.4 Demonstration Audio Is Missing or Empty

If the generated demonstration audio is missing or invalid:

1. Close the application.
2. Delete the generated `audio/` directory.
3. Restart AURA.

The application can recreate the demonstration WAV files when required.

---

## 12. Development and Contributions

AURA was developed collaboratively as part of an academic Java Technologies micro project.

The project can be extended with improvements to playback functionality, music-library management, audio handling, and visual themes.

For contributions:

1. Fork the repository.
2. Create a feature branch:

   ```bash
   git checkout -b feature/your-feature
   ```

3. Make focused changes.
4. Run the test suite:

   ```bash
   mvn test
   ```

5. Commit your changes with a descriptive message.
6. Open a Pull Request with a clear description and relevant test evidence.

---

## 13. Project Team

Developed collaboratively by:

| Team Member |
|---|
| Shravya |
| Shreekala |
| Vidhusha Shaniyar Naik |
| Yuktha S. Mayya |

---

## 14. License

No license has been specified for this repository.

Until a license is added, the project remains subject to default copyright restrictions. No permission to redistribute, modify, or reuse the project should be assumed.

---

<div align="center">

### AURA — Where Music Meets Atmosphere

**Built with Java, JavaFX, and Maven.**

</div>
