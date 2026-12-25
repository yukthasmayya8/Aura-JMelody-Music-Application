package aura.catalog;

import aura.model.Song;
import aura.model.Song.CacheStatus;
import java.util.List;

/**
 * Devotional Carnatic and Dasara Pada catalogue.
 * Uses publicly available Internet Archive audio with direct MP3 links.
 * No bundled audio, no database.
 */
public final class DemoCatalog {

    private static final String IA = "https://archive.org/download/";

    private DemoCatalog() {}

    private static Song track(String id, String title, String artist, String album, String genre,
                              String ragaOrTag, String lang, String itemId, String fileName, String licence) {
        return Song.builder(id, title)
                .artist(artist)
                .albumOrCollection(album)
                .genre(genre)
                .themeKey("classical")
                .language(lang)
                .occasion("Devotional")
                .mood("Devotional")
                .mood("Calm")
                .sourceItemId(itemId)
                .sourceFileName(fileName)
                .sourceUrl(IA + itemId + "/" + encode(fileName))
                .licenseAttribution(licence + (ragaOrTag == null || ragaOrTag.isBlank() ? "" : " | Raga: " + ragaOrTag))
                .downloadPermitted(true).cacheStatus(CacheStatus.NOT_CACHED).build();
    }

    private static String encode(String s) {
        // encode spaces and a few safe chars; Archive serves these fine
        return s.replace(" ", "%20").replace("#", "%23");
    }

