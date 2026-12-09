package aura.playback;

import aura.shared.CacheStatus;
import aura.shared.Song;
import javafx.concurrent.Task;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Optional;

/**
 * File-system AudioCacheService.
 *
 * <p>Resolution order: (1) Song.localCachePath if it is a non-empty file;
 * (2) Song.sourceUrl as file: URI / plain existing path; (3) http(s) download
 * into the cache directory — ONLY when {@code song.isDownloadPermitted()}.
 * Downloaded/cached files are validated (exists, length &gt; 0) before use.
 * {@link #resolve(Song)} is blocking: call it off the JavaFX thread (the Task does).
 */
public class FileAudioCacheService implements AudioCacheService {

    private final Path cacheDir;

    public FileAudioCacheService() {
        this(Path.of(System.getProperty("user.home"), ".aura", "cache"));
    }

    public FileAudioCacheService(Path cacheDir) {
        this.cacheDir = cacheDir;
    }

    public Path getCacheDir() { return cacheDir; }

    @Override
    public Optional<File> getCachedFile(Song song) {
        if (song == null) return Optional.empty();
        Optional<File> f = localFileOf(song);
        return f.filter(x -> x.isFile() && x.length() > 0);
    }

    @Override
    public Task<File> resolveTask(Song song) {
        return new Task<>() {
            @Override protected File call() throws Exception {
                return resolve(song);
            }
        };
    }

    /** Blocking resolution. Throws IOException with a user-readable reason on failure. */
    public File resolve(Song song) throws IOException {
        if (song == null) throw new IOException("No track selected.");

        Optional<File> local = getCachedFile(song);
        if (local.isPresent()) {
            song.setCacheStatus(CacheStatus.CACHED);
            return local.get();
        }
        // localCachePath was named but missing/empty: fall through to sourceUrl only if present.
        String url = song.getSourceUrl() == null ? "" : song.getSourceUrl().strip();
        if (url.isEmpty()) {
            song.setCacheStatus(CacheStatus.FAILED);
            throw new IOException("Audio file not found for “" + song.getTitle()
                    + "”. It has not been cached yet — download it from the library or open a local file.");
        }
        String lower = url.toLowerCase(Locale.ROOT);
        if (lower.startsWith("file:")) {
            File f = new File(URI.create(url));
            if (f.isFile() && f.length() > 0) { song.setCacheStatus(CacheStatus.CACHED); return f; }
            song.setCacheStatus(CacheStatus.FAILED);
            throw new IOException("Local audio file is missing or empty: " + f.getPath());
        }
        if (!(lower.startsWith("http://") || lower.startsWith("https://"))) {
            File f = new File(url);
            if (f.isFile() && f.length() > 0) { song.setCacheStatus(CacheStatus.CACHED); return f; }
            song.setCacheStatus(CacheStatus.FAILED);
            throw new IOException("Unsupported or missing audio source for “" + song.getTitle() + "”.");
        }
        if (!song.isDownloadPermitted()) {
            song.setCacheStatus(CacheStatus.NOT_PERMITTED);
            throw new IOException("“" + song.getTitle() + "” cannot be downloaded (licence/availability). "
                    + "Supply a local cached file to play it.");
        }
        // Permitted remote download into cache.
        song.setCacheStatus(CacheStatus.CACHING);
        try {
            Files.createDirectories(cacheDir);
            Path target = cacheDir.resolve(cacheFileName(song, url));
            if (Files.isRegularFile(target) && Files.size(target) > 0) {
                song.setCacheStatus(CacheStatus.CACHED);
                return target.toFile();
            }
            download(url, target);
            if (!Files.isRegularFile(target) || Files.size(target) == 0) {
                Files.deleteIfExists(target);
                throw new IOException("Downloaded audio was empty for “" + song.getTitle() + "”.");
            }
            song.setCacheStatus(CacheStatus.CACHED);
            return target.toFile();
        } catch (IOException e) {
            song.setCacheStatus(CacheStatus.FAILED);
            throw e;
        }
    }

    private void download(String url, Path target) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(10_000);
        conn.setReadTimeout(20_000);
        conn.setInstanceFollowRedirects(true);
        conn.setRequestProperty("User-Agent", "AURA-JavaFX-Player/1.0");
        int code = conn.getResponseCode();
        if (code < 200 || code >= 300) {
            conn.disconnect();
            throw new IOException("Download failed (HTTP " + code + ") for " + url);
        }
        try (InputStream in = conn.getInputStream()) {
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            conn.disconnect();
        }
    }

    private Optional<File> localFileOf(Song song) {
        if (!song.hasLocalFile()) return Optional.empty();
        return Optional.of(new File(song.getLocalCachePath()));
    }

    static String cacheFileName(Song song, String url) {
        String raw = song.getSourceFileName();
        if (raw == null || raw.isBlank()) {
            String path = "";
            try { path = URI.create(url).getPath(); } catch (Exception ignored) { /* fall through */ }
            int slash = path.lastIndexOf('/');
            raw = slash >= 0 ? path.substring(slash + 1) : "track";
        }
        String id = song.getId() == null ? "track" : song.getId();
        return sanitize(id) + "-" + sanitize(raw.isBlank() ? "track" : raw);
    }

    static String sanitize(String s) {
        return s.replaceAll("[^A-Za-z0-9._-]", "_");
    }
}
