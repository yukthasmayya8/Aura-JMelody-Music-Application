package aura;

import aura.model.Song;
import aura.service.PlaybackService;
import aura.model.Song.CacheStatus;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;

import java.io.File;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Member 3 - My Library (Favourites + Recently Played + My Music).
 * JavaFX view only: no file I/O, no JSON parsing, no local MediaPlayer.
 *
 * <p>Item 6 adds the My Music tab (recursive folder import and
 * drag-and-drop of the user's own files — the scan/probe runs off the FX
 * thread through {@link aura.service.MyMusicImport}) and the language /
 * occasion / artist filter chips (pure logic in {@link aura.service.LibraryChips}).
 *
 * <p>Item 7 adds the Playlists tab, whose whole implementation lives in
 * {@link PlaylistsPanel} (create/rename/delete, add tracks, play, and
 * JSON/M3U share through {@link aura.service.PlaylistIo}).
 */
public final class LibraryView extends BorderPane {

    private static final DateTimeFormatter TIME_FMT =
            DateTimeFormatter.ofPattern("MMM d, yyyy h:mm a").withZone(ZoneId.systemDefault());

    private final LibraryService libraryService;
    private final RecentlyPlayedService historyService;
    private final PlaybackService playbackService;
    private final MyMusicService myMusicService;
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

    // Item 6 — My Music tab + filter chips.
    private final Button myMusicTab = new Button("My Music");
    private final VBox myMusicBox = new VBox(10);
    private final ListView<Song> myMusicList = new ListView<>();
    private final Button importButton = new Button("Import folder…");
    private final ProgressIndicator importProgress = new ProgressIndicator(0);
    private final FlowPane chipsFlow = new FlowPane(6, 6);
    private final Set<String> selLanguages = new LinkedHashSet<>();
    private final Set<String> selOccasions = new LinkedHashSet<>();
    private final Set<String> selArtists = new LinkedHashSet<>();
    private List<Song> allImports = List.of();
    private volatile boolean importing = false;

    // Item 7 — Playlists tab: create/rename/delete, add tracks, JSON/M3U share.
    private final Button playlistsTab = new Button("Playlists");
    private PlaylistsPanel playlistsPanel;
    /** Search + chips are library chrome; they hide on the Playlists tab. */
    private boolean libraryChrome = true;

