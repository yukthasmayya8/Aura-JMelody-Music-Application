package aura.catalog;

import aura.model.Song;
import aura.model.Song.CacheStatus;
import java.util.List;

/**
 * Devotional / Carnatic catalogue: Haridasa krithis and classical devotional
 * music in the Dvaita/Haridasa tradition (including the tradition of Sri
 * Vadiraja Tirtha). Openly licensed tracks are served as direct MP3s from the
 * Internet Archive and cached locally on first playback.
 * No database is used, and no audio bytes are bundled in this repository.
 */
public final class DemoCatalog {

    private static final String IA = "https://archive.org/download/";

    private DemoCatalog() {}

    private static Song track(String id, String title, String artist, String genre, String themeKey,
                              String language, String occasion,
                              String itemId, String fileName, String licence, String... moods) {
        Song.Builder b = Song.builder(id, title)
                .artist(artist).albumOrCollection("Sri Vadiraja Tirtha Tradition ? Devotional Carnatic")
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
                track("vadiraja-01", "Jayathu Jayathu (Haridasa Krithi) ? Mohanam", "Bombay Sisters", "Carnatic Devotional", "classical",
                        "Kannada", "Devotional",
                        "bs-krithis-of-jagannathadasa",
                        "01%20Jayathu%20Jayathu%20-%20Mohanam%20-%20Jagannathadasa.mp3",
                        "Bombay Sisters ? Krithis of Jagannathadasa (Sangeetha) ? Public Domain Mark 1.0 via Internet Archive", "Devotional", "Calm"),
                track("vadiraja-02", "Nodide Venkata Ninna (Haridasa Krithi) ? Navaroj", "Bombay Sisters", "Carnatic Devotional", "classical",
                        "Kannada", "Devotional",
                        "bs-krithis-of-jagannathadasa",
                        "02%20Nodide%20Venkata%20Ninna%20-%20Navaroj%20-%20Jagannathadasa.mp3",
                        "Bombay Sisters ? Krithis of Jagannathadasa (Sangeetha) ? Public Domain Mark 1.0 via Internet Archive", "Devotional", "Calm"),
                track("vadiraja-03", "Sharanu Sharanu (Haridasa Krithi) ? Khamas", "Bombay Sisters", "Carnatic Devotional", "classical",
                        "Kannada", "Devotional",
                        "bs-krithis-of-jagannathadasa",
                        "03%20Sharanu%20Sharanu%20-%20Khamas%20-%20Jagannathadasa.mp3",
                        "Bombay Sisters ? Krithis of Jagannathadasa (Sangeetha) ? Public Domain Mark 1.0 via Internet Archive", "Devotional", "Focus"),
                track("vadiraja-04", "Kande Kande (Haridasa Krithi) ? Yadukula Kambodi", "Bombay Sisters", "Carnatic Devotional", "classical",
                        "Kannada", "Devotional",
                        "bs-krithis-of-jagannathadasa",
                        "04%20Kande%20Kande%20-%20Yadukula%20Kambodi%20-%20Jagannathadasa.mp3",
                        "Bombay Sisters ? Krithis of Jagannathadasa (Sangeetha) ? Public Domain Mark 1.0 via Internet Archive", "Devotional", "Happy"),
                track("vadiraja-05", "Namo Namo Venkatesa (Haridasa Krithi) ? Nadanamakriya", "Bombay Sisters", "Carnatic Devotional", "classical",
                        "Kannada", "Devotional",
                        "bs-krithis-of-jagannathadasa",
                        "05%20Namo%20Namo%20Venkatesa%20-%20Nadanamakriya%20-%20Jagannathadasa.mp3",
                        "Bombay Sisters ? Krithis of Jagannathadasa (Sangeetha) ? Public Domain Mark 1.0 via Internet Archive", "Devotional", "Calm"),
                track("carnatic-06", "Kandenamma (Haridasa Krithi) ? Vasantha", "Bombay Sisters", "Carnatic Devotional", "classical",
                        "Kannada", "Devotional",
                        "bs-krithis-of-jagannathadasa",
                        "06%20Kandenamma%20-%20Vasantha%20-%20Jagannathadasa.mp3",
                        "Bombay Sisters ? Krithis of Jagannathadasa (Sangeetha) ? Public Domain Mark 1.0 via Internet Archive", "Classical", "Calm"),
                track("carnatic-07", "Anjike Ninagilla (Haridasa Krithi) ? Brindavana Sarang", "Bombay Sisters", "Carnatic Devotional", "classical",
                        "Kannada", "Devotional",
                        "bs-krithis-of-jagannathadasa",
                        "07%20Anjike%20Ninagilla%20-%20Brindavana%20Sarang%20-%20Jagannathadasa.mp3",
                        "Bombay Sisters ? Krithis of Jagannathadasa (Sangeetha) ? Public Domain Mark 1.0 via Internet Archive", "Classical", "Devotional"),
                track("carnatic-08", "Narayanathe Namo Namo (Haridasa Krithi) ? Behag", "Bombay Sisters", "Carnatic Devotional", "classical",
                        "Kannada", "Devotional",
                        "bs-krithis-of-jagannathadasa",
                        "08%20Narayanathe%20Namo%20Namo%20-%20Behag%20-%20Jagannathadasa.mp3",
                        "Bombay Sisters ? Krithis of Jagannathadasa (Sangeetha) ? Public Domain Mark 1.0 via Internet Archive", "Classical", "Calm"),

                // ---- Raga-focused Carnatic pieces ----
                track("raga-09", "Baro Baro (Carnatic Raga) ? Revati", "Bombay Sisters", "Raga Alapana / Carnatic", "calm",
                        "Kannada", "Relaxation",
                        "bs-krithis-of-jagannathadasa",
                        "09%20Baro%20Baro%20-%20Revathi%20-%20Jagannathadasa.mp3",
                        "Bombay Sisters ? Krithis of Jagannathadasa (Sangeetha) ? Public Domain Mark 1.0 via Internet Archive", "Calm", "Classical"),
                track("raga-10", "Elliruvano Ranga (Carnatic Raga) ? Sindhu Bhairavi", "Bombay Sisters", "Raga Alapana / Carnatic", "calm",
                        "Kannada", "Relaxation",
                        "bs-krithis-of-jagannathadasa",
                        "10%20Elliruvano%20Ranga%20-%20Sindhu%20Bhairavi%20-%20Jagannathadasa.mp3",
                        "Bombay Sisters ? Krithis of Jagannathadasa (Sangeetha) ? Public Domain Mark 1.0 via Internet Archive", "Calm", "Classical"),
                track("raga-11", "Thorondu Sankeerthane (Carnatic Raga) ? Kapi", "Bombay Sisters", "Raga Alapana / Carnatic", "classical",
                        "Kannada", "Devotional",
                        "bs-krithis-of-jagannathadasa",
                        "11%20Thorondu%20Sankeerthane%20-%20Kapi%20-%20Jagannathadasa.mp3",
                        "Bombay Sisters ? Krithis of Jagannathadasa (Sangeetha) ? Public Domain Mark 1.0 via Internet Archive", "Classical", "Calm"),
                track("raga-12", "Marali Marali (Carnatic Raga) ? Kamas", "Bombay Sisters", "Raga Alapana / Carnatic", "focus",
                        "Kannada", "Study/Focus",
                        "bs-krithis-of-jagannathadasa",
                        "12%20Marali%20Marali%20-%20Kamas%20-%20Jagannathadasa.mp3",
                        "Bombay Sisters ? Krithis of Jagannathadasa (Sangeetha) ? Public Domain Mark 1.0 via Internet Archive", "Focus", "Calm")
        );
    }
}
