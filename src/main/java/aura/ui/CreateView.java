package aura.ui;

import aura.activity.StudioView;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;

/**
 * Create page (Item 2): Sketch Studio, Draw Along and My Artwork — the
 * creation half of the old Play & Do page, split out when the navigation
 * restructured (the games moved to Relax › Unwind).
 *
 * <p>Section chips show one activity at a time; switching away from Draw
 * Along stops its pace timer ({@link #stopTimers()} is also called whenever
 * the page is left or the window closes).
 */
public class CreateView extends VBox {

    private static final String[] KEYS = {"sketch", "along", "artwork"};

    private final StudioView studio;
    private final GalleryView gallery;
    private String section = "sketch";

    private final Button chipSketch = chip("Sketch Studio", "sketch");
    private final Button chipAlong = chip("Draw Along", "along");
    private final Button chipArtwork = chip("My Artwork", "artwork");
    private final VBox content = new VBox(4);

    public CreateView(StudioView studio, GalleryView gallery) {
        this.studio = studio;
        this.gallery = gallery;
        build();
        showSection("sketch");
    }

    private void build() {
        Label title = new Label("Create");
        title.setFont(Font.font("Segoe UI", FontWeight.EXTRA_BOLD, 26));
        title.setTextFill(Color.WHITE);

        Label intro = new Label("Draw with the music: free sketch with undo/redo and a mood palette, "
                + "trace guides at the tempo of your song, then keep everything in My Artwork. "
                + "Saved sketches stay on this device under data/gallery/.");
        intro.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 13));
        intro.setTextFill(Color.web("#6ee7b7"));
        intro.setWrapText(true);
        intro.setMaxWidth(820);

        HBox chips = new HBox(8, chipSketch, chipAlong, chipArtwork);
        chips.setAlignment(Pos.CENTER_LEFT);

        content.getChildren().setAll(studio, gallery);
        content.setMaxWidth(880);

        getChildren().addAll(title, intro, chips, content);
        setSpacing(12);
        setPadding(new Insets(20, 26, 22, 26));
        setMaxWidth(940);
        setAlignment(Pos.TOP_CENTER);
    }

    private Button chip(String text, String key) {
        Button b = new Button(text);
        b.setOnAction(e -> showSection(key));
        styleChip(b, false);
        return b;
    }

    private void styleChip(Button b, boolean selected) {
        b.setFont(Font.font("Segoe UI", FontWeight.BOLD, 13));
        b.setStyle("-fx-background-radius: 14; -fx-padding: 8 15 8 15; -fx-cursor: hand;"
                + " -fx-background-color: " + (selected ? "#a78bfa" : "rgba(255,255,255,0.12)") + ";"
                + " -fx-text-fill: " + (selected ? "#120d22" : "#e2e8f0") + ";");
    }

    /**
     * Show one section (chips, {@code --section=} flag). Leaving Draw Along
     * stops its pace timer; My Artwork refreshes so new saves appear.
     */
    public void showSection(String key) {
        String k = key == null ? "" : key.toLowerCase(java.util.Locale.ROOT).strip();
        if (!java.util.List.of(KEYS).contains(k)) k = "sketch";
        if ("along".equals(section) && !"along".equals(k)) studio.stopActivities();
        section = k;
        boolean studioSection = "sketch".equals(k) || "along".equals(k);
        studio.setVisible(studioSection);
        studio.setManaged(studioSection);
        gallery.setVisible(!studioSection);
        gallery.setManaged(!studioSection);
        if ("sketch".equals(k)) studio.showSketch();
        else if ("along".equals(k)) studio.showDrawAlong();
        else gallery.refresh();
        styleChip(chipSketch, "sketch".equals(k));
        styleChip(chipAlong, "along".equals(k));
        styleChip(chipArtwork, "artwork".equals(k));
    }

    /** Called every time the page is shown. */
    public void refresh() {
        showSection(section); // keeps timers honest and artwork fresh
    }

    /** Leaving the Create page or closing the window: no timer outlives it. */
    public void stopTimers() {
        studio.stopActivities();
    }
}

