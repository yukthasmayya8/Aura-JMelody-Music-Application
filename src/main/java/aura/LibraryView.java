package aura;

import aura.model.Song;
import aura.service.PlaybackService;
import aura.model.Song.CacheStatus;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.io.File;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;

/**
 * Member 3 - My Library (Favourites + Recently Played).
 * JavaFX view only: no file I/O, no JSON parsing, no local MediaPlayer.
 */
public final class LibraryView extends BorderPane {

    private static final DateTimeFormatter TIME_FMT =
            DateTimeFormatter.ofPattern("MMM d, yyyy h:mm a").withZone(ZoneId.systemDefault());

    private final LibraryService libraryService;
    private final RecentlyPlayedService historyService;
    private final PlaybackService playbackService;
    private final Runnable discoverAction;

    private final Label countLabel = new Label();
    private final Label statusLabel = new Label();
    private final Label emptyLabel = new Label();
    private final Button discoverButton = new Button("Discover Music");

    private final ListView<Song> favouritesList = new ListView<>();
    private final ListView<RecentlyPlayedService.Entry> historyList = new ListView<>();

    private final Button favouritesTab = new Button("Favourites");
    private final Button historyTab = new Button("Recently Played");
    private final VBox favouritesBox = new VBox(10);
    private final VBox historyBox = new VBox(10);

    // Phase 1: instant search over both tabs (full lists kept for re-filtering).
    private final javafx.scene.control.TextField searchField = new javafx.scene.control.TextField();
    private List<Song> allFavourites = List.of();
    private List<RecentlyPlayedService.Entry> allHistory = List.of();

    public LibraryView(LibraryService libraryService,
                       RecentlyPlayedService historyService,
                       PlaybackService playbackService,
                       Runnable discoverAction) {
        this.libraryService = Objects.requireNonNull(libraryService, "libraryService");
        this.historyService = Objects.requireNonNull(historyService, "historyService");
        this.playbackService = Objects.requireNonNull(playbackService, "playbackService");
        this.discoverAction = discoverAction;
        buildUi();
        showFavourites();
        refresh();
    }

    private void buildUi() {
        Label heading = new Label("My Library");
        heading.setStyle("-fx-font-size: 28px; -fx-font-weight: bold; -fx-text-fill: white;");
        Label description = new Label("Your saved favourites and listening history, kept on this device.");
        description.setStyle("-fx-text-fill: #cbd5e1; -fx-font-size: 13px;");

        favouritesTab.setOnAction(e -> showFavourites());
        historyTab.setOnAction(e -> showHistory());
        HBox tabs = new HBox(10, favouritesTab, historyTab);
        tabs.setAlignment(Pos.CENTER_LEFT);

        searchField.setPromptText("Search your library (title, artist, mood)…");
        searchField.setStyle("-fx-background-color: rgba(255,255,255,0.12); -fx-background-radius: 12;"
                + " -fx-text-fill: #e2e8f0; -fx-prompt-text-fill: #94a3b8; -fx-padding: 8 12 8 12;");
        searchField.textProperty().addListener((obs, o, n) -> applyFilter());

        countLabel.setStyle("-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: white;");
        statusLabel.setWrapText(true);
        statusLabel.setStyle("-fx-text-fill: #fbbf24;");
        emptyLabel.setWrapText(true);
        emptyLabel.setStyle("-fx-text-fill: #cbd5e1; -fx-font-size: 13px;");

        discoverButton.setOnAction(e -> { if (discoverAction != null) discoverAction.run(); });
        discoverButton.setVisible(discoverAction != null);
        discoverButton.setManaged(discoverAction != null);

        configureFavouritesList();
        configureHistoryList();

        VBox.setVgrow(favouritesList, Priority.ALWAYS);
        VBox.setVgrow(historyList, Priority.ALWAYS);
        favouritesBox.getChildren().add(favouritesList);
        historyBox.getChildren().add(historyList);

        VBox top = new VBox(8, heading, description, tabs, searchField, countLabel, statusLabel);
        top.setPadding(new Insets(16, 16, 8, 16));

        VBox center = new VBox(10, favouritesBox, emptyLabel, discoverButton);
        center.setPadding(new Insets(0, 16, 16, 16));
        VBox.setVgrow(favouritesBox, Priority.ALWAYS);
        VBox.setVgrow(historyBox, Priority.ALWAYS);

        setTop(top);
        setCenter(center);
        setPadding(new Insets(4));
        setStyle("-fx-background-color: #0b1026;");
    }