    public static List<Song> songs() {
        final String licBombay = "Bombay Sisters ? Krithis of Jagannathadasa (Sangeetha) ? Public Domain Mark 1.0 via Internet Archive";
        final String licIA = "Internet Archive audio (public listing) ? verify licence on source page";
        final String albumHaridasa = "Haridasa Krithis ? Devotional Carnatic";
        final String albumDasara = "Dasara Padas / Krithis";
        return List.of(
                // Haridasa krithis (verified PD, real filenames)
                track("dp-01", "Sri Ramana (Satpadi)", "Bombay Sisters", albumHaridasa, "Carnatic Devotional", "Navaroj", "Kannada",
                        "bs-krithis-of-jagannathadasa", "01 Sri Ramana - Satpadi - Navaroj.mp3", licBombay),
                track("dp-02", "Nodide Venkata Ninna", "Bombay Sisters", albumHaridasa, "Carnatic Devotional", "Navaroj", "Kannada",
                        "bs-krithis-of-jagannathadasa", "02 Nodide Venkata Ninna - Navaroj - Jagannathadasa.mp3", licBombay),
                track("dp-03", "Lakshmi Nayaka (Satpadi)", "Bombay Sisters", albumHaridasa, "Carnatic Devotional", "Sri Ragam", "Kannada",
                        "bs-krithis-of-jagannathadasa", "03 Lakshmi Nayaka - Satpadi - Sri Ragam.mp3", licBombay),
                track("dp-04", "Indu Nodide", "Bombay Sisters", albumHaridasa, "Carnatic Devotional", "Sri Ragam", "Kannada",
                        "bs-krithis-of-jagannathadasa", "04 Indu Nodide - Sri Ragam - Jagannathadasa.mp3", licBombay),
                track("dp-05", "Namo Namo Venkatesa", "Bombay Sisters", albumHaridasa, "Carnatic Devotional", "Nadanamakriya", "Kannada",
                        "bs-krithis-of-jagannathadasa", "05 Namo Namo Venkatesa - Nadanamakriya - Jagannathadasa.mp3", licBombay),
                track("dp-06", "Saranu Venkatanatha", "Bombay Sisters", albumHaridasa, "Carnatic Devotional", "Kalyani", "Kannada",
                        "bs-krithis-of-jagannathadasa", "06 Saranu Venkatanatha - Kalyani - Jagannathadasa.mp3", licBombay),
                track("dp-07", "Sari Sari Vaikunta (Satpadi)", "Bombay Sisters", albumHaridasa, "Carnatic Devotional", "Kanada", "Kannada",
                        "bs-krithis-of-jagannathadasa", "07 Sari Sari Vaikunta - Satpadi - Kanada.mp3", licBombay),
                track("dp-08", "Srinivasa Ninna", "Bombay Sisters", albumHaridasa, "Carnatic Devotional", "Kanada", "Kannada",
                        "bs-krithis-of-jagannathadasa", "08 Srinivasa Ninna - Kanada - Jagannathadasa.mp3", licBombay),
                track("dp-09", "Ghanna Mahima (Satpadi)", "Bombay Sisters", albumHaridasa, "Carnatic Devotional", "Kambodhi", "Kannada",
                        "bs-krithis-of-jagannathadasa", "09 Ghanna Mahima - Satpadi - Kambodhi.mp3", licBombay),
                track("dp-10", "Ninagenu Bakutarakinte", "Bombay Sisters", albumHaridasa, "Carnatic Devotional", "Kambodhi", "Kannada",
                        "bs-krithis-of-jagannathadasa", "10 Ninagenu Bakutarakinte - Kambodhi - Jagannathadasa.mp3", licBombay),
                track("dp-11", "Madhava Matsara (Satpadi)", "Bombay Sisters", albumHaridasa, "Carnatic Devotional", "Kamavardhini", "Kannada",
                        "bs-krithis-of-jagannathadasa", "11 Madhava Matsara - Satpadi - Kamavardhini.mp3", licBombay),
                track("dp-12", "Giriraya Giriraya", "Bombay Sisters", albumHaridasa, "Carnatic Devotional", "Kamavardhini", "Kannada",
                        "bs-krithis-of-jagannathadasa", "12 Giriraya Giriraya - Kamavardhini - Jagannathadasa.mp3", licBombay),
                track("dp-13", "Ninna Seveyyanittu (Satpadi)", "Bombay Sisters", albumHaridasa, "Carnatic Devotional", "Hameerkalyani", "Kannada",
                        "bs-krithis-of-jagannathadasa", "13 Ninna Seveyyanittu - Satpadi - Hameerkalyani.mp3", licBombay),
                track("dp-14", "Indige Iruttida", "Bombay Sisters", albumHaridasa, "Carnatic Devotional", "Hameer Kalyani", "Kannada",
                        "bs-krithis-of-jagannathadasa", "14 Indige Iruttida - Hameer Kalyani - Jagannathadasa.mp3", licBombay),
                track("dp-15", "Karuna Sagara (Satpadi)", "Bombay Sisters", albumHaridasa, "Carnatic Devotional", "Poorvikalyani", "Kannada",
                        "bs-krithis-of-jagannathadasa", "15 Karuna Sagara - Satpadi - Poorvikalyani.mp3", licBombay),
                track("dp-16", "Yake Ninna Manake", "Bombay Sisters", albumHaridasa, "Carnatic Devotional", "Poorvikalyani", "Kannada",
                        "bs-krithis-of-jagannathadasa", "16 Yake Ninna Manake - Poorvikalyani - Jagannathadasa.mp3", licBombay),
                track("dp-17", "Muktanavanodi", "Bombay Sisters", albumHaridasa, "Carnatic Devotional", "Sowrashtram", "Kannada",
                        "bs-krithis-of-jagannathadasa", "17 Muktanavanodi - Sowrashtram - Jagannathadasa.mp3", licBombay),
                track("dp-18", "Jaya Jayatu (Satpadi)", "Bombay Sisters", albumHaridasa, "Carnatic Devotional", "Sowrashtram", "Kannada",
                        "bs-krithis-of-jagannathadasa", "18 Jaya Jayatu - Satpadi - Sowrashtram.mp3", licBombay),

                // Dasara pada / kruti items found on Internet Archive
                track("dp-19", "Rama Mantrava Japiso (Purandara Dasara Kruti)", "Traditional", albumDasara, "Dasara Pada", "Devotional", "Kannada",
                        "sri-raghavendra-saptaaha-2021", "Sri Raghavendra Saptaaha  2021.mp3", licIA),
                track("dp-20", "Ninna Olumeyinda (Vijaya Dasara Kruti)", "Traditional", albumDasara, "Dasara Pada", "Devotional", "Kannada",
                        "NinnaOlumeyindaVijayaDasaraKrutiSongWithExplanation", "Ninna olumeyinda - vijaya dasara kruti - song with explanation.mp3", licIA),
                track("dp-21", "Phalavidu Baldudake (Part 1)", "Traditional", albumDasara, "Dasara Pada", "Devotional", "Kannada",
                        "PhalaviduBaldudake", "Phalavidu baldudake - 1.mp3", licIA),
                track("dp-22", "Phalavidu Baldudake (Part 2)", "Traditional", albumDasara, "Dasara Pada", "Devotional", "Kannada",
                        "PhalaviduBaldudake", "Phalavidu_baldudake_-_2.mp3", licIA),
                track("dp-23", "Phalavidu Baldudake (Part 3)", "Traditional", albumDasara, "Dasara Pada", "Devotional", "Kannada",
                        "PhalaviduBaldudake", "Phalavidu_baldudake_-_3.mp3", licIA)
        );
    }
}
