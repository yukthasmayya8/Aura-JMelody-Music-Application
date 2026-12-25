package aura.catalog;

import aura.model.Song;
import aura.model.Song.CacheStatus;
import java.util.List;

/**
 * Built-in demonstration catalogue: real vocal songs with explicit open
 * licences, served as direct MP3s from the Internet Archive. The existing
 * FileAudioCacheService downloads each permitted MP3 once on first playback
 * and then reuses the cached file locally. No database is used, and no
 * audio bytes are bundled in this repository. Attribution is stored on
 * each Song and shown on the Home/Player screens.
 *
 * Vocal/mood tags describe the sung track character for this demonstration:
 * happy upbeat vocals, focus mid-tempo vocals, calm gentle vocals, plus the
 * classical public-domain Gymnopedie (instrumental) as a calm bridge.
 *
 * The catalogue also carries vintage Hindi film classics (Geeta Dutt, Mohammed
 * Rafi, Shamshad Begum, Kishore Kumar, Lata Mangeshkar — 1956 soundtracks from
 * the VintageSense collection, CC BY-NC-ND 3.0) and Kannada haridasa krithis by
 * the Bombay Sisters (Public Domain Mark 1.0), all served the same way as
 * direct MP3s with their licence recorded on each Song.
 *
 * <p>Item 9 split: this class lived nested inside {@code PlayerView}
 * (1 395 lines); it is pure data with no view state, so it now stands alone
 * and both the app and the tests reference it directly.
 */
public final class DemoCatalog {

    private static final String IA = "https://archive.org/download/";

    private DemoCatalog() {}

    /**
     * {@code language} is the track's own language taken from the source
     * metadata (null for instrumentals — never guessed). {@code occasion} is
     * an editorial browsing label from the master prompt's collection list,
     * assigned only where the track's existing genre/moods support it, in
     * this fixed order: genre contains "Devotional" → {@code Devotional};
     * else mood contains "Calm" → {@code Relaxation}; else mood contains
     * "Focus" → {@code Study/Focus}; else null. It exists only as a filter
     * chip in My Library — a grouping, never a factual claim about the song.
     */
    private static Song track(String id, String title, String artist, String genre, String themeKey,
                              String language, String occasion,
                              String itemId, String fileName, String licence, String... moods) {
        Song.Builder b = Song.builder(id, title)
                .artist(artist).albumOrCollection("Internet Archive — Open Licence Catalogue")
                .genre(genre).themeKey(themeKey)
                .language(language).occasion(occasion)
                .sourceItemId(itemId).sourceFileName(fileName)
                .sourceUrl(IA + itemId + "/" + fileName)
                .licenseAttribution(licence)
                .downloadPermitted(true).cacheStatus(CacheStatus.NOT_CACHED);
        for (String mood : moods) b.mood(mood);
        return b.build();
    }

