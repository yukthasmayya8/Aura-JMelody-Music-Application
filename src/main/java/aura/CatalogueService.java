package musicplayer.service;

import musicplayer.model.Song;
import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** All HTTP + JSON work for the Home screen lives here, never in event handlers. */
public class CatalogueService {
    private static final int PAGE_SIZE = 20;   // bounded search – never fetch the whole catalogue
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    /** Search Internet Archive audio items (one page). Runs off the FX thread. */
    public CompletableFuture<List<Song>> search(String query, int page) {
        String q = "(" + query + ") AND mediatype:audio";
        String url = "https://archive.org/advancedsearch.php?q=" + enc(q)
                + "&fl[]=identifier&fl[]=title&fl[]=creator&fl[]=collection&fl[]=licenseurl"
                + "&rows=" + PAGE_SIZE + "&page=" + page + "&output=json";
        return get(url).thenApply(this::parseSearch);
    }

    /** Inspects item metadata to find a real audio file. Updates the song's availability. */
    public CompletableFuture<Song> resolveAudio(Song song) {
        String url = "https://archive.org/metadata/" + enc(song.getItemId());
        return get(url).thenApply(body -> {
            JSONObject root = new JSONObject(body);
            JSONArray files = root.optJSONArray("files");
            if (files != null) {
                for (int i = 0; i < files.length(); i++) {
                    JSONObject f = files.optJSONObject(i);
                    if (f == null) continue;
                    String name = f.optString("name", "");
                    String format = f.optString("format", "").toLowerCase();
                    boolean audio = name.toLowerCase().matches(".*\\.(mp3|m4a|wav)$")
                            || format.contains("mp3");
                    if (audio && !f.optBoolean("private", false)) {
                        song.setFileName(name);
                        song.setSourceUrl("https://archive.org/download/"
                                + song.getItemId() + "/" + enc(name).replace("+", "%20"));
                        song.setAvailability(Song.Availability.AVAILABLE_TO_CACHE);
                        return song;
                    }
                }
            }
            song.setAvailability(Song.Availability.UNAVAILABLE);
            return song;
        }).exceptionally(ex -> { song.setAvailability(Song.Availability.UNAVAILABLE); return song; });
    }

    private CompletableFuture<String> get(String url) {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(15))
                .header("User-Agent", "StudentJavaMusicPlayer/1.0")
                .GET().build();
        return http.sendAsync(req, HttpResponse.BodyHandlers.ofString()).thenApply(r -> {
            if (r.statusCode() != 200) throw new RuntimeException("Catalogue returned HTTP " + r.statusCode());
            return r.body();
        });
    }

    private List<Song> parseSearch(String body) {
        List<Song> songs = new ArrayList<>();
        JSONObject response = new JSONObject(body).optJSONObject("response");
        if (response == null) return songs;
        JSONArray docs = response.optJSONArray("docs");
        if (docs == null) return songs;
        for (int i = 0; i < docs.length(); i++) {
            JSONObject d = docs.optJSONObject(i);
            if (d == null || d.optString("identifier").isBlank()) continue;
            songs.add(new Song(d.optString("identifier"), text(d, "title"), text(d, "creator"),
                    text(d, "collection"), text(d, "licenseurl")));
        }
        return songs;
    }

    /** Fields can be a string OR an array – handle both safely. */
    private static String text(JSONObject o, String key) {
        Object v = o.opt(key);
        if (v instanceof JSONArray a) return a.length() > 0 ? a.optString(0) : null;
        return v == null ? null : v.toString();
    }

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }
}