    private void configureFavouritesList() {
        favouritesList.setPlaceholder(new Label(""));
        favouritesList.setCellFactory(list -> new ListCell<>() {
            private final Label title = new Label();
            private final Label meta = new Label();
            private final Label availability = new Label();
            private final Button play = new Button("Play");
            private final Button remove = new Button("Remove ♥");
            private final VBox text = new VBox(2, title, meta, availability);
            private final Region spacer = new Region();
            private final HBox row = new HBox(10, text, spacer, play, remove);
            {
                title.setStyle("-fx-font-weight: bold;");
                meta.setStyle("-fx-text-fill: #555555;");
                availability.setStyle("-fx-text-fill: #b45309; -fx-font-size: 11px;");
                availability.setVisible(false); availability.setManaged(false);
                HBox.setHgrow(spacer, Priority.ALWAYS);
                row.setAlignment(Pos.CENTER_LEFT);
                row.setPadding(new Insets(6, 4, 6, 4));
                play.setOnAction(e -> {
                    Song song = getItem();
                    if (song == null) return;
                    if (!isPlayable(song)) { showStatus("This track is not available right now. It is not cached locally and cannot be played."); return; }
                    clearStatus();
                    // Queue the whole visible list so Prev/Next/shuffle/repeat work from here too.
                    playbackService.playQueue(List.copyOf(favouritesList.getItems()), Math.max(0, getIndex()));
                });
                remove.setOnAction(e -> {
                    Song song = getItem();
                    if (song == null) return;
                    boolean removed = libraryService.removeFavourite(song.getId());
                    if (removed) { clearStatus(); refresh(); }
                    else { showStatus(messageOrDefault(libraryService.getStorageWarning(), "Could not remove the favourite. Please try again.")); refresh(); }
                });
            }
            @Override protected void updateItem(Song song, boolean empty) {
                super.updateItem(song, empty);
                if (empty || song == null) { setGraphic(null); return; }
                title.setText(displayTitle(song));
                meta.setText(metaLine(song));
                boolean playable = isPlayable(song);
                if (!playable) { availability.setText("Unavailable (not cached / source unavailable)"); availability.setVisible(true); availability.setManaged(true); }
                else if (needsFetch(song)) { availability.setText("Saved locally - may need to be fetched before playing"); availability.setVisible(true); availability.setManaged(true); }
                else { availability.setVisible(false); availability.setManaged(false); }
                play.setDisable(!playable);
                setGraphic(row);
            }
        });
    }