    public LibraryView(LibraryService libraryService,
                       RecentlyPlayedService historyService,
                       PlaybackService playbackService,
                       MyMusicService myMusicService,
                       Runnable discoverAction) {
        this.libraryService = Objects.requireNonNull(libraryService, "libraryService");
        this.historyService = Objects.requireNonNull(historyService, "historyService");
        this.playbackService = Objects.requireNonNull(playbackService, "playbackService");
        this.myMusicService = Objects.requireNonNull(myMusicService, "myMusicService");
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
        myMusicTab.setOnAction(e -> showMyMusic());
        playlistsTab.setOnAction(e -> showPlaylists());
        HBox tabs = new HBox(10, favouritesTab, historyTab, myMusicTab, playlistsTab);
        tabs.setAlignment(Pos.CENTER_LEFT);

        searchField.setPromptText("Search your library (title, artist, mood, language)…");
        searchField.setStyle("-fx-background-color: rgba(255,255,255,0.12); -fx-background-radius: 12;"
                + " -fx-text-fill: #e2e8f0; -fx-prompt-text-fill: #94a3b8; -fx-padding: 8 12 8 12;");
        searchField.textProperty().addListener((obs, o, n) -> applyFilter());

        // Item 6 — filter chips (Language / Occasion / Artist). Rebuilt from the
        // live library on every refresh; a group with fewer than two values is
        // hidden entirely (a one-value chip would filter nothing).
        chipsFlow.setPadding(new Insets(2, 0, 0, 0));
        chipsFlow.setVisible(false);
        chipsFlow.setManaged(false);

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
        configureMyMusicList();
        // Item 7 — Playlists tab panel (store-backed; "Add songs…" offers the
        // live union of catalogue + favourites + history + My Music).
        playlistsPanel = new PlaylistsPanel(playbackService, this::playlistCandidates);

        VBox.setVgrow(favouritesList, Priority.ALWAYS);
        VBox.setVgrow(historyList, Priority.ALWAYS);
        VBox.setVgrow(myMusicList, Priority.ALWAYS);
        favouritesBox.getChildren().add(favouritesList);
        historyBox.getChildren().add(historyList);

        // My Music: honest hint line, import controls, then the list.
        Label myMusicHint = new Label("Your own audio files, kept on this device. Removing a song here"
                + " only removes it from AURA — the file itself is never deleted.");
        myMusicHint.setWrapText(true);
        myMusicHint.setStyle("-fx-text-fill: #cbd5e1; -fx-font-size: 13px;");
        importButton.setOnAction(e -> chooseFolderAndImport());
        importButton.setAccessibleText("Import a folder of music into My Music");
        importProgress.setVisible(false);
        importProgress.setManaged(false);
        importProgress.setPrefSize(22, 22);
        Label dropHint = new Label("…or drag & drop audio files anywhere on this page.");
        dropHint.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 12px;");
        HBox importRow = new HBox(10, importButton, importProgress, dropHint);
        importRow.setAlignment(Pos.CENTER_LEFT);
        myMusicList.setPlaceholder(new Label("No songs yet — import a folder or drag audio files here."));
        myMusicList.getPlaceholder().setStyle("-fx-text-fill: #cbd5e1; -fx-font-size: 13px;");
        myMusicBox.getChildren().addAll(myMusicHint, importRow, myMusicList);

        VBox top = new VBox(8, heading, description, tabs, searchField, chipsFlow, countLabel, statusLabel);
        top.setPadding(new Insets(16, 16, 8, 16));

        VBox center = new VBox(10, favouritesBox, emptyLabel, discoverButton);
        center.setPadding(new Insets(0, 16, 16, 16));
        VBox.setVgrow(favouritesBox, Priority.ALWAYS);
        VBox.setVgrow(historyBox, Priority.ALWAYS);
        VBox.setVgrow(myMusicBox, Priority.ALWAYS);

        setTop(top);
        setCenter(center);
        setPadding(new Insets(4));
        setStyle("-fx-background-color: #120d22;");

        // Drag-and-drop import (files or whole folders) anywhere on the page.
        setOnDragOver(e -> {
            if (e.getDragboard().hasFiles()) e.acceptTransferModes(TransferMode.COPY);
            e.consume();
        });
        setOnDragDropped(e -> {
            List<File> dropped = e.getDragboard().getFiles();
            if (dropped != null && !dropped.isEmpty()) {
                List<Path> paths = new ArrayList<>(dropped.size());
                for (File f : dropped) paths.add(f.toPath());
                e.setDropCompleted(true);
                startImport(paths, "dropped files");
            } else {
                e.setDropCompleted(false);
            }
            e.consume();
        });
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
        showLibraryChrome(true);
        favouritesBox.setVisible(true); favouritesBox.setManaged(true);
        historyBox.setVisible(false); historyBox.setManaged(false);
        myMusicBox.setVisible(false); myMusicBox.setManaged(false);
        playlistsPanel.setVisible(false); playlistsPanel.setManaged(false);
        VBox center = (VBox) getCenter();
        center.getChildren().setAll(favouritesBox, emptyLabel, discoverButton);
        VBox.setVgrow(favouritesBox, Priority.ALWAYS);
        styleTabs(0);
        refresh();
    }

    private void showHistory() {
        showLibraryChrome(true);
        favouritesBox.setVisible(false); favouritesBox.setManaged(false);
        historyBox.setVisible(true); historyBox.setManaged(true);
        myMusicBox.setVisible(false); myMusicBox.setManaged(false);
        playlistsPanel.setVisible(false); playlistsPanel.setManaged(false);
        VBox center = (VBox) getCenter();
        center.getChildren().setAll(historyBox, emptyLabel, discoverButton);
        VBox.setVgrow(historyBox, Priority.ALWAYS);
        styleTabs(1);
        refresh();
    }

