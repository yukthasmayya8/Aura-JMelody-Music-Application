package aura.ui;

import aura.activity.GalleryStore;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.paint.Color;

import java.awt.Desktop;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/**
 * My Artwork — thumbnails of every PNG saved by Sketch Studio from
 * {@code data/gallery/}. Images load in the background (JavaFX Image
 * background loading); Open uses the OS viewer, Delete removes the file
 * through the gallery store's traversal-safe API.
 */
public class GalleryView extends VBox {

    private final GalleryStore store;
    private final FlowPane grid = new FlowPane(16, 16);
    private final Label status = new Label("");
    private final Label emptyLabel = new Label(
            "No artwork yet. Open Play & Do → Sketch Studio, draw something you like, then press “Save PNG”.");

    public GalleryView(GalleryStore store) {
        this.store = store;
        build();
        refresh();
    }

    private void build() {
        Label title = new Label("My Artwork");
        title.setFont(Font.font("Segoe UI", FontWeight.EXTRA_BOLD, 26));
        title.setTextFill(Color.WHITE);

        Label sub = new Label("Sketches you saved from Sketch Studio live in data/gallery/ on this device.");
        sub.setFont(Font.font("Segoe UI", 13));
        sub.setTextFill(Color.web("#94a3b8"));
        sub.setWrapText(true);

        Button refreshBtn = new Button("↻ Refresh");
        refreshBtn.setFont(Font.font("Segoe UI", FontWeight.BOLD, 13));
        refreshBtn.setStyle("-fx-background-color: rgba(255,255,255,0.12); -fx-text-fill: #e2e8f0;"
                + " -fx-background-radius: 12; -fx-padding: 8 14 8 14; -fx-cursor: hand;");
        refreshBtn.setOnAction(e -> refresh());
        HBox header = new HBox(title, refreshBtn);
        header.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(title, javafx.scene.layout.Priority.ALWAYS);

        status.setFont(Font.font("Segoe UI", 12));
        status.setTextFill(Color.web("#fbbf24"));
        status.setWrapText(true);

        emptyLabel.setFont(Font.font("Segoe UI", 13));
        emptyLabel.setTextFill(Color.web("#94a3b8"));
        emptyLabel.setWrapText(true);
        emptyLabel.setMaxWidth(560);

        grid.setPrefWrapLength(760);
        grid.setMaxWidth(820);
        grid.setAlignment(Pos.CENTER_LEFT);

        getChildren().addAll(header, sub, status, emptyLabel, grid);
        setSpacing(12);
        setPadding(new Insets(24, 28, 18, 28));
        setMaxWidth(860);
        setAlignment(Pos.TOP_LEFT);
    }

    /** Re-scan the gallery directory and rebuild the thumbnail grid. */
    public void refresh() {
        List<Path> files = store.list();
        grid.getChildren().clear();
        status.setText(store.getDir() != null && !files.isEmpty() ? "" : "");
        emptyLabel.setVisible(files.isEmpty());
        emptyLabel.setManaged(files.isEmpty());
        for (Path file : files) {
            grid.getChildren().add(card(file));
        }
    }

    private VBox card(Path file) {
        ImageView thumb = new ImageView();
        thumb.setFitWidth(150);
        thumb.setFitHeight(112);
        thumb.setPreserveRatio(true);
        thumb.setSmooth(true);
        try {
            // Background loading keeps the FX thread free for larger galleries.
            Image img = new Image(file.toUri().toString(), true);
            img.progressProperty().addListener((obs, o, n) -> {
                if (n.doubleValue() >= 1.0 && !img.isError() && img.getWidth() > 0) {
                    thumb.setImage(img);
                }
            });
            if (img.isBackgroundLoading() && img.getProgress() >= 1.0 && !img.isError()) {
                thumb.setImage(img);
            }
        } catch (RuntimeException e) {
            // Broken file: keep the placeholder frame below.
        }

        String name = file.getFileName().toString();
        Label nameLabel = new Label(name.length() > 26 ? name.substring(0, 23) + "…" : name);
        nameLabel.setFont(Font.font("Segoe UI", 11));
        nameLabel.setTextFill(Color.web("#cbd5e1"));

        Button open = new Button("Open");
        Button delete = new Button("Delete");
        for (Button b : new Button[]{open, delete}) {
            b.setFont(Font.font("Segoe UI", FontWeight.BOLD, 11));
            b.setStyle("-fx-background-color: rgba(255,255,255,0.12); -fx-text-fill: #e2e8f0;"
                    + " -fx-background-radius: 8; -fx-padding: 4 10 4 10; -fx-cursor: hand;");
        }
        open.setOnAction(e -> {
            try {
                if (Desktop.isDesktopSupported()) {
                    Desktop.getDesktop().open(file.toFile());
                } else {
                    status.setText("Opening files is not supported on this system: " + name);
                }
            } catch (IOException | RuntimeException ex) {
                status.setText("Could not open " + name + ": " + ex.getMessage());
            }
        });
        delete.setOnAction(e -> {
            if (store.delete(file)) {
                status.setText("Deleted " + name);
                refresh();
            } else {
                status.setText("Could not delete " + name);
            }
        });
        HBox actions = new HBox(6, open, delete);
        actions.setAlignment(Pos.CENTER_LEFT);

        VBox card = new VBox(6, thumb, nameLabel, actions);
        card.setPadding(new Insets(10));
        card.setAlignment(Pos.CENTER_LEFT);
        card.setStyle("-fx-background-color: rgba(255,255,255,0.07); -fx-background-radius: 14;"
                + " -fx-border-color: rgba(255,255,255,0.15); -fx-border-radius: 14; -fx-border-width: 1;");
        return card;
    }
}
