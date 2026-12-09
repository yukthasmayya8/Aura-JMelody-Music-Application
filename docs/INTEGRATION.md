# Integration guide — merging Member 1 with the team app

## Golden rule
There must be **exactly one** `PlaybackService` instance (owning exactly one
`MediaPlayer` at a time) shared by every screen. Other screens never create a
MediaPlayer; they call the service and observe its properties. This repo defines
the shared contracts once — when the team's versions land, keep ONE definition
(theirs) and adapt the marked call-sites. Never ship two `Song` classes.

## Wiring (in the team app shell — replaces `AuraPlayerApp.start` body)
```java
PlaybackService playback = new PlaybackService(audioCache, history);   // once
ThemeController themes = new ThemeController(new DefaultThemeService(), playback);
PlayerView player = new PlayerView(playback, themes);
player.setQueue(trackQueueFromTeam);        // genuine shared queue -> Prev/Next
player.setQueueVisible(false);              // optional: hide demo strip, queue lives in Library UI
root.setCenter(player);
stage.setOnCloseRequest(e -> playback.dispose());
```

## Contract map (this repo → team equivalent)
| This repo | Team replacement point |
|---|---|
| `aura.shared.Song` (builder; fields id/title/artist/albumOrCollection/genre/moods/sourceItemId/sourceFileName/sourceUrl/localCachePath/licenseAttribution/themeKey/cacheStatus + artworkPath, downloadPermitted) | If team Song differs, map accessors in `FileAudioCacheService`, `DefaultThemeService`, `PlayerView.updateTrackDisplay` only. Keep `themeKey`, `localCachePath`, `downloadPermitted` semantics. |
| `aura.playback.PlaybackService` (`play/pause/resume/stop/seek/setVolume`, properties currentSong/state/duration/currentTime/errorMessage/volume) | If team service method names differ, add a thin adapter with these names delegating to theirs — PlayerView/ThemeController depend only on these. |
| `aura.playback.AudioCacheService.resolveTask` | Team cache service must be async (`javafx.concurrent.Task`) or wrapped in one; cache-first + permission rule unchanged. |
| `aura.playback.HistoryService.recordStartedPlayback` | Bind to team's Recently Played writer. Contract: called only from MediaPlayer onPlaying, once per play session (already enforced in PlaybackService). |
| `aura.theme.ThemeService.resolve/defaultTheme` | Member 4 may extend themes; keep priority themeKey→genre→moods→Default and a reason string per theme. |

## Other screens playing music
Home/Explore/Library/Favourites buttons call `playback.play(song)` — nothing else.
PlayerView and the dynamic background follow automatically because they observe
the same service. Selecting/highlighting a song in any list must NOT call
`play()` and must NOT touch the theme (see ThemeController state table).

## Previous/Next
Enabled only when a genuine shared queue exists (`PlayerView.setQueue(...)` with
size > 1). With no queue they stay disabled — no decorative buttons.

## Standalone demo pieces to drop at integration
`AuraPlayerApp` shell, `aura.demo.*` (queue + generated WAVs), `InMemoryHistoryService`
(replaced by team history), `FileAudioCacheService` (replaced/wrapped by team cache
if theirs differs). Keep: `PlayerView`, `PlaybackService`, theme package, contracts.