    /** Item 6 — the My Music tab carries its own hint/import row; no discover button here. */
    private void showMyMusic() {
        showLibraryChrome(true);
        favouritesBox.setVisible(false); favouritesBox.setManaged(false);
        historyBox.setVisible(false); historyBox.setManaged(false);
        myMusicBox.setVisible(true); myMusicBox.setManaged(true);
        playlistsPanel.setVisible(false); playlistsPanel.setManaged(false);
        VBox center = (VBox) getCenter();
        center.getChildren().setAll(myMusicBox, emptyLabel, discoverButton);
        VBox.setVgrow(myMusicBox, Priority.ALWAYS);
        styleTabs(2);
        refresh();
    }

    /**
     * Item 7 — the Playlists tab manages playlist files, so the library
     * search box and filter chips hide here (they would filter nothing the
     * user can see); they return with the other tabs.
     */
    private void showPlaylists() {
        showLibraryChrome(false);
        favouritesBox.setVisible(false); favouritesBox.setManaged(false);
        historyBox.setVisible(false); historyBox.setManaged(false);
        myMusicBox.setVisible(false); myMusicBox.setManaged(false);
        playlistsPanel.setVisible(true); playlistsPanel.setManaged(true);
        VBox center = (VBox) getCenter();
        center.getChildren().setAll(playlistsPanel, emptyLabel, discoverButton);
        VBox.setVgrow(playlistsPanel, Priority.ALWAYS);
        styleTabs(3);
        refresh();
    }

    /** Show/hide the search box + chips as one unit (see {@link #showPlaylists()}). */
    private void showLibraryChrome(boolean on) {
        libraryChrome = on;
        searchField.setVisible(on);
        searchField.setManaged(on);
        if (on) rebuildChips();
        else {
            chipsFlow.setVisible(false);
            chipsFlow.setManaged(false);
        }
    }

    /** Everything "Add songs…" offers, deduped by id: catalogue ∪ favourites ∪ history ∪ My Music. */
    private List<Song> playlistCandidates() {
        java.util.LinkedHashMap<String, Song> byId = new java.util.LinkedHashMap<>();
        for (Song s : aura.catalog.DemoCatalog.songs()) if (s != null) byId.putIfAbsent(s.getId(), s);
        for (Song s : allFavourites) if (s != null) byId.putIfAbsent(s.getId(), s);
        for (RecentlyPlayedService.Entry e : allHistory) {
            if (e.getSong() != null) byId.putIfAbsent(e.getSong().getId(), e.getSong());
        }
        for (Song s : allImports) if (s != null) byId.putIfAbsent(s.getId(), s);
        return new ArrayList<>(byId.values());
    }

    public void refresh() {
        allFavourites = libraryService.getFavourites();
        allHistory = historyService.getEntries();
        allImports = myMusicService.getSongs();
        if (playlistsPanel != null) playlistsPanel.refresh();
        rebuildChips(); // chip groups follow the live library
        applyFilter(); // re-filters AND updates the count/empty state below
        String warning = joinWarnings(joinWarnings(libraryService.getStorageWarning(), historyService.getStorageWarning()),
                myMusicService.getStorageWarning());
        if (warning != null) showStatus(warning); else clearStatus();
    }

