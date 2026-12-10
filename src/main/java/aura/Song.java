package musicplayer.model;

import java.util.Objects;

/** Shared Song model. Agree on this with the team – do NOT create a second Song class. */
public class Song {
    public enum Availability { CHECKING, AVAILABLE_TO_CACHE, CACHED, UNAVAILABLE }

    private final String id;          // stable: itemId + "/" + fileName (or itemId until resolved)
    private final String itemId;      // Internet Archive identifier
    private final String title;
    private final String artist;
    private final String collection;
    private final String licence;
    private String fileName;          // chosen audio file (set after metadata check)
    private String sourceUrl;         // direct download/stream URL
    private Availability availability = Availability.CHECKING;

    public Song(String itemId, String title, String artist, String collection, String licence) {
        this.itemId = itemId;
        this.id = itemId;
        this.title = blank(title) ? "Untitled recording" : title;
        this.artist = blank(artist) ? "Unknown artist" : artist;
        this.collection = blank(collection) ? null : collection;
        this.licence = blank(licence) ? null : licence;
    }

    private static boolean blank(String s) { return s == null || s.isBlank(); }

    public String getId() { return fileName == null ? id : itemId + "/" + fileName; }
    public String getItemId() { return itemId; }
    public String getTitle() { return title; }
    public String getArtist() { return artist; }
    public String getCollection() { return collection; }
    public String getLicence() { return licence; }
    public String getFileName() { return fileName; }
    public String getSourceUrl() { return sourceUrl; }
    public Availability getAvailability() { return availability; }

    public void setFileName(String fileName) { this.fileName = fileName; }
    public void setSourceUrl(String sourceUrl) { this.sourceUrl = sourceUrl; }
    public void setAvailability(Availability a) { this.availability = a; }

    @Override public boolean equals(Object o) {
        return o instanceof Song s && Objects.equals(getId(), s.getId());
    }
    @Override public int hashCode() { return Objects.hash(getId()); }
}
