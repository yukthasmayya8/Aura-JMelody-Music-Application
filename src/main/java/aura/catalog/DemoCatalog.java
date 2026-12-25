package aura.catalog;

import aura.model.Song;
import aura.model.Song.CacheStatus;
import java.util.List;

/**
 * Devotional Carnatic catalogue (Haridasa/Dvaita tradition, including
 * Sri Vadiraja Tirtha lineage). Openly licensed MP3s from Internet Archive,
 * cached locally on first playback. No bundled audio, no database.
 */
public final class DemoCatalog {

    private static final String IA = "https://archive.org/download/";
    private static final String ITEM = "bs-krithis-of-jagannathadasa";
    private static final String LIC = "Bombay Sisters ? Krithis of Jagannathadasa (Sangeetha) ? Public Domain Mark 1.0 via Internet Archive";
    private static final String ALBUM = "Devotional Carnatic ? Haridasa Krithis";

    private DemoCatalog() {}

    private static Song track(String id, String title, String raga, String mood, String themeKey) {
        return Song.builder(id, title)
                .artist("Bombay Sisters")
                .albumOrCollection(ALBUM)
                .genre("Carnatic Devotional")
                .themeKey(themeKey)
                .language("Kannada")
                .occasion("Devotional")
                .mood(mood)
                .mood("Devotional")
                .sourceItemId(ITEM)
                .sourceFileName(title + ".mp3")
                .sourceUrl(IA + ITEM + "/" + encode(title + ".mp3"))
                .licenseAttribution(LIC + " | Raga: " + raga)
                .downloadPermitted(true).cacheStatus(CacheStatus.NOT_CACHED).build();
    }

    private static String encode(String s) {
        return s.replace(" ", "%20").replace("-", "%2D");
    }

    public static List<Song> songs() {
        return List.of(
                track("dk-01", "01 Sri Ramana - Satpadi - Navaroj", "Navaroj", "Calm", "classical"),
                track("dk-02", "02 Nodide Venkata Ninna - Navaroj - Jagannathadasa", "Navaroj", "Calm", "classical"),
                track("dk-03", "03 Lakshmi Nayaka - Satpadi - Sri Ragam", "Sri Ragam", "Devotional", "classical"),
                track("dk-04", "04 Indu Nodide - Sri Ragam - Jagannathadasa", "Sri Ragam", "Calm", "calm"),
                track("dk-05", "05 Namo Namo Venkatesa - Nadanamakriya - Jagannathadasa", "Nadanamakriya", "Devotional", "classical"),
                track("dk-06", "06 Saranu Venkatanatha - Kalyani - Jagannathadasa", "Kalyani", "Devotional", "happy"),
                track("dk-07", "07 Sari Sari Vaikunta - Satpadi - Kanada", "Kanada", "Calm", "classical"),
                track("dk-08", "08 Srinivasa Ninna - Kanada - Jagannathadasa", "Kanada", "Devotional", "calm"),
                track("dk-09", "09 Ghanna Mahima - Satpadi - Kambodhi", "Kambodhi", "Devotional", "classical"),
                track("dk-10", "10 Ninagenu Bakutarakinte - Kambodhi - Jagannathadasa", "Kambodhi", "Calm", "focus"),
                track("dk-11", "11 Madhava Matsara - Satpadi - Kamavardhini", "Kamavardhini", "Devotional", "classical"),
                track("dk-12", "12 Giriraya Giriraya - Kamavardhini - Jagannathadasa", "Kamavardhini", "Happy", "happy")
        );
    }
}