    /**
     * Count line + empty/no-match state for whichever tab is visible. Called
     * from {@link #applyFilter()} so it stays truthful while the user types in
     * search or toggles a filter chip — not only on a full refresh.
     */
    private void updateCountAndEmptyState() {
        boolean showingFavourites = favouritesBox.isVisible();
        boolean showingHistory = historyBox.isVisible();
        if (showingFavourites) {
            countLabel.setText("Favourites (" + allFavourites.size()
                    + (favouritesList.getItems().size() != allFavourites.size()
                    ? ", " + favouritesList.getItems().size() + " shown" : "") + ")");
            boolean empty = allFavourites.isEmpty();
            boolean noMatches = !empty && favouritesList.getItems().isEmpty();
            favouritesList.setVisible(!empty); favouritesList.setManaged(!empty);
            emptyLabel.setText(empty ? "No favourites yet. Discover music to add songs you love."
                    : noMatches ? "No favourites match your search or chips." : "");
            emptyLabel.setVisible(empty || noMatches); emptyLabel.setManaged(empty || noMatches);
            discoverButton.setVisible(empty && discoverAction != null); discoverButton.setManaged(empty && discoverAction != null);
        } else if (showingHistory) {
            countLabel.setText("Recently Played (" + allHistory.size()
                    + (historyList.getItems().size() != allHistory.size()
                    ? ", " + historyList.getItems().size() + " shown" : "") + ")");
            boolean empty = allHistory.isEmpty();
            boolean noMatches = !empty && historyList.getItems().isEmpty();
            historyList.setVisible(!empty); historyList.setManaged(!empty);
            emptyLabel.setText(empty ? "You haven't played any tracks yet. Discover music to get started."
                    : noMatches ? "No history entries match your search or chips." : "");
            emptyLabel.setVisible(empty || noMatches); emptyLabel.setManaged(empty || noMatches);
            discoverButton.setVisible(empty && discoverAction != null); discoverButton.setManaged(empty && discoverAction != null);
        } else if (playlistsPanel != null && playlistsPanel.isVisible()) {
            int playlists = playlistsPanel.count();
            countLabel.setText("Playlists (" + playlists + ")");
            boolean empty = playlists == 0;
            emptyLabel.setText(empty ? "No playlists yet — create one, or import a .m3u / .aura-playlist.json file." : "");
            emptyLabel.setVisible(empty); emptyLabel.setManaged(empty);
            discoverButton.setVisible(false); discoverButton.setManaged(false);
        } else {
            // My Music: the placeholder inside the list carries the empty state.
            countLabel.setText("My Music (" + allImports.size()
                    + (myMusicList.getItems().size() != allImports.size()
                    ? ", " + myMusicList.getItems().size() + " shown" : "") + ")");
            boolean noMatches = !allImports.isEmpty() && myMusicList.getItems().isEmpty();
            emptyLabel.setText(noMatches ? "No imported songs match your search or chips." : "");
            emptyLabel.setVisible(noMatches); emptyLabel.setManaged(noMatches);
            discoverButton.setVisible(false); discoverButton.setManaged(false);
        }
    }

    /** Re-filter all three tabs against the instant search box AND the chip selections. */
    private void applyFilter() {
        String query = searchField.getText();
        favouritesList.getItems().setAll(aura.service.LibraryChips.filter(
                aura.service.SongSearch.filter(allFavourites, query), selLanguages, selOccasions, selArtists));
        List<RecentlyPlayedService.Entry> filtered = new java.util.ArrayList<>();
        for (RecentlyPlayedService.Entry e : allHistory) {
            if (e.getSong() == null) continue;
            if (aura.service.SongSearch.matches(e.getSong(), query)
                    && aura.service.LibraryChips.matches(e.getSong(), selLanguages, selOccasions, selArtists)) {
                filtered.add(e);
            }
        }
        historyList.getItems().setAll(filtered);
        myMusicList.getItems().setAll(aura.service.LibraryChips.filter(
                aura.service.SongSearch.filter(allImports, query), selLanguages, selOccasions, selArtists));
        updateCountAndEmptyState();
    }

    // ------------------------------------------------------------------
    // Item 6 — My Music: folder import + drag-and-drop. The scan, the plan
    // and the JavaFX Media metadata probe all run on a daemon worker thread;
    // only results come back through Platform.runLater. One import at a time,
    // so the "Added N, skipped M" counts always describe a finished run.
    // ------------------------------------------------------------------

