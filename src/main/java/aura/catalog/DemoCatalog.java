package aura.catalog;

import aura.model.Song;
import aura.model.Song.CacheStatus;
import java.util.List;

/**
 * Devotional Carnatic / Dasara Pada catalogue.
 * Official singer recordings only (no live performances).
 * Openly listed Internet Archive MP3s, cached locally on first playback.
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
        return s.replace(" ", "%20").replace("#", "%23").replace("+", "%2B");
    }

    public static List<Song> songs() {
        final String licBombay = "Bombay Sisters ? Krithis of Jagannathadasa (Sangeetha) ? Public Domain Mark 1.0 via Internet Archive";
        final String licPuttur = "Puttur Narasimha Nayak ? Satyavantara Sangha ? CC BY-NC-ND 4.0 via Internet Archive";
        final String albumHaridasa = "Haridasa Krithis ? Bombay Sisters";
        final String albumPuttur = "Satyavantara Sangha ? Puttur Narasimha Nayak";
        return List.of(
                // Official album: Bombay Sisters (studio/album recording)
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

                // Official album: Puttur Narasimha Nayak (studio/album recording)
                track("pn-01", "Nambu Narayana", "Puttur Narasimha Nayak", albumPuttur, "Dasara Pada", "Devotional", "Kannada",
                        "satyavantara-sangha", "001 Nambu Narayana.mp3", licPuttur),
                track("pn-02", "Keshavanolumeyu Aaguvatanaka", "Puttur Narasimha Nayak", albumPuttur, "Dasara Pada", "Devotional", "Kannada",
                        "satyavantara-sangha", "002 Keshavanolumeyu Aaguvatanaka.mp3", licPuttur),
                track("pn-03", "Enendu Kondaadi", "Puttur Narasimha Nayak", albumPuttur, "Dasara Pada", "Devotional", "Kannada",
                        "satyavantara-sangha", "003 Enendu Kondaadi.mp3", licPuttur),
                track("pn-04", "Badukidenu Badukidenu", "Puttur Narasimha Nayak", albumPuttur, "Dasara Pada", "Devotional", "Kannada",
                        "satyavantara-sangha", "004  Badukidenu Badukidenu.mp3", licPuttur),
                track("pn-05", "Satyavantara Sangaviralu", "Puttur Narasimha Nayak", albumPuttur, "Dasara Pada", "Devotional", "Kannada",
                        "satyavantara-sangha", "005 Satyavantara Sangaviralu.mp3", licPuttur),
                track("pn-06", "Enoo Illada Eradu Dinada Samsaara", "Puttur Narasimha Nayak", albumPuttur, "Dasara Pada", "Devotional", "Kannada",
                        "satyavantara-sangha", "006 Enoo Illada Eradu Dinada Samsaara.mp3", licPuttur),
                track("pn-07", "Devi Nammadyavaru Bandaru", "Puttur Narasimha Nayak", albumPuttur, "Dasara Pada", "Devotional", "Kannada",
                        "satyavantara-sangha", "007 Devi Nammadyavaru Bandaru.mp3", licPuttur),
                track("pn-08", "Honnutaa Gubbi", "Puttur Narasimha Nayak", albumPuttur, "Dasara Pada", "Devotional", "Kannada",
                        "satyavantara-sangha", "008 Honnutaa Gubbi.mp3", licPuttur),
                track("pn-09", "Amruthabekaadare Ninnanghri / Baa Baa Bhakutara", "Puttur Narasimha Nayak", albumPuttur, "Dasara Pada", "Devotional", "Kannada",
                        "satyavantara-sangha", "009 Amruthabekaadare Ninnanghri+Baa Baa Bhakutara Hrudaya Mandira.mp3", licPuttur),
                track("pn-10", "Baare Lakumi / Dayamaade", "Puttur Narasimha Nayak", albumPuttur, "Dasara Pada", "Devotional", "Kannada",
                        "satyavantara-sangha", "010 Baare Lakumi+Dayamaade.mp3", licPuttur),

                // Official album: Haribhajane Maado ? Puttur Narasimha Nayak
                track("hb-01", "Daasanaagu", "Puttur Narasimha Nayak", "Haribhajane Maado ? Puttur Narasimha Nayak", "Dasara Pada", "Devotional", "Kannada",
                        "Haribhajane-Maado", "001 Daasanaagu.mp3", "Puttur Narasimha Nayak ? Haribhajane Maado ? CC BY-NC-ND 4.0 via Internet Archive"),
                track("hb-02", "Pavamana", "Puttur Narasimha Nayak", "Haribhajane Maado ? Puttur Narasimha Nayak", "Dasara Pada", "Devotional", "Kannada",
                        "Haribhajane-Maado", "002 Pavamana.mp3", "Puttur Narasimha Nayak ? Haribhajane Maado ? CC BY-NC-ND 4.0 via Internet Archive"),
                track("hb-03", "Aane Banthane", "Puttur Narasimha Nayak", "Haribhajane Maado ? Puttur Narasimha Nayak", "Dasara Pada", "Devotional", "Kannada",
                        "Haribhajane-Maado", "003 Aane banthane.mp3", "Puttur Narasimha Nayak ? Haribhajane Maado ? CC BY-NC-ND 4.0 via Internet Archive"),
                track("hb-04", "Smarisi Badukiro", "Puttur Narasimha Nayak", "Haribhajane Maado ? Puttur Narasimha Nayak", "Dasara Pada", "Devotional", "Kannada",
                        "Haribhajane-Maado", "004 Smarisi badukiro.mp3", "Puttur Narasimha Nayak ? Haribhajane Maado ? CC BY-NC-ND 4.0 via Internet Archive"),
                track("hb-05", "Ambiga Naa Ninna Nambide", "Puttur Narasimha Nayak", "Haribhajane Maado ? Puttur Narasimha Nayak", "Dasara Pada", "Devotional", "Kannada",
                        "Haribhajane-Maado", "005 Ambiga na ninna nambide.mp3", "Puttur Narasimha Nayak ? Haribhajane Maado ? CC BY-NC-ND 4.0 via Internet Archive"),
                track("hb-06", "Bhagyada Lakshmi Baramma", "Puttur Narasimha Nayak", "Haribhajane Maado ? Puttur Narasimha Nayak", "Dasara Pada", "Devotional", "Kannada",
                        "Haribhajane-Maado", "006 Bhagyada laxmi baaramma.mp3", "Puttur Narasimha Nayak ? Haribhajane Maado ? CC BY-NC-ND 4.0 via Internet Archive"),
                track("hb-07", "Nammamma Sharade", "Puttur Narasimha Nayak", "Haribhajane Maado ? Puttur Narasimha Nayak", "Dasara Pada", "Devotional", "Kannada",
                        "Haribhajane-Maado", "007 Nammamma Sharade.mp3", "Puttur Narasimha Nayak ? Haribhajane Maado ? CC BY-NC-ND 4.0 via Internet Archive"),
                track("hb-08", "Rajabeediyolaginda", "Puttur Narasimha Nayak", "Haribhajane Maado ? Puttur Narasimha Nayak", "Dasara Pada", "Devotional", "Kannada",
                        "Haribhajane-Maado", "008 Rajabeediyolaginda.mp3", "Puttur Narasimha Nayak ? Haribhajane Maado ? CC BY-NC-ND 4.0 via Internet Archive"),
                track("hb-09", "Bandano Govinda", "Puttur Narasimha Nayak", "Haribhajane Maado ? Puttur Narasimha Nayak", "Dasara Pada", "Devotional", "Kannada",
                        "Haribhajane-Maado", "009 Bandano govinda.mp3", "Puttur Narasimha Nayak ? Haribhajane Maado ? CC BY-NC-ND 4.0 via Internet Archive"),
                track("hb-10", "Daasa Daasara Maneya", "Puttur Narasimha Nayak", "Haribhajane Maado ? Puttur Narasimha Nayak", "Dasara Pada", "Devotional", "Kannada",
                        "Haribhajane-Maado", "010 Daasa daasara maneya.mp3", "Puttur Narasimha Nayak ? Haribhajane Maado ? CC BY-NC-ND 4.0 via Internet Archive"),
                track("hb-11", "Tungatheeradi Ninta", "Puttur Narasimha Nayak", "Haribhajane Maado ? Puttur Narasimha Nayak", "Dasara Pada", "Devotional", "Kannada",
                        "Haribhajane-Maado", "011 Tungatheeradi nintha.mp3", "Puttur Narasimha Nayak ? Haribhajane Maado ? CC BY-NC-ND 4.0 via Internet Archive"),
                track("hb-12", "Sada Enna Hrudayadalli", "Puttur Narasimha Nayak", "Haribhajane Maado ? Puttur Narasimha Nayak", "Dasara Pada", "Devotional", "Kannada",
                        "Haribhajane-Maado", "013 Sada enna hrudayadalli.mp3", "Puttur Narasimha Nayak ? Haribhajane Maado ? CC BY-NC-ND 4.0 via Internet Archive"),
                track("hb-13", "Haribhajane Maado", "Puttur Narasimha Nayak", "Haribhajane Maado ? Puttur Narasimha Nayak", "Dasara Pada", "Devotional", "Kannada",
                        "Haribhajane-Maado", "014 Haribhajane maado.mp3", "Puttur Narasimha Nayak ? Haribhajane Maado ? CC BY-NC-ND 4.0 via Internet Archive"),
                track("hb-14", "Enu Pelali Tangi", "Puttur Narasimha Nayak", "Haribhajane Maado ? Puttur Narasimha Nayak", "Dasara Pada", "Devotional", "Kannada",
                        "Haribhajane-Maado", "015 Enu Pelali Tangi.mp3", "Puttur Narasimha Nayak ? Haribhajane Maado ? CC BY-NC-ND 4.0 via Internet Archive"),

                // Official: Vijaya Kavacha ? Puttur Narasimha Nayak
                track("vk-01", "Vijaya Kavacha", "Puttur Narasimha Nayak", "Vijaya Kavacha ? Puttur Narasimha Nayak", "Devotional Stotra", "Devotional", "Kannada",
                        "Vijayakavacha", "VijayaKavacha.mp3", "Puttur Narasimha Nayak ? Vijayakavacha ? CC0/Public Domain via Internet Archive"),

                // Trending / variety (open-licensed, Internet Archive)
                Song.builder("tr-01", "Code Monkey")
                        .artist("Jonathan Coulton").albumOrCollection("Trending / Variety")
                        .genre("Indie Pop").themeKey("happy").language("English").occasion(null)
                        .mood("Happy").mood("Energetic")
                        .sourceItemId("code-monkey").sourceFileName("Code Monkey.mp3")
                        .sourceUrl(IA + "code-monkey/Code%20Monkey.mp3")
                        .licenseAttribution("Jonathan Coulton ? CC BY-NC 3.0 via Internet Archive")
                        .downloadPermitted(true).cacheStatus(CacheStatus.NOT_CACHED).build(),
                Song.builder("tr-02", "Making Me Nervous")
                        .artist("Brad Sucks").albumOrCollection("Trending / Variety")
                        .genre("Indie Rock").themeKey("focus").language("English").occasion(null)
                        .mood("Focus").mood("Energetic")
                        .sourceItemId("bs-i-dont-know-what-im-doing-remastered").sourceFileName("01 Making Me Nervous.mp3")
                        .sourceUrl(IA + "bs-i-dont-know-what-im-doing-remastered/01%20Making%20Me%20Nervous.mp3")
                        .licenseAttribution("Brad Sucks ? CC BY-NC 4.0 via Internet Archive")
                        .downloadPermitted(true).cacheStatus(CacheStatus.NOT_CACHED).build(),
                Song.builder("tr-03", "Fake It")
                        .artist("Brad Sucks").albumOrCollection("Trending / Variety")
                        .genre("Indie Rock").themeKey("happy").language("English").occasion(null)
                        .mood("Happy").mood("Chill")
                        .sourceItemId("bs-out-of-it-remastered").sourceFileName("03 Fake It.mp3")
                        .sourceUrl(IA + "bs-out-of-it-remastered/03%20Fake%20It.mp3")
                        .licenseAttribution("Brad Sucks ? CC BY-NC 4.0 via Internet Archive")
                        .downloadPermitted(true).cacheStatus(CacheStatus.NOT_CACHED).build(),
                Song.builder("tr-04", "Gymnopedie No 1")
                        .artist("Kevin MacLeod").albumOrCollection("Trending / Variety")
                        .genre("Classical").themeKey("calm").language(null).occasion("Relaxation")
                        .mood("Calm").mood("Classical")
                        .sourceFileName("Gymnopedie No 1.mp3")
                        .sourceUrl("https://incompetech.com/music/royalty-free/mp3-royaltyfree/Gymnopedie%20No%201.mp3")
                        .licenseAttribution("Kevin MacLeod (incompetech.com) ? CC BY 3.0")
                        .downloadPermitted(true).cacheStatus(CacheStatus.NOT_CACHED).build()
        );
    }
}
