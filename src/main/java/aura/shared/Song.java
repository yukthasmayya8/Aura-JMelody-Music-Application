package aura.shared;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Shared AURA song metadata model (single definition for the whole team).
 *
 * <p>Integration note: if the team already has its own Song class, delete this file,
 * keep the field names/semantics above, and adapt AudioCacheService/ThemeService
 * call-sites to the team's accessors — see docs/INTEGRATION.md. Do NOT keep two
 * competing Song classes in the integrated app.
 *
 * <p>Fields are final except {@code cacheStatus}, which the cache service updates
 * as files are resolved. {@code moods} is defensively copied and never null.
 * {@code downloadPermitted} gates remote caching: a track must never be downloaded
 * when this is false (licence/availability), even if a sourceUrl exists.
 */
public final class Song {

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
    public CacheStatus getCacheStatus() { return cacheStatus; }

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
                sourceUrl, localCachePath, licenseAttribution, themeKey, artworkPath;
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
        public Song build() { return new Song(this); }
    }
}