    private void configureMyMusicList() {
        myMusicList.setCellFactory(list -> new ListCell<>() {
            private final Label title = new Label();
            private final Label meta = new Label();
            private final Label availability = new Label();
            private final Button play = new Button("Play");
            private final Button remove = new Button("Remove");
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
                    if (!isPlayable(song)) { showStatus("This file is not available right now — it may have been moved or deleted."); return; }
                    clearStatus();
                    playbackService.playQueue(List.copyOf(myMusicList.getItems()), Math.max(0, getIndex()));
                });
                remove.setOnAction(e -> {
                    Song song = getItem();
                    if (song == null) return;
                    boolean removed = myMusicService.remove(song.getId());
                    if (removed) { showStatus("Removed from My Music — the file itself stays on your device."); refresh(); }
                    else { showStatus(messageOrDefault(myMusicService.getStorageWarning(), "Could not remove the song. Please try again.")); refresh(); }
                });
            }
            @Override protected void updateItem(Song song, boolean empty) {
                super.updateItem(song, empty);
                if (empty || song == null) { setGraphic(null); return; }
                title.setText(displayTitle(song));
                meta.setText(metaLine(song) + durationSuffix(song));
                boolean fileThere = hasLocalCachedFile(song);
                if (!fileThere) {
                    availability.setText("File missing (moved or deleted from this device)");
                    availability.setVisible(true); availability.setManaged(true);
                } else {
                    availability.setVisible(false); availability.setManaged(false);
                }
                play.setDisable(!fileThere);
                setGraphic(row);
            }
        });
    }

    /** "  •  3:42" when the duration is known; nothing when it is not (never guessed). */
    private static String durationSuffix(Song s) {
        long ms = s.getDurationMillis();
        if (ms <= 0) return "";
        long totalSeconds = ms / 1000;
        return "  •  " + (totalSeconds / 60) + ":" + String.format("%02d", totalSeconds % 60);
    }

    /** Rebuild the Language / Occasion / Artist chip groups from the live library union. */
    private void rebuildChips() {
        if (!libraryChrome) { // hidden on the Playlists tab (see showLibraryChrome)
            chipsFlow.setVisible(false);
            chipsFlow.setManaged(false);
            return;
        }
        List<Song> union = new ArrayList<>(allFavourites);
        for (RecentlyPlayedService.Entry e : allHistory) {
            if (e.getSong() != null) union.add(e.getSong());
        }
        union.addAll(allImports);
        chipsFlow.getChildren().clear();
        boolean any = false;
        any |= chipGroup("Language", aura.service.LibraryChips.distinctValues(union, Song::getLanguage), selLanguages);
        any |= chipGroup("Occasion", aura.service.LibraryChips.distinctValues(union, Song::getOccasion), selOccasions);
        any |= chipGroup("Artist", aura.service.LibraryChips.distinctValues(union, Song::getArtist), selArtists);
        chipsFlow.setVisible(any);
        chipsFlow.setManaged(any);
    }

    /**
     * One chip group. A selection whose value disappeared from the library is
     * dropped, and a group with fewer than two values is hidden (and its
     * selection cleared) — a chip that cannot change the list is not shown.
     */
    private boolean chipGroup(String label, List<String> values, Set<String> selected) {
        selected.retainAll(values);
        if (values.size() < 2) {
            selected.clear();
            return false;
        }
        Label caption = new Label(label + ":");
        caption.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 12px;");
        chipsFlow.getChildren().add(caption);
        for (String value : values) {
            ToggleButton chip = new ToggleButton(value);
            chip.setSelected(selected.contains(value));
            styleChip(chip);
            chip.setAccessibleText(label + " filter " + value);
            chip.setOnAction(e -> {
                if (chip.isSelected()) selected.add(value); else selected.remove(value);
                styleChip(chip);
                applyFilter();
            });
            chipsFlow.getChildren().add(chip);
        }
        return true;
    }

    private static void styleChip(ToggleButton chip) {
        String base = "-fx-background-radius: 14; -fx-border-radius: 14; -fx-border-color: transparent;"
                + " -fx-padding: 4 12 4 12;";
        chip.setStyle(chip.isSelected()
                ? "-fx-background-color: #a78bfa; -fx-text-fill: #120d22; -fx-font-weight: bold; " + base
                : "-fx-background-color: rgba(255,255,255,0.12); -fx-text-fill: #e2e8f0; " + base);
    }

    private void chooseFolderAndImport() {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("Choose a folder of music to add to My Music");
        javafx.stage.Window owner = getScene() == null ? null : getScene().getWindow();
        File dir = owner == null ? null : chooser.showDialog(owner);
        if (dir != null) startImport(List.of(dir.toPath()), "folder “" + dir.getName() + "”");
    }

    /** Demo/screenshot entry point (launch flag): runs the very same pipeline as the button. */
    public void importFromFlag(List<Path> paths) {
        if (paths == null || paths.isEmpty()) return;
        showMyMusic();
        startImport(paths, "chosen files");
    }

    private void startImport(List<Path> roots, String source) {
        if (importing) {
            showStatus("An import is already running — one at a time, so the counts stay honest.");
            return;
        }
        importing = true;
        importButton.setDisable(true);
        importProgress.setProgress(0);
        importProgress.setVisible(true);
        importProgress.setManaged(true);
        showStatus("Scanning " + source + "…");
        Thread worker = new Thread(() -> {
            List<Path> files = aura.service.MyMusicImport.collectFiles(roots);
            List<aura.service.MyMusicImport.Decision> decisions =
                    aura.service.MyMusicImport.plan(files, myMusicService.getIds());
            int total = 0;
            for (aura.service.MyMusicImport.Decision d : decisions) if (d.ok()) total++;
            List<Song> built = new ArrayList<>();
            int probeFailures = 0;
            int done = 0;
            for (aura.service.MyMusicImport.Decision d : decisions) {
                if (!d.ok()) continue;
                done++;
                try {
                    built.add(probeSong(d));
                } catch (RuntimeException ex) {
                    probeFailures++; // friendly skip: unreadable/unsupported audio
                }
                final int progressDone = done;
                final int totalCount = total;
                Platform.runLater(() -> importProgress.setProgress(totalCount == 0 ? 1 : progressDone / (double) totalCount));
            }
            final List<Song> result = List.copyOf(built);
            final int failures = probeFailures;
            Platform.runLater(() -> finishImport(result, decisions, failures, source));
        }, "aura-import");
        worker.setDaemon(true);
        worker.start();
    }

    /**
     * Probe one planned file with JavaFX Media (title/artist/album/duration),
     * falling back to the file name when the file carries no readable tags —
     * unknown fields stay null/0, they are never guessed.
     *
     * <p>Runs on the worker thread: a plain {@code Media} object never loads
     * (proven — duration stays UNKNOWN even with the toolkit up), so a
     * {@code MediaPlayer} drives the load through its ready/error events, and
     * both were verified to fire when the player is created off the FX thread.
     * A timeout or an error counts as an honest skip, never as a fake title.
     */
    private static Song probeSong(aura.service.MyMusicImport.Decision d) {
        Path file = d.file();
        javafx.scene.media.Media media = new javafx.scene.media.Media(file.toUri().toString());
        java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
        double[] millis = { -1 };
        boolean[] failed = { false };
        javafx.scene.media.MediaPlayer player = new javafx.scene.media.MediaPlayer(media);
        player.setOnReady(() -> {
            javafx.util.Duration dur = media.getDuration();
            if (dur != null && !dur.equals(javafx.util.Duration.UNKNOWN)
                    && !dur.equals(javafx.util.Duration.INDEFINITE)) {
                millis[0] = dur.toMillis();
            }
            try { player.dispose(); } catch (RuntimeException ignored) { }
            latch.countDown();
        });
        player.setOnError(() -> {
            failed[0] = true;
            try { player.dispose(); } catch (RuntimeException ignored) { }
            latch.countDown();
        });
        boolean finished;
        try {
            finished = latch.await(6, java.util.concurrent.TimeUnit.SECONDS);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            finished = false;
        }
        if (!finished) {
            try { player.dispose(); } catch (RuntimeException ignored) { }
            throw new IllegalStateException("probe timed out for " + file.getFileName());
        }
        if (failed[0]) throw new IllegalStateException("could not read as audio: " + file.getFileName());

        java.util.Map<String, Object> md = media.getMetadata();
        String fileName = file.getFileName() == null ? "" : file.getFileName().toString();
        String title = firstOf(md, "title");
        if (title == null) title = aura.service.MyMusicImport.titleFromFileName(fileName);
        String artist = firstOf(md, "artist", "author");
        String album = firstOf(md, "album");
        long millisTotal = millis[0] < 0 ? 0 : Math.round(millis[0]);
        return Song.builder(d.id(), title)
                .artist(artist).albumOrCollection(album)
                // The user's own file: language/occasion/genre/mood are unknown
                // and never guessed, and there is nothing to download.
                .localCachePath(file.toString())
                .sourceFileName(fileName)
                .downloadPermitted(false)
                .durationMillis(Math.max(0, millisTotal))
                .cacheStatus(CacheStatus.CACHED)
                .build();
    }

    private static String firstOf(java.util.Map<String, Object> md, String... keys) {
        if (md == null) return null;
        for (String wanted : keys) {
            for (java.util.Map.Entry<String, Object> e : md.entrySet()) {
                if (e.getKey() != null && e.getKey().equalsIgnoreCase(wanted) && e.getValue() != null) {
                    String s = String.valueOf(e.getValue()).trim();
                    if (!s.isEmpty()) return s;
                }
            }
        }
        return null;
    }

    private void finishImport(List<Song> built, List<aura.service.MyMusicImport.Decision> decisions,
                              int probeFailures, String source) {
        importing = false;
        importButton.setDisable(false);
        importProgress.setVisible(false);
        importProgress.setManaged(false);
        if (!built.isEmpty()) {
            boolean saved = myMusicService.add(built);
            if (!saved) {
                refresh();
                showStatus(messageOrDefault(myMusicService.getStorageWarning(),
                        "Imported songs could not be saved, so nothing was added."));
                return;
            }
        }
        showMyMusic(); // land on the tab that now holds the results (refreshes too)
        showStatus(aura.service.MyMusicImport.summary(built.size(), decisions, probeFailures) + " from " + source + ".");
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
    /** Active tab styling: 0 = Favourites, 1 = History, 2 = My Music, 3 = Playlists. */
    private void styleTabs(int active) {
        favouritesTab.setStyle(active == 0 ? ACTIVE_TAB : INACTIVE_TAB);
        historyTab.setStyle(active == 1 ? ACTIVE_TAB : INACTIVE_TAB);
        myMusicTab.setStyle(active == 2 ? ACTIVE_TAB : INACTIVE_TAB);
        playlistsTab.setStyle(active == 3 ? ACTIVE_TAB : INACTIVE_TAB);
    }

    private static final String ACTIVE_TAB = "-fx-font-weight: bold; -fx-underline: true;";
    private static final String INACTIVE_TAB = "-fx-font-weight: normal;";
    private void showStatus(String msg) { statusLabel.setText(msg == null ? "" : msg); statusLabel.setVisible(msg != null && !msg.isBlank()); statusLabel.setManaged(msg != null && !msg.isBlank()); }
    private void clearStatus() { showStatus(null); }
    private static String joinWarnings(String a, String b) {
        if (a != null && !a.isBlank() && b != null && !b.isBlank()) return a + " " + b;
        if (a != null && !a.isBlank()) return a; if (b != null && !b.isBlank()) return b; return null;
    }
    private static String messageOrDefault(String msg, String fallback) { return (msg == null || msg.isBlank()) ? fallback : msg; }
}