    private void configureHistoryList() {
        historyList.setPlaceholder(new Label(""));
        historyList.setCellFactory(list -> new ListCell<>() {
            private final Label title = new Label();
            private final Label meta = new Label();
            private final Label availability = new Label();
            private final Button play = new Button("Play");
            private final Button fav = new Button();
            private final VBox text = new VBox(2, title, meta, availability);
            private final Region spacer = new Region();
            private final HBox row = new HBox(10, text, spacer, play, fav);
            {
                title.setStyle("-fx-font-weight: bold;");
                meta.setStyle("-fx-text-fill: #555555;");
                availability.setStyle("-fx-text-fill: #b45309; -fx-font-size: 11px;");
                availability.setVisible(false); availability.setManaged(false);
                HBox.setHgrow(spacer, Priority.ALWAYS);
                row.setAlignment(Pos.CENTER_LEFT);
                row.setPadding(new Insets(6, 4, 6, 4));
                play.setOnAction(e -> {
                    RecentlyPlayedService.Entry entry = getItem();
                    if (entry == null || entry.getSong() == null) return;
                    Song song = entry.getSong();
                    if (!isPlayable(song)) { showStatus("This track is not available right now. It is not cached locally and cannot be played."); return; }
                    clearStatus();
                    // Queue the visible history (skipping entries without a song).
                    List<Song> songs = new java.util.ArrayList<>();
                    int target = -1;
                    List<RecentlyPlayedService.Entry> items = historyList.getItems();
                    for (int i = 0; i < items.size(); i++) {
                        Song s = items.get(i).getSong();
                        if (s == null) continue;
                        if (i == getIndex()) target = songs.size();
                        songs.add(s);
                    }
                    if (target >= 0) playbackService.playQueue(songs, target);
                });
                fav.setOnAction(e -> {
                    RecentlyPlayedService.Entry entry = getItem();
                    if (entry == null || entry.getSong() == null) return;
                    Song song = entry.getSong();
                    boolean ok = libraryService.isFavourite(song.getId()) ? libraryService.removeFavourite(song.getId()) : libraryService.addFavourite(song);
                    if (!ok) showStatus(messageOrDefault(libraryService.getStorageWarning(), "Could not update favourites. Please try again."));
                    else clearStatus();
                    refresh();
                });
            }
            @Override protected void updateItem(RecentlyPlayedService.Entry entry, boolean empty) {
                super.updateItem(entry, empty);
                if (empty || entry == null || entry.getSong() == null) { setGraphic(null); return; }
                Song song = entry.getSong();
                title.setText(displayTitle(song));
                String when = TIME_FMT.format(Instant.ofEpochMilli(entry.getPlayedAtEpochMillis()));
                meta.setText(metaLine(song) + "  |  Played: " + when);
                boolean playable = isPlayable(song);
                if (!playable) { availability.setText("Unavailable (not cached / source unavailable)"); availability.setVisible(true); availability.setManaged(true); }
                else if (needsFetch(song)) { availability.setText("Saved locally - may need to be fetched before playing"); availability.setVisible(true); availability.setManaged(true); }
                else { availability.setVisible(false); availability.setManaged(false); }
                play.setDisable(!playable);
                fav.setText(libraryService.isFavourite(song.getId()) ? "Unfavourite ♥" : "Favourite ♡");
                setGraphic(row);
            }
        });
    }

    private void showFavourites() {
        favouritesBox.setVisible(true); favouritesBox.setManaged(true);
        historyBox.setVisible(false); historyBox.setManaged(false);
        VBox center = (VBox) getCenter();
        center.getChildren().setAll(favouritesBox, emptyLabel, discoverButton);
        VBox.setVgrow(favouritesBox, Priority.ALWAYS);
        styleTabs(true);
        refresh();
    }

    private void showHistory() {
        favouritesBox.setVisible(false); favouritesBox.setManaged(false);
        historyBox.setVisible(true); historyBox.setManaged(true);
        VBox center = (VBox) getCenter();
        center.getChildren().setAll(historyBox, emptyLabel, discoverButton);
        VBox.setVgrow(historyBox, Priority.ALWAYS);
        styleTabs(false);
        refresh();
    }

