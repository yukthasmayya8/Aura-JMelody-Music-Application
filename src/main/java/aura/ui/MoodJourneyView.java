package aura.ui;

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
import aura.model.Song;
import aura.service.PlaybackService;

/**
 * Mood Journey: builds a short queue that moves gradually from a start mood
 * to a target mood, with a one-line reason per song. Uses only the built-in
 * offline demo catalogue; playback uses the one shared PlaybackService.
 */
public class MoodJourneyView extends VBox {

    public record JourneyItem(Song song, String reason) {}

    static final List<String> MOOD_PATH = List.of("Calm", "Classical", "Focus", "Happy", "Energetic");

    private final List<Song> catalogue;
    private final PlaybackService service;
    private final PlayerView playerView;
    private final Runnable showPlayer;
    private final ComboBox<String> startBox = new ComboBox<>();
    private final ComboBox<String> targetBox = new ComboBox<>();
    private final ListView<JourneyItem> listView = new ListView<>();
    private final Button generateButton = new Button("Generate Journey");
    private final Button playButton = new Button("Play Journey");
    private final HBox stepRow = new HBox(6);
    private final Label stepCaption = new Label("");
    private List<JourneyItem> journey = List.of();

    public MoodJourneyView(List<Song> catalogue, PlaybackService service, PlayerView playerView, Runnable showPlayer) {
        this.catalogue = catalogue;
        this.service = service;
        this.playerView = playerView;
        this.showPlayer = showPlayer;

        startBox.getItems().addAll(MOOD_PATH);
        startBox.setValue("Calm");
        targetBox.getItems().addAll(MOOD_PATH);
        targetBox.setValue("Energetic");
        String comboStyle = "-fx-background-color: rgba(255,255,255,0.12); -fx-background-radius: 10;"
                + "-fx-text-fill: #e2e8f0; -fx-padding: 6 10 6 10;";
        startBox.setStyle(comboStyle);
        targetBox.setStyle(comboStyle);
        startBox.setButtonCell(new ListCell<>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item);
                setTextFill(Color.web("#e2e8f0"));
            }
        });
        targetBox.setButtonCell(new ListCell<>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item);
                setTextFill(Color.web("#e2e8f0"));
            }
        });

        String btnStyle = "-fx-font-weight: bold; -fx-background-radius: 14; -fx-padding: 10 18 10 18;"
                + "-fx-background-color: rgba(255,255,255,0.12); -fx-text-fill: #e2e8f0; -fx-cursor: hand;";
        generateButton.setStyle(btnStyle);
        playButton.setStyle("-fx-font-weight: bold; -fx-background-radius: 14; -fx-padding: 10 18 10 18;"
                + "-fx-background-color: #a78bfa; -fx-text-fill: #120d22; -fx-cursor: hand;");
        playButton.setDisable(true);
        generateButton.setOnAction(e -> generate());
        playButton.setOnAction(e -> playFrom(0));

        listView.setCellFactory(lv -> new ListCell<>() {
            @Override protected void updateItem(JourneyItem item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : "♪ " + item.song() + "  ·  " + item.reason());
                setTextFill(Color.web(isSelected() ? "#120d22" : "#e2e8f0"));
            }
        });
        listView.setFixedCellSize(36);
        listView.setPrefHeight(258);
        listView.setStyle("-fx-background-color: rgba(255,255,255,0.08); -fx-background-radius: 12;"
                + "-fx-control-inner-background: #0f172a;");
        listView.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2 && listView.getSelectionModel().getSelectedIndex() >= 0) {
                playFrom(listView.getSelectionModel().getSelectedIndex());
            }
        });

        Label title = new Label("Mood Journey");        title.setFont(Font.font("Segoe UI", FontWeight.EXTRA_BOLD, 26));
        title.setTextFill(Color.WHITE);
        Label subtitle = new Label("Pick a start and target mood — AURA builds a short queue that moves between them.");
        subtitle.setFont(Font.font("Segoe UI", 13));
        subtitle.setTextFill(Color.web("#94a3b8"));
        subtitle.setWrapText(true);
        Label fromLabel = new Label("From");
        fromLabel.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 13));
        fromLabel.setTextFill(Color.web("#e2e8f0"));
        Label toLabel = new Label("To");
        toLabel.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 13));
        toLabel.setTextFill(Color.web("#e2e8f0"));
        HBox pickRow = new HBox(10, fromLabel, startBox, toLabel, targetBox);
        pickRow.setAlignment(Pos.CENTER_LEFT);
        HBox buttonRow = new HBox(10, generateButton, playButton);
        buttonRow.setAlignment(Pos.CENTER_LEFT);

        // Step indicator (Phase 4): one chip per step, the live one lit up.
        stepCaption.setFont(Font.font("Segoe UI", 12.5));
        stepCaption.setTextFill(Color.web("#94a3b8"));
        stepCaption.setAlignment(Pos.CENTER_LEFT);
        stepRow.setAlignment(Pos.CENTER_LEFT);
        stepRow.setVisible(false);
        stepRow.setManaged(false);
        stepCaption.setVisible(false);
        stepCaption.setManaged(false);
        service.currentSongProperty().addListener((obs, o, n) -> updateSteps());

        getChildren().addAll(title, subtitle, pickRow, buttonRow, stepRow, stepCaption, listView);
        setSpacing(14);
        setPadding(new Insets(26, 30, 20, 30));
        setMaxWidth(800);
        setAlignment(Pos.TOP_CENTER);
    }

    private void generate() {
        journey = buildJourney(catalogue, startBox.getValue(), targetBox.getValue(), 6);
        listView.getItems().setAll(journey);
        playButton.setDisable(journey.isEmpty());
        if (!journey.isEmpty()) listView.getSelectionModel().select(0);
        updateSteps();
    }

    /**
     * Runs Generate from outside the window (the {@code --journey-demo} launch
     * flag) so screenshots and the demo script can show the step indicator
     * without synthetic data — the journey is built exactly like a click.
     */
    public void generateJourney() {
        generate();
    }

    /** Rebuild the step chips and caption from the song that is actually playing. */
    private void updateSteps() {
        boolean hasJourney = !journey.isEmpty();
        stepRow.setVisible(hasJourney);
        stepRow.setManaged(hasJourney);
        stepCaption.setVisible(hasJourney);
        stepCaption.setManaged(hasJourney);
        if (!hasJourney) return;

        Song current = service.getCurrentSong();
        int idx = -1;
        if (current != null && current.getId() != null) {
            for (int i = 0; i < journey.size(); i++) {
                if (current.getId().equals(journey.get(i).song().getId())) { idx = i; break; }
            }
        }

        stepRow.getChildren().clear();
        for (int i = 0; i < journey.size(); i++) {
            if (i > 0) {
                Label sep = new Label("—");
                sep.setFont(Font.font("Segoe UI", 12));
                sep.setTextFill(Color.web("#475569"));
                stepRow.getChildren().add(sep);
            }
            boolean active = i == idx;
            boolean passed = idx >= 0 && i < idx;
            Label chip = new Label(String.valueOf(i + 1));
            chip.setFont(Font.font("Segoe UI", FontWeight.BOLD, 12));
            chip.setAlignment(Pos.CENTER);
            chip.setPrefWidth(28);
            chip.setPrefHeight(26);
            chip.setStyle("-fx-background-radius: 14;"
                    + "-fx-background-color: " + (active ? "#a78bfa" : passed ? "rgba(34,211,238,0.35)" : "rgba(255,255,255,0.10)") + ";"
                    + "-fx-text-fill: " + (active ? "#120d22" : "#e2e8f0") + ";");
            stepRow.getChildren().add(chip);
        }

        String range = startBox.getValue() + " → " + targetBox.getValue();
        stepCaption.setText(idx >= 0
                ? "Step " + (idx + 1) + " of " + journey.size() + " · " + range
                : service.getCurrentSong() == null
                        ? "Journey ready — press Play to start at step 1 of " + journey.size() + " · " + range
                        : "Listening outside the journey · " + range);
        if (idx >= 0) listView.getSelectionModel().select(idx);
    }

    private void playFrom(int index) {
        if (journey.isEmpty()) return;
        List<Song> songs = journey.stream().map(JourneyItem::song).toList();
        playerView.setQueue(songs);
        service.playQueue(songs, Math.max(0, Math.min(index, songs.size() - 1)));
        showPlayer.run();
    }

    /** Pure journey builder (unit-tested): interpolates moods along MOOD_PATH. */
    public static List<JourneyItem> buildJourney(List<Song> catalogue, String startMood, String targetMood, int count) {
        if (catalogue == null || catalogue.isEmpty() || count < 1) return List.of();
        int s = moodIndex(startMood);
        int t = moodIndex(targetMood);
        if (s < 0) s = 0;
        if (t < 0) t = MOOD_PATH.size() - 1;
        String startName = MOOD_PATH.get(s);
        String targetName = MOOD_PATH.get(t);
        java.util.Map<String, Integer> variant = new java.util.HashMap<>();
        List<JourneyItem> out = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            double pos = count == 1 ? s : s + (t - s) * (double) i / (count - 1);
            String mood = MOOD_PATH.get((int) Math.round(pos));
            List<Song> pool = catalogue.stream()
                    .filter(song -> mood.equalsIgnoreCase(song.getThemeKey()))
                    .toList();
            if (pool.isEmpty()) pool = catalogue;
            int v = variant.merge(mood, 1, Integer::sum) - 1;
            Song song = pool.get(v % pool.size());
            String reason;
            if (s == t) {
                reason = "Staying with " + mood + " — steady energy throughout";
            } else {
                reason = "Step " + (i + 1) + " of " + count + " · " + startName + " → " + targetName
                        + " — " + (t > s ? "energy rising" : "energy easing") + " (" + mood + ")";
            }
            out.add(new JourneyItem(song, reason));
        }
        return List.copyOf(out);
    }

    private static int moodIndex(String mood) {
        if (mood == null) return -1;
        for (int i = 0; i < MOOD_PATH.size(); i++) {
            if (MOOD_PATH.get(i).equalsIgnoreCase(mood.strip())) return i;
        }
        return -1;
    }
}

