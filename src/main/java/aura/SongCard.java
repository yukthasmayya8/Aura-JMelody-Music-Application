package musicplayer.ui.home;

import musicplayer.model.Song;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;

import java.util.function.Consumer;

/** One search result row: title, artist, collection, availability, Play and ♡. */
public class SongCard extends HBox {
    private final Song song;
    private final Label status = new Label();
    private final Button playBtn = new Button("Play");
    private final Button favBtn = new Button("♡");

    public SongCard(Song song, Consumer<Song> onPlay, Consumer<Song> onFavourite) {
        this.song = song;
        setSpacing(12);
        setPadding(new Insets(10));
        setAlignment(Pos.CENTER_LEFT);
        setStyle("-fx-background-color: -fx-control-inner-background; -fx-background-radius: 8;"
                + "-fx-border-color: #d0d0d0; -fx-border-radius: 8;");

        // Neutral artwork placeholder (no unreliable thumbnails)
        StackPane art = new StackPane(new Label("♪"));
        art.setMinSize(48, 48);
        art.setBackground(new Background(new BackgroundFill(Color.web("#e0e0e0"), new CornerRadii(6), null)));

        Label title = new Label(song.getTitle());
        title.setStyle("-fx-font-size: 15px; -fx-font-weight: bold;");
        Label artist = new Label(song.getArtist());
        VBox text = new VBox(2, title, artist);
        if (song.getCollection() != null) {
            Label coll = new Label(song.getCollection());
            coll.setStyle("-fx-text-fill: gray; -fx-font-size: 11px;");
            text.getChildren().add(coll);
        }
        status.setStyle("-fx-font-size: 11px;");
        text.getChildren().add(status);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        playBtn.setDefaultButton(false);
        playBtn.setTooltip(new Tooltip("Play this track"));
        playBtn.setOnAction(e -> onPlay.accept(song));
        favBtn.setTooltip(new Tooltip("Add to favourites"));
        favBtn.setOnAction(e -> onFavourite.accept(song));

        getChildren().addAll(art, text, spacer, playBtn, favBtn);
        refreshStatus();
    }

    /** Call on the FX thread after availability changes. */
    public void refreshStatus() {
        switch (song.getAvailability()) {
            case CHECKING -> { status.setText("Checking availability…"); playBtn.setDisable(true); }
            case AVAILABLE_TO_CACHE -> { status.setText("Available to cache"); playBtn.setDisable(false); }
            case CACHED -> { status.setText("Cached"); playBtn.setDisable(false); }
            case UNAVAILABLE -> { status.setText("Unavailable – no playable audio file"); playBtn.setDisable(true); }
        }
    }

    public void setFavourite(boolean fav) { favBtn.setText(fav ? "♥" : "♡"); }
    public Song getSong() { return song; }
}
