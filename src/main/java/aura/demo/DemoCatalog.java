package aura.demo;

import aura.shared.CacheStatus;
import aura.shared.Song;

import java.nio.file.Path;
import java.util.List;

/**
 * The standalone demo queue. In the integrated app this list is replaced by the
 * team's shared queue (see docs/INTEGRATION.md) — PlayerView.setQueue(...) accepts any.
 *
 * <p>The four entries deliberately exercise the theme priority rules:
 * non-obvious themeKeys (calm/energetic/focus/happy) win over genre/moods.
 */
public final class DemoCatalog {

    private DemoCatalog() {}

    public static List<Song> songs(Path audioDir) {
        return List.of(
                Song.builder("demo-calm-01", "Midnight Calm")
                        .artist("AURA Demo Ensemble").albumOrCollection("Soundspace Demos")
                        .genre("Classical").mood("Calm").mood("Focus")
                        .themeKey("calm")
                        .sourceFileName("midnight-calm.wav")
                        .localCachePath(audioDir.resolve("midnight-calm.wav").toString())
                        .licenseAttribution("Demo tone generated locally by AURA — royalty-free, no external audio")
                        .downloadPermitted(true).cacheStatus(CacheStatus.CACHED)
                        .build(),
                Song.builder("demo-energetic-02", "Neon Pulse")
                        .artist("AURA Demo Ensemble").albumOrCollection("Soundspace Demos")
                        .genre("Pop").mood("Energetic").mood("Happy")
                        .themeKey("energetic")
                        .sourceFileName("neon-pulse.wav")
                        .localCachePath(audioDir.resolve("neon-pulse.wav").toString())
                        .licenseAttribution("Demo tone generated locally by AURA — royalty-free, no external audio")
                        .downloadPermitted(true).cacheStatus(CacheStatus.CACHED)
                        .build(),
                Song.builder("demo-focus-03", "Focus Flow")
                        .artist("AURA Demo Ensemble").albumOrCollection("Soundspace Demos")
                        .genre("Ambient").mood("Focus").mood("Calm")
                        .themeKey("focus")
                        .sourceFileName("focus-flow.wav")
                        .localCachePath(audioDir.resolve("focus-flow.wav").toString())
                        .licenseAttribution("Demo tone generated locally by AURA — royalty-free, no external audio")
                        .downloadPermitted(true).cacheStatus(CacheStatus.CACHED)
                        .build(),
                Song.builder("demo-happy-04", "Sunrise Happy")
                        .artist("AURA Demo Ensemble").albumOrCollection("Soundspace Demos")
                        .genre("Pop").mood("Happy")
                        .themeKey("happy")
                        .sourceFileName("sunrise-happy.wav")
                        .localCachePath(audioDir.resolve("sunrise-happy.wav").toString())
                        .licenseAttribution("Demo tone generated locally by AURA — royalty-free, no external audio")
                        .downloadPermitted(true).cacheStatus(CacheStatus.CACHED)
                        .build()
        );
    }
}