    public static List<Song> songs() {
        return List.of(
                track("famous-ballgame", "Take Me Out to the Ball Game", "Harvey Hindermeyer (1908 recording)", "Vocal", "happy",
                        "English", null,
                        "loc-jukebox-730655-take-me-out-to-the-ball-game", "jukebox-730655_take-me-out-to-the-ball-game.mp3",
                        "U.S. Library of Congress / Internet Archive — Public Domain (CC0 mark)", "Happy", "Energetic"),
                track("famous-amazing-grace", "Amazing Grace", "The Beach Family Gospel Band", "Gospel", "calm",
                        "Apache", "Relaxation",
                        "amazing-grace-lyrics-in-the-apache-language", "Amazing%20Grace%20%28Lyrics%20in%20the%20Apache%20Language%29.mp3",
                        "Wycliffe Bible Translators — CC BY-NC-ND 4.0 via Internet Archive", "Calm", "Classical"),
                track("song-happy-01", "Code Monkey", "Jonathan Coulton", "Folk Pop", "happy",
                        "English", null,
                        "code-monkey", "Code%20Monkey.mp3",
                        "Jonathan Coulton — Public Domain (CC0 mark) via Internet Archive", "Happy", "Energetic"),
                track("song-focus-02", "Fake It", "Brad Sucks", "Indie Rock", "focus",
                        "English", "Study/Focus",
                        "bs-out-of-it-remastered", "03%20Fake%20It.mp3",
                        "Brad Sucks — CC BY-NC 4.0 via Internet Archive", "Focus"),
                track("song-happy-03", "In Your Face", "Brad Sucks", "Indie Rock", "happy",
                        "English", null,
                        "bs-guess-whos-a-mess-remastered", "01%20In%20Your%20Face.mp3",
                        "Brad Sucks — CC BY-NC 4.0 via Internet Archive", "Happy", "Energetic"),
                track("song-focus-04", "Making Me Nervous", "Brad Sucks", "Indie Rock", "focus",
                        "English", "Study/Focus",
                        "bs-i-dont-know-what-im-doing-remastered", "01%20Making%20Me%20Nervous.mp3",
                        "Brad Sucks — CC BY-NC 4.0 via Internet Archive", "Focus"),
                track("song-energetic-05", "Total Breakdown", "Brad Sucks", "Indie Rock", "energetic",
                        "English", null,
                        "Out_Of_It-3406", "Brad_Sucks_-_07_-_Total_Breakdown.mp3",
                        "Brad Sucks — CC BY-SA 3.0 via Internet Archive", "Energetic", "Happy"),
                track("song-calm-06", "Hallelujah, I'm a Bum", "Derek Piotr & Dana Borusky", "Folk", "calm",
                        "English", "Relaxation",
                        "hallelujah-im-a-bum-dana-borusky", "Hallelujah%2C%20I%27m%20a%20Bum.mp3",
                        "Derek Piotr, Dana Borusky — CC BY-NC-SA 4.0 via Internet Archive", "Calm", "Classical"),
                Song.builder("cc-classical-07", "Gymnopedie No 1")
                        .artist("Kevin MacLeod").albumOrCollection("Incompetech Royalty-Free Music")
                        .genre("Classical").mood("Classical").mood("Calm").themeKey("classical")
                        // Instrumental → language stays null; Calm → Relaxation per the policy above.
                        .occasion("Relaxation")
                        .sourceFileName("Gymnopedie%20No%201.mp3")
                        .sourceUrl("https://incompetech.com/music/royalty-free/mp3-royaltyfree/Gymnopedie%20No%201.mp3")
                        .licenseAttribution("Music by Kevin MacLeod (incompetech.com), licensed under CC BY 3.0")
                        .downloadPermitted(true).cacheStatus(CacheStatus.NOT_CACHED).build(),

                // ---- Vintage Hindi film classics (VintageSense collection, CC BY-NC-ND 3.0) ----
                track("vintage-hindi-08", "Aankhon Hi Aankhon Mein", "Geeta Dutt & Mohammed Rafi", "Hindi Film", "happy",
                        "Hindi", null,
                        "VintageSense-Vintage-Indian-Music-074",
                        "07375-indian-music-vintagesense-1956-c-i-d1956-615-06ankhonhiankhonmein-geetaduttrafi-vintagesense-song-id-07375.mp3",
                        "VintageSense Indian Vintage Music Collection — CC BY-NC-ND 3.0 via Internet Archive", "Happy", "Energetic"),
                track("vintage-hindi-09", "Boojh Mera Kya Naam Re", "Shamshad Begum", "Hindi Film", "energetic",
                        "Hindi", null,
                        "VintageSense-Vintage-Indian-Music-074",
                        "07371-indian-music-vintagesense-1956-c-i-d1956-215-02boojhmerakyanaamre-shamshad-vintagesense-song-id-07371.mp3",
                        "VintageSense Indian Vintage Music Collection — CC BY-NC-ND 3.0 via Internet Archive", "Energetic", "Happy"),
                track("vintage-hindi-10", "Aaraam Taaram", "Kishore Kumar", "Hindi Film", "happy",
                        "Hindi", null,
                        "VintageSense-Vintage-Indian-Music-074",
                        "07323-indian-music-vintagesense-1956-awaaz1956-425-04aararamtaararam-kishore-vintagesense-song-id-07323.mp3",
                        "VintageSense Indian Vintage Music Collection — CC BY-NC-ND 3.0 via Internet Archive", "Happy", "Energetic"),
                track("vintage-hindi-11", "Terey Bin Soona Soona Laagey", "Lata Mangeshkar", "Hindi Film", "calm",
                        "Hindi", "Relaxation",
                        "VintageSense-Vintage-Indian-Music-074",
                        "07311-indian-music-vintagesense-1956-anuraag-1956-terey-bin-soona-soona-laagey-lata-vintagesense-song-id-07311.mp3",
                        "VintageSense Indian Vintage Music Collection — CC BY-NC-ND 3.0 via Internet Archive", "Calm", "Focus"),

                // ---- Kannada haridasa krithis by the Bombay Sisters (Public Domain Mark 1.0) ----
                track("kannada-krithi-12", "Nodide Venkata Ninna", "Bombay Sisters", "Carnatic Devotional", "classical",
                        "Kannada", "Devotional",
                        "bs-krithis-of-jagannathadasa",
                        "02%20Nodide%20Venkata%20Ninna%20-%20Navaroj%20-%20Jagannathadasa.mp3",
                        "Bombay Sisters — Krithis of Jagannathadasa (Sangeetha Live Cassettes) — Public Domain Mark 1.0 via Internet Archive",
                        "Classical", "Calm"),
                track("kannada-krithi-13", "Namo Namo Venkatesa", "Bombay Sisters", "Carnatic Devotional", "classical",
                        "Kannada", "Devotional",
                        "bs-krithis-of-jagannathadasa",
                        "05%20Namo%20Namo%20Venkatesa%20-%20Nadanamakriya%20-%20Jagannathadasa.mp3",
                        "Bombay Sisters — Krithis of Jagannathadasa (Sangeetha Live Cassettes) — Public Domain Mark 1.0 via Internet Archive",
                        "Classical")
        );
    }
}