    public void refresh() {
        allFavourites = libraryService.getFavourites();
        allHistory = historyService.getEntries();
        applyFilter();
        String warning = joinWarnings(libraryService.getStorageWarning(), historyService.getStorageWarning());
        if (warning != null) showStatus(warning); else clearStatus();
        boolean showingFavourites = favouritesBox.isVisible();
        if (showingFavourites) {
            countLabel.setText("Favourites (" + allFavourites.size()
                    + (favouritesList.getItems().size() != allFavourites.size()
                    ? ", " + favouritesList.getItems().size() + " shown" : "") + ")");
            boolean empty = allFavourites.isEmpty();
            boolean noMatches = !empty && favouritesList.getItems().isEmpty();
            favouritesList.setVisible(!empty); favouritesList.setManaged(!empty);
            emptyLabel.setText(empty ? "No favourites yet. Discover music to add songs you love."
                    : noMatches ? "No favourites match your search." : "");
            emptyLabel.setVisible(empty || noMatches); emptyLabel.setManaged(empty || noMatches);
            discoverButton.setVisible(empty && discoverAction != null); discoverButton.setManaged(empty && discoverAction != null);
        } else {
            countLabel.setText("Recently Played (" + allHistory.size()
                    + (historyList.getItems().size() != allHistory.size()
                    ? ", " + historyList.getItems().size() + " shown" : "") + ")");
            boolean empty = allHistory.isEmpty();
            boolean noMatches = !empty && historyList.getItems().isEmpty();
            historyList.setVisible(!empty); historyList.setManaged(!empty);
            emptyLabel.setText(empty ? "You haven't played any tracks yet. Discover music to get started."
                    : noMatches ? "No history entries match your search." : "");
            emptyLabel.setVisible(empty || noMatches); emptyLabel.setManaged(empty || noMatches);
            discoverButton.setVisible(empty && discoverAction != null); discoverButton.setManaged(empty && discoverAction != null);
        }
    }

    /** Re-filter both tabs against the instant search box. */
    private void applyFilter() {
        String query = searchField.getText();
        favouritesList.getItems().setAll(aura.service.SongSearch.filter(allFavourites, query));
        List<RecentlyPlayedService.Entry> filtered = new java.util.ArrayList<>();
        for (RecentlyPlayedService.Entry e : allHistory) {
            if (e.getSong() == null || aura.service.SongSearch.matches(e.getSong(), query)) filtered.add(e);
        }
        historyList.getItems().setAll(filtered);
    }

    private static String displayTitle(Song s) { String t = s.getTitle(); return (t == null || t.isBlank()) ? "(untitled)" : t; }
    private static String metaLine(Song s) {
        String artist = (s.getArtist() == null || s.getArtist().isBlank()) ? "Unknown artist" : s.getArtist();
        String album = s.getAlbumOrCollection();
        return (album != null && !album.isBlank()) ? artist + " • " + album : artist;
    }
    private static boolean isPlayable(Song s) {
        if (s == null) return false;
        if (hasLocalCachedFile(s)) return true;
        String url = s.getSourceUrl();
        return url != null && !url.isBlank() && s.isDownloadPermitted();
    }
    private static boolean needsFetch(Song s) {
        if (s == null) return false;
        if (hasLocalCachedFile(s)) return false;
        String url = s.getSourceUrl();
        return url != null && !url.isBlank() && s.isDownloadPermitted();
    }
    private static boolean hasLocalCachedFile(Song s) {
        String path = s.getLocalCachePath();
        if (path == null || path.isBlank()) return false;
        File f = new File(path);
        return f.isFile() && f.length() > 0;
    }
    private void styleTabs(boolean favouritesActive) {
        favouritesTab.setStyle(favouritesActive ? "-fx-font-weight: bold; -fx-underline: true;" : "-fx-font-weight: normal;");
        historyTab.setStyle(!favouritesActive ? "-fx-font-weight: bold; -fx-underline: true;" : "-fx-font-weight: normal;");
    }
    private void showStatus(String msg) { statusLabel.setText(msg == null ? "" : msg); statusLabel.setVisible(msg != null && !msg.isBlank()); statusLabel.setManaged(msg != null && !msg.isBlank()); }
    private void clearStatus() { showStatus(null); }
    private static String joinWarnings(String a, String b) {
        if (a != null && !a.isBlank() && b != null && !b.isBlank()) return a + " " + b;
        if (a != null && !a.isBlank()) return a; if (b != null && !b.isBlank()) return b; return null;
    }
    private static String messageOrDefault(String msg, String fallback) { return (msg == null || msg.isBlank()) ? fallback : msg; }
}
