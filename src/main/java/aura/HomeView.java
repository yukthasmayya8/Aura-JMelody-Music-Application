package musicplayer.ui.home;

import musicplayer.model.Song;
import musicplayer.service.CatalogueService;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.util.List;
import java.util.function.Consumer;

/**
 * Member 1 – Home / Discover screen. Not an Application: the shell inserts getRoot()
 * into its main content region. Play goes through the shared PlaybackService via onPlay.
 */
public class HomeView {
    private final BorderPane root = new BorderPane();
    private final TextField searchField = new TextField();
    private final Button searchBtn = new Button("Search");
    private final Button clearBtn = new Button("Clear");
    private final Label validation = new Label();
    private final Label context = new Label();
    private final VBox results = new VBox(8);
    private final StackPane resultsArea = new StackPane();

    private final CatalogueService catalogue;
    private final Consumer<Song> onPlay;
    private final Consumer<Song> onFavourite;
    private int requestId = 0;        // guards against stale responses
    private String lastQuery = "";

    /** e.g. new HomeView(catalogue, playbackService::play, favouritesService::toggle) */
    public HomeView(CatalogueService catalogue, Consumer<Song> onPlay, Consumer<Song> onFavourite) {
        this.catalogue = catalogue;
        this.onPlay = onPlay;
        this.onFavourite = onFavourite;
        build();
        showMessage("Search the catalogue by song, artist or keyword.", false);
    }

    public Region getRoot() { return root; }

    private void build() {
        Label heading = new Label("Discover Music");
        heading.setStyle("-fx-font-size: 24px; -fx-font-weight: bold;");
        Label subtitle = new Label("Search the Internet Archive catalogue for music");
        subtitle.setStyle("-fx-text-fill: gray;");

        searchField.setPromptText("Search by song, artist or keyword…");
        HBox.setHgrow(searchField, Priority.ALWAYS);
        searchField.setOnAction(e -> runSearch());   // Enter = same as Search button
        searchBtn.setOnAction(e -> runSearch());
        searchBtn.setStyle("-fx-font-weight: bold;");
        clearBtn.setOnAction(e -> { searchField.clear(); validation.setText(""); });

        HBox searchRow = new HBox(8, searchField, searchBtn, clearBtn);
        validation.setStyle("-fx-text-fill: #c0392b; -fx-font-size: 11px;");
        context.setStyle("-fx-font-size: 12px;");

        VBox top = new VBox(6, heading, subtitle, searchRow, validation, context);
        top.setPadding(new Insets(16, 16, 8, 16));

        ScrollPane scroll = new ScrollPane(results);
        scroll.setFitToWidth(true);
        results.setPadding(new Insets(8, 16, 16, 16));
        resultsArea.getChildren().add(scroll);

        root.setTop(top);
        root.setCenter(resultsArea);
    }

    private void runSearch() {
        String query = searchField.getText() == null ? "" : searchField.getText().trim();
        if (query.isEmpty()) {
            validation.setText("Please enter a song, artist or keyword.");
            return;
        }
        validation.setText("");
        lastQuery = query;
        int myId = ++requestId;
        setBusy(true);
        context.setText("");
        showLoading();

        catalogue.search(query, 1).whenComplete((songs, err) -> Platform.runLater(() -> {
            if (myId != requestId) return;        // a newer search has started – ignore
            setBusy(false);
            if (err != null) {
                showError("Couldn't reach the music catalogue. Check your connection and try again.");
            } else if (songs.isEmpty()) {
                context.setText("Results for: “" + query + "”  •  0 results");
                showMessage("No matching tracks found. Try different keywords.", false);
            } else {
                context.setText("Results for: “" + query + "”  •  " + songs.size() + " results");
                showResults(songs, myId);
            }
        }));
    }

    private void showResults(List<Song> songs, int myId) {
        results.getChildren().clear();
        for (Song song : songs) {
            SongCard card = new SongCard(song, onPlay, onFavourite);
            results.getChildren().add(card);
            // Evidence-based availability: check each item's real files in the background
            catalogue.resolveAudio(song).thenRun(() -> Platform.runLater(() -> {
                if (myId == requestId) card.refreshStatus();
            }));
        }
    }

    private void showLoading() {
        results.getChildren().setAll(new HBox(8, new ProgressIndicator(), new Label("Searching…")));
    }

    private void showMessage(String msg, boolean isError) {
        Label l = new Label(msg);
        l.setWrapText(true);
        if (isError) l.setStyle("-fx-text-fill: #c0392b;");
        results.getChildren().setAll(l);
    }

    private void showError(String msg) {
        Button retry = new Button("Retry");
        retry.setOnAction(e -> { searchField.setText(lastQuery); runSearch(); });
        Label l = new Label(msg);
        l.setStyle("-fx-text-fill: #c0392b;");
        results.getChildren().setAll(new VBox(8, l, retry));
    }

    private void setBusy(boolean busy) {
        searchBtn.setDisable(busy);
        searchField.setDisable(busy);
    }
}
