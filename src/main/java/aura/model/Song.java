package aura.model;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.stage.Stage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Collections;
import java.util.Objects;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.concurrent.Task;
import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;
import javafx.util.Duration;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Optional;
import java.util.LinkedHashMap;
import java.util.Map;
import javafx.beans.value.ChangeListener;
import javafx.animation.FadeTransition;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;
import javafx.stage.FileChooser;

/**
 * AURA song metadata model — the single Song definition used across the application.
 *
 * <p>Fields are final except {@code cacheStatus}, which the cache service updates
 * as files are resolved. {@code moods} is defensively copied and never null.
 * {@code downloadPermitted} gates remote caching: a track must never be downloaded
 * when this is false (licence/availability), even if a sourceUrl exists.
 */
public final class Song {

    /** Lifecycle of a Song's local audio file. */
    public enum CacheStatus {
        UNKNOWN,
        NOT_CACHED,
        CACHING,
        CACHED,
        FAILED,
        NOT_PERMITTED
    }

    private final String id;
    private final String title;
    private final String artist;
    private final String albumOrCollection;
    private final String genre;
    private final List<String> moods;
    private final String sourceItemId;
    private final String sourceFileName;
    private final String sourceUrl;
    private final String localCachePath;
    private final String licenseAttribution;
    private final String themeKey;
    /** Optional extension beyond the agreed fields: artwork image path or file:/http(s): URL. */
    private final String artworkPath;
    private final boolean downloadPermitted;
    /**
     * Item 6 — optional browsing metadata. All three default to null / 0 and
     * are absent from pre-Item-6 data files: old JSON loads unchanged, and
     * {@link aura.service.LibraryMigration} later fills language/occasion from
     * the catalogue's own record for the same song id (never overwriting a
     * value that is already stored). {@code durationMillis} is 0 when unknown.
     */
    private final String language;
    private final String occasion;
    private final long durationMillis;
    private volatile CacheStatus cacheStatus;

    private Song(Builder b) {
        this.id = b.id;
        this.title = b.title;
        this.artist = b.artist;
        this.albumOrCollection = b.albumOrCollection;
        this.genre = b.genre;
        this.moods = Collections.unmodifiableList(new ArrayList<>(b.moods));
        this.sourceItemId = b.sourceItemId;
        this.sourceFileName = b.sourceFileName;
        this.sourceUrl = b.sourceUrl;
        this.localCachePath = b.localCachePath;
        this.licenseAttribution = b.licenseAttribution;
        this.themeKey = b.themeKey;
        this.artworkPath = b.artworkPath;
        this.downloadPermitted = b.downloadPermitted;
        this.language = b.language;
        this.occasion = b.occasion;
        this.durationMillis = b.durationMillis;
        this.cacheStatus = b.cacheStatus == null ? CacheStatus.UNKNOWN : b.cacheStatus;
    }

    /** Convenience constructor for local files (demo songs, user-opened files). */
    public Song(String id, String title, String artist, String genre, String themeKey, String localCachePath) {
        this(new Builder(id, title)
                .artist(artist).genre(genre).themeKey(themeKey).localCachePath(localCachePath)
                .downloadPermitted(true)
                .cacheStatus(CacheStatus.CACHED));
    }

    public static Builder builder(String id, String title) {
        return new Builder(id, title);
    }

    public String getId() { return id; }
    public String getTitle() { return title; }
    public String getArtist() { return artist; }
    public String getAlbumOrCollection() { return albumOrCollection; }
    public String getGenre() { return genre; }
    public List<String> getMoods() { return moods; }
    public String getSourceItemId() { return sourceItemId; }
    public String getSourceFileName() { return sourceFileName; }
    public String getSourceUrl() { return sourceUrl; }
    public String getLocalCachePath() { return localCachePath; }
    public String getLicenseAttribution() { return licenseAttribution; }
    public String getThemeKey() { return themeKey; }
    public String getArtworkPath() { return artworkPath; }
    public boolean isDownloadPermitted() { return downloadPermitted; }
    public String getLanguage() { return language; }
    public String getOccasion() { return occasion; }
    /** Known length in milliseconds; 0 means unknown (never guessed). */
    public long getDurationMillis() { return durationMillis; }
    public CacheStatus getCacheStatus() { return cacheStatus; }

