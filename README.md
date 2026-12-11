
# AURA — JMelody Music Application

<div align="center">

### A JavaFX Desktop Music Player with Playback-Synchronized Visual Themes

AURA combines real-time audio playback with dynamic visual atmospheres that respond to the characteristics of the currently playing track.

<br/>

<img src="https://img.shields.io/badge/Java-17%2B-orange?style=for-the-badge&logo=openjdk&logoColor=white" alt="Java 17+" />
<img src="https://img.shields.io/badge/JavaFX-21.0.2-blue?style=for-the-badge&logo=java&logoColor=white" alt="JavaFX 21.0.2" />
<img src="https://img.shields.io/badge/Maven-3.9%2B-red?style=for-the-badge&logo=apachemaven" alt="Maven 3.9+" />
<img src="https://img.shields.io/badge/Testing-JUnit%205-green?style=for-the-badge" alt="JUnit 5" />

<br/>

**Academic Java Micro Project**

</div>

---

## 1. Introduction

AURA (JMelody Music Application) is a desktop music player developed using Java and JavaFX. It integrates audio playback functionality with a dynamic visual environment that adapts to the musical characteristics of the active track.

Traditional music players generally maintain a consistent visual appearance regardless of the music being played. AURA introduces a playback-synchronized theming mechanism in which the application's visual atmosphere changes according to the resolved theme of the currently playing track.

The application is designed around three primary objectives:

- **Reliable Audio Playback:** Provide essential music playback functionality with accurate progress tracking, seeking, volume adjustment, and playback-state management.
- **Dynamic Visual Experience:** Synchronize the application's visual appearance with the musical characteristics of the active track.
- **Predictable Application Behaviour:** Maintain consistent playback and theme states during track selection, preparation, playback, interruption, completion, and error handling.

AURA also supports local audio files, an automatically generated offline demonstration catalog, and a cache-first audio resolution mechanism.

## 2. Features and Functionalities

### 2.1 Audio Playback Management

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

The application maintains a shared playback service responsible for managing the active `MediaPlayer` instance and exposing observable playback state and progress information.

### 2.2 Playback-Synchronized Visual Themes

AURA dynamically changes its visual atmosphere according to the theme resolved for the currently playing track.

The supported visual themes include:

| Theme | Description |
|:---|:---|
| Calm | A relaxed visual atmosphere |
| Classical | An atmosphere associated with classical music |
| Focus | A visually focused environment |
| Happy | A bright and positive atmosphere |
| Energetic | A more vibrant visual atmosphere |
| Pop | A pop-oriented visual atmosphere |
| Default | The default dark-navy appearance |

Theme transitions are controlled by playback state rather than track selection.

This ensures that:

- Selecting a track does not immediately change the active theme.
- Previewing queue items does not interrupt existing playback.
- Preparing a track retains the previously active theme.
- Starting playback applies the newly resolved track theme.
- Pausing and resuming preserve the current visual atmosphere.
- Stopping, completing, or encountering a playback error returns the application to its default atmosphere.

### 2.3 Track Preview and Queue Management

The application provides a track queue that allows users to browse and select available tracks.

Selecting a queue item updates the displayed track information without automatically initiating playback.

The preview mechanism is intentionally separated from playback execution. This prevents track selection from unintentionally changing the active audio or visual theme.

The queue also supports navigation through the Previous and Next playback controls.

### 2.4 Offline Demonstration Catalog

AURA includes an offline demonstration catalog containing four royalty-free WAV tracks.

These demonstration tracks are generated locally using the Java Development Kit through the `DemoAudioGenerator` component.

This approach provides:

- A ready-to-use demonstration catalog.
- No dependency on external music downloads for the built-in tracks.
- Local audio generation during application initialization when required.
- A consistent set of demonstration files for playback and testing.

### 2.5 Local Audio File Support

Users can import audio files directly from their local system using the **Open Audio File...** functionality.

Supported file extensions include:

- MP3
- WAV
- M4A
- AAC
- AIFF
- AIF