    /**
     * Item 6 copy-with: a copy of this song carrying the given browsing
     * metadata (a null argument keeps the current value). Every other field is
     * copied verbatim — used by {@code LibraryMigration} when it rewrites old
     * data files, so no stored field may be lost in the round trip.
     */
    public Song withMetadata(String language, String occasion) {
        String lang = language != null ? language : this.language;
        String occ = occasion != null ? occasion : this.occasion;
        if (Objects.equals(lang, this.language) && Objects.equals(occ, this.occasion)) return this;
        return Song.builder(id, title)
                .artist(artist).albumOrCollection(albumOrCollection).genre(genre)
                .moods(moods)
                .sourceItemId(sourceItemId).sourceFileName(sourceFileName).sourceUrl(sourceUrl)
                .localCachePath(localCachePath).licenseAttribution(licenseAttribution)
                .themeKey(themeKey).artworkPath(artworkPath)
                .downloadPermitted(downloadPermitted).cacheStatus(cacheStatus)
                .language(lang).occasion(occ).durationMillis(durationMillis)
                .build();
    }

    /** Updated by AudioCacheService as resolution proceeds. Volatile: set off the FX thread. */
    public void setCacheStatus(CacheStatus cacheStatus) {
        this.cacheStatus = cacheStatus == null ? CacheStatus.UNKNOWN : cacheStatus;
    }

    public boolean hasLocalFile() {
        return localCachePath != null && !localCachePath.isBlank();
    }

    /** Identity is the shared song id (used for duplicate-play guards and queue lookup). */
    @Override public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Song other)) return false;
        return Objects.equals(id, other.id);
    }

    @Override public int hashCode() { return Objects.hashCode(id); }

    /** List-friendly label: "Title — Artist". */
    @Override public String toString() {
        String t = title == null || title.isBlank() ? "(untitled)" : title;
        return artist == null || artist.isBlank() ? t : t + " — " + artist;
    }

    public static final class Builder {
        private final String id;
        private final String title;
        private String artist, albumOrCollection, genre, sourceItemId, sourceFileName,
                sourceUrl, localCachePath, licenseAttribution, themeKey, artworkPath,
                language, occasion;
        private long durationMillis;
        private final List<String> moods = new ArrayList<>();
        private boolean downloadPermitted;
        private CacheStatus cacheStatus;

        private Builder(String id, String title) { this.id = id; this.title = title; }
        public Builder artist(String v) { artist = v; return this; }
        public Builder albumOrCollection(String v) { albumOrCollection = v; return this; }
        public Builder genre(String v) { genre = v; return this; }
        public Builder moods(List<String> v) { moods.clear(); if (v != null) moods.addAll(v); return this; }
        public Builder mood(String v) { moods.add(v); return this; }
        public Builder sourceItemId(String v) { sourceItemId = v; return this; }
        public Builder sourceFileName(String v) { sourceFileName = v; return this; }
        public Builder sourceUrl(String v) { sourceUrl = v; return this; }
        public Builder localCachePath(String v) { localCachePath = v; return this; }
        public Builder licenseAttribution(String v) { licenseAttribution = v; return this; }
        public Builder themeKey(String v) { themeKey = v; return this; }
        public Builder artworkPath(String v) { artworkPath = v; return this; }
        public Builder downloadPermitted(boolean v) { downloadPermitted = v; return this; }
        public Builder cacheStatus(CacheStatus v) { cacheStatus = v; return this; }
        /** Item 6: optional browsing metadata; null keeps "unknown" (never guessed). */
        public Builder language(String v) { language = v; return this; }
        public Builder occasion(String v) { occasion = v; return this; }
        /** Known length in ms; 0 = unknown. */
        public Builder durationMillis(long v) { durationMillis = Math.max(0, v); return this; }
        public Song build() { return new Song(this); }
    }
}

/**
 * The single shared playback engine for AURA. Every screen must observe
 * this one instance — never create a second MediaPlayer/service elsewhere.
 *
 * <p>Threading: public operations are called from the JavaFX Application Thread
 * (UI actions). Cache/file/network work runs on a daemon worker thread; all
 * property updates and MediaPlayer callback handling happen on the FX thread.
 *
 * <p>Stale-callback safety: every play/stop/dispose installs a fresh generation
 * token. Async callbacks (cache task, Media/MediaPlayer events) capture their
 * token and do nothing unless it is still the current token AND their player is
 * still {@link #mediaPlayer}. Rapid track switching therefore cannot let the old
 * track drive the new track's UI, and two tracks can never play together (the old
 * player is stopped+disposed before a new one is created).
 */