Imported files can be added to the playback queue and played through the application's playback service.

Actual codec support depends on the JavaFX media implementation and the operating system.

### 2.6 Cache-First Audio Loading

AURA implements a cache-first approach to audio resolution.

The `FileAudioCacheService` is responsible for resolving available audio files and reusing local resources where possible.

Its responsibilities include:

- Checking for an existing local audio resource.
- Reusing available cached files.
- Handling permitted remote audio downloads.
- Performing download-related work through background tasks rather than blocking the JavaFX user interface.
- Providing the resolved audio resource to the playback system.

This reduces unnecessary repeated downloads and helps maintain responsiveness during audio preparation.

### 2.7 Playback Lifecycle and State Management

The application explicitly handles multiple playback states to maintain predictable behaviour throughout the media lifecycle.

The supported states are:

| State | Description |
|:---|:---|
| Empty | No active track is available |
| Preparing | The selected audio resource is being loaded |
| Ready | The media player is prepared for playback |
| Playing | Audio playback is active |
| Paused | Playback is temporarily suspended |
| Stopped | Playback has been stopped and the player disposed |
| Completed | The current track has finished playing |
| Error | An error has occurred during media preparation or playback |

The playback service manages transitions between these states and publishes observable information to the user interface.

### 2.8 Safe Track Switching

AURA includes lifecycle safeguards to prevent outdated media callbacks from interfering with subsequent tracks.

When switching tracks, the application must account for callbacks and events associated with previously active `MediaPlayer` instances.

The playback implementation uses safeguards to ensure that:

- Old player instances do not incorrectly modify the current playback state.
- Stale callbacks cannot interfere with a newly selected track.
- The active player is managed consistently during track transitions.
- Playback-related UI updates correspond to the current media session.

These mechanisms improve the reliability of track switching and playback-state synchronization.

## 3. Application Interface

The JavaFX interface provides the following components:

| Interface Component | Functionality |
|:---|:---|
| Dynamic Background | Displays gradient-based visual atmospheres associated with the active theme |
| Artwork Area | Provides the track artwork display region |
| Track Information | Displays the title, artist, and album or collection |
| Playback Status | Communicates the current playback state |
| Seek Bar | Displays playback progress and supports seeking |
| Play/Pause Controls | Starts, pauses, and resumes playback |
| Stop Control | Stops playback and disposes of the active player |
| Previous/Next Controls | Navigates through the playback queue |
| Volume Slider | Adjusts the playback volume |
| Track Queue | Allows users to browse and preview tracks |
| Theme Explanation | Displays a human-readable explanation of the active visual theme |

<!-- Add screenshots of the actual application interface here -->

## 4. Playback and Theme Synchronization

One of AURA's central implementation concepts is the separation of track selection, media preparation, and actual playback.

The visual theme is determined by the currently playing track rather than the currently selected queue item.

### 4.1 Playback and Theme Behaviour

| Playback State | Audio Behaviour | Visual Atmosphere |
|:---|:---|:---|
| Selecting / Previewing | No playback initiated | Existing theme remains unchanged |
| Preparing / Ready | Audio loading or prepared | Existing theme is retained |
| Playing | Media is actively playing | Resolved track theme is applied |
| Paused | Playback is suspended | Current theme is retained |
| Resumed | Playback continues from the retained position | Current theme is retained |
| Stopped | Player is disposed | Default dark-navy atmosphere |
| Completed | Playback has ended | Default dark-navy atmosphere |
| Error | Playback or preparation has failed | Default dark-navy atmosphere |

### 4.2 Theme Resolution Priority

The application uses a deterministic theme-resolution mechanism to identify the visual atmosphere associated with a track.

The resolution follows this priority order:

1. **`themeKey`** — Explicit theme information provided for the track.
2. **`genre`** — Theme identification based on the track's genre.
3. **First matching `mood`** — Theme identification using the first recognized mood.
4. **Default** — Applied when no supported theme can be resolved.

Theme matching follows these rules:

- Matching is case-insensitive.
- Surrounding whitespace is ignored.
- Supported aliases are recognized during theme resolution.
- The default theme is used when no valid match is found.

Supported theme aliases include:

| Alias | Theme Interpretation |
|:---|:---|
| `chill` | Calm |
| `study` | Focus |
| `upbeat` | Happy / energetic |
| `workout` | Energetic |

The resolution mechanism ensures that theme selection remains deterministic and explainable.

## 5. Technology Stack

AURA is developed using Java-based desktop technologies.

| Technology | Version | Purpose |
|:---|:---|:---|
| Java | 17+ | Primary programming language |
| JavaFX | 21.0.2 | Desktop user interface and media playback |
| Apache Maven | 3.9+ | Project build and dependency management |
| JUnit 5 | As configured in `pom.xml` | Automated unit and integration testing |

## 6. Architecture and Implementation

The application uses a compact, modular architecture in which playback management, theme resolution, caching, data representation, and interface rendering are organized into distinct components.

### 6.1 Application Entry Point — `AuraPlayerApp`

`AuraPlayerApp` initializes the application and coordinates its primary components.

Its responsibilities include:

- Initializing the demonstration audio catalog.
- Setting up the queue data.
- Initializing playback and theme services.
- Creating and configuring the JavaFX stage.
- Setting up the player interface.
- Managing application startup.

### 6.2 Song Model — `Song`

The `Song` component represents individual tracks in the application.

It stores track metadata and cache-related information.

The model uses a builder-based API to construct song instances and provides a structured representation of the audio resources used by the playback system.

### 6.3 Playback Service — `PlaybackService`

`PlaybackService` manages the application's shared JavaFX `MediaPlayer` instance.

Its responsibilities include:

- Creating and managing the active media player.
- Controlling playback operations.
- Publishing observable playback-state information.
- Tracking current playback position and duration.
- Supporting seeking and volume adjustment.
- Managing media lifecycle transitions.
- Handling completion and error callbacks.
- Protecting track switching from stale callbacks and outdated player instances.

This component separates playback logic from the user interface.

### 6.4 Audio Cache Service — `FileAudioCacheService`

`FileAudioCacheService` manages audio resource resolution.

It implements the cache-first loading approach by checking locally available resources before using permitted remote downloads.

Download operations are handled outside the JavaFX UI thread through background tasks to avoid blocking user interaction.

### 6.5 Theme Service — `ThemeService`

`ThemeService` is responsible for determining the appropriate visual theme for a song.

It evaluates the available theme metadata using the defined priority order:

`themeKey → genre → mood → Default`

The service also handles case-insensitive matching, whitespace normalization, and supported theme aliases.

### 6.6 Theme Controller — `ThemeController`

`ThemeController` manages theme-related state decisions and coordinates visual theme transitions.

It ensures that the resolved theme is applied in accordance with playback state rather than merely responding to queue selection.

It also manages the return to the default visual atmosphere when playback stops, completes, or encounters an error.

### 6.7 Player View — `PlayerView`

`PlayerView` is responsible for rendering the JavaFX interface.

It connects the visible controls to the shared playback and theme services.

Its responsibilities include:

- Displaying track information.
- Rendering playback controls.
- Showing progress and duration.
- Providing seeking and volume controls.
- Displaying and managing the track queue.
- Rendering the active visual atmosphere.
- Presenting a human-readable theme explanation.

### 6.8 Demonstration Audio Generator — `DemoAudioGenerator`

`DemoAudioGenerator` generates the application's built-in demonstration WAV files locally using the JDK.

It provides the offline demonstration catalog without requiring externally sourced copyrighted audio recordings.

## 7. Project Structure

The project maintains a compact source structure with the main application implementation and a dedicated test source.

```text
JMelody-Music-Application-
│
├── pom.xml
│   └── Maven, JavaFX and JUnit configuration
│
├── README.md
│   └── Project documentation
│
└── src
    │
    ├── main
    │   └── java
    │       └── aura
    │           └── AuraPlayerApp.java
    │               ├── Application entry point
    │               ├── Song model
    │               ├── Playback service
    │               ├── Audio cache service
    │               ├── Theme service and controller
    │               ├── Player view
    │               ├── Demo catalog
    │               └── Demo audio generator
    │
    └── test
        └── java
            └── aura
                └── AuraTests.java
                    └── Unit and integration tests
```

The implementation is intentionally compact. The application entry point, data model, playback services, theme management, player interface, demonstration catalog, and audio generation functionality are maintained within the main application source.

## 8. Getting Started

### 8.1 Prerequisites

The following software is required to build and execute AURA:

- JDK 17 or newer.
- Apache Maven 3.9 or newer.
- A desktop environment with JavaFX and graphics support.

Verify the installed versions:

```bash
java -version
mvn -version
```

### 8.2 Clone the Repository

```bash
git clone https://github.com/yukthasmayya8/JMelody-Music-Application-.git
```

### 8.3 Navigate to the Project Directory

```bash
cd JMelody-Music-Application-
```

### 8.4 Run the Application

Execute the following Maven command:

```bash
mvn javafx:run
```

To launch the application and immediately start the first queue item:

```bash
mvn javafx:run -Djavafx.args="--play-first"
```

To launch the application with a local audio file:

```bash
mvn javafx:run -Djavafx.args="path/to/song.mp3"
```

## 9. Testing and Verification

AURA includes a JUnit 5 test suite covering its core functionality and selected integration scenarios.

Execute the complete test suite using:

```bash
mvn test
```

### 9.1 Test Coverage

The automated tests cover the following areas:

| Test Area | Verification |
|:---|:---|
| Theme Resolution | Theme priority, matching, aliases, and fallback behaviour |
| Theme Controller | Playback-state-based theme decisions |
| Audio Cache | Local and remote audio cache resolution |
| Volume Management | Volume value clamping |
| Seeking | Seek-position clamping |
| Song Metadata | Defensive handling of song metadata |
| Demo Audio | WAV generation and demonstration catalog integrity |
| Media Integration | JavaFX MediaPlayer lifecycle operations |

### 9.2 Real-Media Integration Test

The real-media integration test initializes JavaFX, generates a demonstration WAV file, and verifies the following playback sequence:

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

The test validates actual JavaFX media-player behaviour rather than relying exclusively on simulated playback states.

**Environment requirement:** A desktop display with JavaFX graphics support is required to execute this integration test.

## 10. Runtime Output and Storage

AURA generates certain runtime directories as needed.

| Directory | Purpose |
|:---|:---|
| `audio/` | Stores locally generated demonstration tracks |
| `target/` | Contains Maven build output |
| `~/.aura/cache/` | Stores downloaded or cached remote audio resources |

These directories are generated during application execution or the Maven build process and are not part of the core source implementation.

## 11. Troubleshooting

### 11.1 JavaFX Does Not Start

Verify that JDK 17 or newer is active.

```bash
java -version
mvn -version
```

Ensure that the application is launched from the repository root so that relative demonstration audio paths resolve correctly.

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

Delete the generated `audio` directory and restart AURA.

The application will recreate the demonstration WAV files when required.

## 12. Development and Contributions

AURA was developed collaboratively as part of an academic Java Micro Project.

The project emphasizes modular implementation, playback-state management, predictable visual transitions, and maintainable desktop application development.

The architecture provides scope for future improvements to audio handling, user-interface functionality, and visual theme management.

## 13. Project Team

<div align="center">

**Developed by**

| Team Member |
|:---:|
| Shravya |
| Shreekala |
| Vidhusha Shaniyar Naik |
| Yuktha S. Mayya |

</div>

## 14. License

No license file has been added to this repository yet. Until a license is provided, the repository remains subject to default copyright restrictions.

The built-in demonstration audio is generated locally and does not contain externally sourced copyrighted recordings.

---

<div align="center">

### AURA — Where Music Meets Atmosphere

**Built with Java, JavaFX, and Maven.**

</div>
