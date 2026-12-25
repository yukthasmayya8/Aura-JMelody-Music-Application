package aura.ui;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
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
import aura.service.FocusTimer;
import aura.service.PlaybackService;
import aura.service.SessionPlanner;
import aura.service.SongSearch;
import aura.LibraryService;

/**
 * Home landing page: hero message, quick mood shortcuts, and playable song
 * cards for the open-licensed vocal catalogue. Every button works through
 * the one shared PlaybackService; nothing here is decorative.
 */
public class HomeView extends VBox {

    private final List<Song> catalogue;
    private final PlaybackService service;
    private final PlayerView playerView;
    private final Runnable showPlayer;
    private final Runnable showJourney;
    private final Runnable showLibrary;
    private final FlowPane cards = new FlowPane(14, 14);
    private LibraryService libraryService;
    private TextField searchField;
    private aura.store.ListeningStats stats;
    private Slider stretchSlider;
    private FlowPane stretchCards;
    private String emptyHint;

    // ---- Item 3: mood check-in → session starter (drives the ONE FocusTimer)
    private final FocusTimer focusTimer;
    private final Runnable showCompanion;
    private FlowPane moodChips;
    private FlowPane presetFlow;
    private Label sessionStatus;
    private String selectedMood;

    public HomeView(List<Song> catalogue, PlaybackService service, PlayerView playerView,
             Runnable showPlayer, Runnable showJourney, Runnable showLibrary,
             FocusTimer focusTimer, Runnable showCompanion) {
        this.catalogue = catalogue;
        this.service = service;
        this.playerView = playerView;
        this.showPlayer = showPlayer;
        this.showJourney = showJourney;
        this.showLibrary = showLibrary;
        this.focusTimer = focusTimer;
        this.showCompanion = showCompanion == null ? () -> { } : showCompanion;
        build();
        // Live status: running → say so; stopped → show the honest summary
        // the timer just composed (focus minutes + real note/task deltas).
        focusTimer.runningProperty().addListener((obs, o, n) -> {
            if (Boolean.TRUE.equals(n)) {
                setStatus("▶ Focus session running — follow it on Companion or the Dock.", "#a5b4fc");
            } else {
                String s = focusTimer.getSummary();
                if (s != null && !s.isBlank()) setStatus(s, "#6ee7b7");
            }
        });
    }

    /** Called on page show: reflect a session that started elsewhere. */
    public void refreshSessions() {
        if (focusTimer.isRunning()) {
            setStatus("▶ Focus session running — " + focusTimer.getReadout()
                    + " · follow it on Companion or the Dock.", "#a5b4fc");
        } else {
            String s = focusTimer.getSummary();
            if (s != null && !s.isBlank()) setStatus(s, "#6ee7b7");
        }
    }

    /**
     * Demo launch flag {@code --session=<mood>}: preselect a check-in chip
     * for this run only (session-only; nothing is persisted).
     */
    public void preselectMood(String mood) {
        if (mood == null) return;
        String want = mood.strip();
        for (String m : SessionPlanner.MOODS) {
            if (m.equalsIgnoreCase(want)) { selectedMood = m; break; }
        }
        if (selectedMood == null) return;
        restyleChips();
        rebuildPresets();
    }

    /** Demo launch flag {@code --sessionstart=<mood>}: also start preset #1. */
    public void startFirstPreset() {
        if (selectedMood == null) return;
        List<SessionPlanner.Preset> list = SessionPlanner.presets(selectedMood);
        if (!list.isEmpty()) startPreset(list.get(0));
    }

    public void setLibraryService(LibraryService ls) {
        this.libraryService = ls;
        rebuildCards("");
    }

    /** Phase 4: Stretch Me needs the real play counts from My Listening. */
    public void setStats(aura.store.ListeningStats stats) {
        this.stats = stats;
        refreshStretch();
    }

    /** Re-run the Familiar ↔ Surprise recommender (also called on page show). */
    public void refreshStretch() {
        if (stretchCards == null || stretchSlider == null) return;
        stretchCards.getChildren().clear();
        java.util.Map<String, Integer> counts = stats == null ? java.util.Map.of() : stats.playCounts();
        for (aura.service.StretchMe.Recommendation rec
                : aura.service.StretchMe.select(catalogue, counts, stretchSlider.getValue(), 5)) {
            stretchCards.getChildren().add(stretchCard(rec));
        }
        if (stretchCards.getChildren().isEmpty()) {
            Label none = new Label("No songs to stretch across yet.");
            none.setTextFill(Color.web("#b8a9d8"));
            stretchCards.getChildren().add(none);
        }
    }

    private VBox stretchCard(aura.service.StretchMe.Recommendation rec) {
        Song song = rec.song();
        Label title = new Label(song.getTitle() == null ? "(untitled)" : song.getTitle());
        title.setFont(Font.font("Segoe UI", FontWeight.BOLD, 14));
        title.setTextFill(Color.WHITE);
        title.setWrapText(true);
        title.setMaxWidth(210);
        Label artist = new Label(song.getArtist() == null ? "Unknown artist" : song.getArtist());
        artist.setFont(Font.font("Segoe UI", 12));
        artist.setTextFill(Color.web("#d8d1ea"));
        Label reason = new Label(rec.reason());
        reason.setFont(Font.font("Segoe UI", 11.5));
        reason.setTextFill(Color.web("#a5b4fc"));
        reason.setWrapText(true);
        reason.setMaxWidth(210);
        Button play = navButton("▶ Play", true);
        play.setOnAction(e -> playSong(song));
        VBox card = new VBox(5, title, artist, reason, play);
        card.setPrefWidth(232);
        card.setPadding(new Insets(14));
        card.setStyle("-fx-background-color: rgba(167,139,250,0.10); -fx-background-radius: 18;"
                + "-fx-border-color: rgba(167,139,250,0.35); -fx-border-radius: 18; -fx-border-width: 1;");
        return card;
    }

    private void build() {
        Label welcome = new Label("Good listening, welcome to AURA");
        welcome.setFont(Font.font("Segoe UI", FontWeight.EXTRA_BOLD, 30));
        welcome.setTextFill(Color.WHITE);
        Label sub = new Label("Real vocal songs from the open library — press Play and watch the whole screen move with the mood.");
        sub.setFont(Font.font("Segoe UI", 14));
        sub.setTextFill(Color.web("#d8d1ea"));
        sub.setWrapText(true);
        sub.setMaxWidth(720);

        Button playBtn = navButton("▶  Play featured song", true);
        playBtn.setOnAction(e -> { if (!catalogue.isEmpty()) playSong(catalogue.get(0)); });
        Button journeyBtn = navButton("✦  Mood Journey", false);
        journeyBtn.setOnAction(e -> showJourney.run());
        Button libraryBtn = navButton("♥  My Library", false);
        libraryBtn.setOnAction(e -> showLibrary.run());
        HBox heroButtons = new HBox(12, playBtn, journeyBtn, libraryBtn);
        heroButtons.setAlignment(Pos.CENTER_LEFT);

        // ---- Item 3: mood check-in → session starter (the ONE FocusTimer) ----
        Label checkInTitle = new Label("Session starter");
        checkInTitle.setFont(Font.font("Segoe UI", FontWeight.EXTRA_BOLD, 20));
        checkInTitle.setTextFill(Color.WHITE);
        Label checkInHint = new Label("How's your focus? Pick a mood — every preset is a simple "
                + "timer with an honest reason, and the minutes it counts are the minutes you "
                + "actually spend.");
        checkInHint.setFont(Font.font("Segoe UI", 12));
        checkInHint.setTextFill(Color.web("#b8a9d8"));
        checkInHint.setWrapText(true);
        checkInHint.setMaxWidth(760);
        moodChips = new FlowPane(8, 8);
        moodChips.setAlignment(Pos.CENTER_LEFT);
        for (String mood : SessionPlanner.MOODS) {
            Button chip = navButton(mood, false);
            final String m = mood;
            chip.setOnAction(e -> selectMood(m));
            moodChips.getChildren().add(chip);
        }
        presetFlow = new FlowPane(12, 12);
        presetFlow.setPrefWrapLength(760);
        presetFlow.setMaxWidth(800);
        presetFlow.setAlignment(Pos.CENTER_LEFT);
        sessionStatus = new Label("");
        sessionStatus.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 13));
        sessionStatus.setTextFill(Color.web("#6ee7b7"));
        sessionStatus.setWrapText(true);
        HBox.setHgrow(sessionStatus, Priority.ALWAYS);
        Button openCompanion = navButton("Companion →", false);
        openCompanion.setOnAction(e -> showCompanion.run());
        HBox statusRow = new HBox(10, sessionStatus, openCompanion);
        statusRow.setAlignment(Pos.CENTER_LEFT);
        rebuildPresets();

        TextField search = new TextField();
        this.searchField = search;
        search.setPromptText("Search songs or artists…");
        search.setPrefWidth(320);
        search.setStyle("-fx-background-color: rgba(255,255,255,0.12); -fx-background-radius: 14;"
                + "-fx-text-fill: #e2e8f0; -fx-padding: 9 14 9 14;");
        search.textProperty().addListener((obs, o, n) -> rebuildCards(n == null ? "" : n.strip().toLowerCase(java.util.Locale.ROOT)));
        Label moodLabel = new Label("Moods:");
        moodLabel.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 13));
        moodLabel.setTextFill(Color.web("#e2e8f0"));
        HBox moodRow = new HBox(8, moodLabel);
        moodRow.setAlignment(Pos.CENTER_LEFT);
        for (String mood : List.of("Calm", "Classical", "Focus", "Happy", "Energetic")) {
            Button b = navButton(mood, false);
            b.setOnAction(e -> { search.setText(""); rebuildCards(mood.toLowerCase(java.util.Locale.ROOT)); });
            moodRow.getChildren().add(b);
        }
        moodRow.setMaxWidth(520);
        FlowPane moodFlow = new FlowPane(8, 8, moodRow);
        moodFlow.setPrefWrapLength(560);
        moodFlow.setMaxWidth(560);
        VBox searchCol = new VBox(8, search, moodFlow);
        searchCol.setAlignment(Pos.CENTER_LEFT);
        HBox searchRow = new HBox(12, searchCol);
        searchRow.setAlignment(Pos.CENTER_LEFT);

        // ---- Stretch Me (Phase 4): Familiar ↔ Surprise over real play counts ----
        Label stretchTitle = new Label("Stretch Me");
        stretchTitle.setFont(Font.font("Segoe UI", FontWeight.EXTRA_BOLD, 20));
        stretchTitle.setTextFill(Color.WHITE);
        Label familiar = new Label("Familiar");
        Label surprise = new Label("Surprise");
        for (Label l : new Label[]{familiar, surprise}) {
            l.setFont(Font.font("Segoe UI", FontWeight.BOLD, 12));
            l.setTextFill(Color.web("#b8a9d8"));
        }
        stretchSlider = new Slider(0, 1, 0.35);
        stretchSlider.setPrefWidth(320);
        stretchSlider.setStyle("-fx-accent: #a78bfa;");
        stretchSlider.valueProperty().addListener((obs, o, n) -> refreshStretch());
        HBox sliderRow = new HBox(10, familiar, stretchSlider, surprise);
        sliderRow.setAlignment(Pos.CENTER_LEFT);
        Label stretchHint = new Label("Slide towards Surprise to hear the moods and genres you barely play — "
                + "every pick carries its honest reason from your own history.");
        stretchHint.setFont(Font.font("Segoe UI", 12));
        stretchHint.setTextFill(Color.web("#b8a9d8"));
        stretchHint.setWrapText(true);
        stretchHint.setMaxWidth(760);
        stretchCards = new FlowPane(12, 12);
        stretchCards.setPrefWrapLength(760);
        stretchCards.setMaxWidth(800);
        stretchCards.setAlignment(Pos.CENTER_LEFT);
        refreshStretch();

        Label songsTitle = new Label("Songs to listen now");        songsTitle.setFont(Font.font("Segoe UI", FontWeight.EXTRA_BOLD, 20));
        songsTitle.setTextFill(Color.WHITE);

        cards.setPrefWrapLength(760);
        cards.setMaxWidth(800);
        cards.setAlignment(Pos.CENTER);
        rebuildCards("");

        getChildren().addAll(welcome, sub, heroButtons,
                checkInTitle, checkInHint, moodChips, presetFlow, statusRow,
                searchRow,
                stretchTitle, sliderRow, stretchHint, stretchCards, songsTitle, cards);
        setSpacing(14);
        setPadding(new Insets(26, 30, 22, 30));
        setMaxWidth(840);
        setAlignment(Pos.TOP_LEFT);
        welcome.setAlignment(Pos.CENTER_LEFT);
        sub.setAlignment(Pos.CENTER_LEFT);
        heroButtons.setAlignment(Pos.CENTER_LEFT);
        songsTitle.setAlignment(Pos.CENTER_LEFT);

        ScrollPane scroller = new ScrollPane(this);
        scroller.setFitToWidth(true);
        scroller.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroller.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroller.setStyle("-fx-background-color: transparent; -fx-background: transparent; -fx-border-width: 0;");
        // VBox can't be nested in itself; replacement below via wrapper is handled in constructor caller:
        // (kept simple: this view scrolls from the shell if needed)
    }

    private static Button navButton(String text, boolean primary) {
        Button b = new Button(text);
        b.setFont(Font.font("Segoe UI", FontWeight.BOLD, 13));
        b.setStyle("-fx-background-radius: 14; -fx-padding: 10 18 10 18; -fx-cursor: hand;"
                + "-fx-background-color: " + (primary ? "#a78bfa" : "rgba(255,255,255,0.12)") + ";"
                + "-fx-text-fill: " + (primary ? "#120d22" : "#e2e8f0") + ";");
        return b;
    }

    // ------------------------------------------- Item 3: session starter

    /** Toggle a mood chip on/off and rebuild its presets (never empty). */
    private void selectMood(String mood) {
        selectedMood = mood.equals(selectedMood) ? null : mood;
        restyleChips();
        rebuildPresets();
    }

    private void restyleChips() {
        for (javafx.scene.Node n : moodChips.getChildren()) {
            if (!(n instanceof Button b)) continue;
            boolean active = b.getText().equals(selectedMood);
            b.setStyle("-fx-background-radius: 14; -fx-padding: 10 18 10 18; -fx-cursor: hand;"
                    + "-fx-background-color: " + (active ? "#a78bfa" : "rgba(255,255,255,0.12)") + ";"
                    + "-fx-text-fill: " + (active ? "#120d22" : "#e2e8f0") + ";");
        }
    }

    /** Render the chosen mood's presets, or an honest hint when none is picked. */
    private void rebuildPresets() {
        if (presetFlow == null) return;
        presetFlow.getChildren().clear();
        if (selectedMood == null) {
            Label empty = new Label("Pick a mood above to see its session presets.");
            empty.setFont(Font.font("Segoe UI", 13));
            empty.setTextFill(Color.web("#b8a9d8"));
            presetFlow.getChildren().add(empty);
            return;
        }
        for (SessionPlanner.Preset p : SessionPlanner.presets(selectedMood)) {
            presetFlow.getChildren().add(presetCard(p));
        }
    }

    private VBox presetCard(SessionPlanner.Preset p) {
        Label title = new Label(p.label());
        title.setFont(Font.font("Segoe UI", FontWeight.BOLD, 14));
        title.setTextFill(Color.WHITE);
        Label blocks = new Label(p.studyMin() + " min study · " + p.breakMin() + " min break");
        blocks.setFont(Font.font("Segoe UI", FontWeight.BOLD, 12));
        blocks.setTextFill(Color.web("#a78bfa"));
        Label reason = new Label(p.reason());
        reason.setFont(Font.font("Segoe UI", 11.5));
        reason.setTextFill(Color.web("#a5b4fc"));
        reason.setWrapText(true);
        reason.setMaxWidth(210);
        Button start = navButton("▶ Start", true);
        start.setOnAction(e -> startPreset(p));
        VBox card = new VBox(6, title, blocks, reason, start);
        card.setPrefWidth(232);
        card.setPadding(new Insets(14));
        card.setStyle("-fx-background-color: rgba(165,180,252,0.10); -fx-background-radius: 18;"
                + "-fx-border-color: rgba(165,180,252,0.35); -fx-border-radius: 18; -fx-border-width: 1;");
        return card;
    }

    /**
     * Start the preset on the ONE shared FocusTimer. A second session can
     * never start beside a running one — the user is told why instead of
     * silently doing nothing.
     */
    private void startPreset(SessionPlanner.Preset p) {
        if (focusTimer.isRunning()) {
            setStatus("A focus session is already running — stop it on Companion (or the Dock) "
                    + "first, then start “" + p.label() + "”.", "#fbbf24");
            return;
        }
        focusTimer.start(p.studyMin(), p.breakMin());
        setStatus("✓ " + p.label() + " started — " + p.studyMin() + " min study / "
                + p.breakMin() + " min break. The music eases down on breaks and returns after.",
                "#6ee7b7");
    }

    private void setStatus(String text, String color) {
        if (sessionStatus == null) return;
        sessionStatus.setTextFill(Color.web(color));
        sessionStatus.setText(text);
    }

    /** Ctrl+F: jump to Home and focus the instant search box. */
    public void focusSearch() {
        if (searchField == null) return;
        searchField.requestFocus();
        searchField.selectAll();
    }

    /**
     * Settings modes (Item 5): the catalogue list is shared and filtered in
     * place, so re-run the card grid with the current search text.
     */
    public void refreshCatalogue() {
        String q = searchField == null ? null : searchField.getText();
        rebuildCards(q == null ? "" : q.strip().toLowerCase(java.util.Locale.ROOT));
    }

    /**
     * Shown instead of the generic empty message when the catalogue itself is
     * empty (Kids/Travel filtered it down), so the state explains itself.
     */
    public void setEmptyHint(String hint) {
        this.emptyHint = hint;
    }

    private void rebuildCards(String filter) {
        cards.getChildren().clear();
        for (Song song : SongSearch.filter(catalogue, filter)) {
            cards.getChildren().add(songCard(song));
        }
        if (cards.getChildren().isEmpty()) {
            String text = filter.isBlank() && emptyHint != null ? emptyHint
                    : "No songs match. Try another search or mood.";
            Label none = new Label(text);
            none.setTextFill(Color.web("#b8a9d8"));
            none.setWrapText(true);
            cards.getChildren().add(none);
        }
    }

    private VBox songCard(Song song) {
        Label note = new Label("♪");
        note.setFont(Font.font("Segoe UI", 34));
        note.setTextFill(Color.web("#a78bfa"));
        Label title = new Label(song.getTitle() == null ? "(untitled)" : song.getTitle());
        title.setFont(Font.font("Segoe UI", FontWeight.BOLD, 15));
        title.setTextFill(Color.WHITE);
        title.setWrapText(true);
        title.setMaxWidth(210);
        Label artist = new Label((song.getArtist() == null ? "Unknown artist" : song.getArtist())
                + (song.getGenre() == null || song.getGenre().isBlank() ? "" : " · " + song.getGenre()));
        artist.setFont(Font.font("Segoe UI", 12));
        artist.setTextFill(Color.web("#d8d1ea"));
        artist.setWrapText(true);
        artist.setMaxWidth(210);
        Label mood = new Label(String.join(" · ", song.getMoods()));
        mood.setFont(Font.font("Segoe UI", 11));
        mood.setTextFill(Color.web("#b8a9d8"));

        Button play = navButton("▶ Play", true);
        play.setOnAction(e -> playSong(song));
        Button fav = navButton("♥", false);
        fav.setMinWidth(44);
        fav.setOnAction(e -> {
            if (libraryService == null) return;
            if (libraryService.isFavourite(song)) libraryService.removeFavourite(song.getId());
            else libraryService.addFavourite(song);
            rebuildCards("");
        });
        HBox row = new HBox(8, play, fav);
        row.setAlignment(Pos.CENTER_LEFT);

        VBox card = new VBox(6, note, title, artist, mood, row);
        card.setPrefWidth(232);
        card.setPadding(new Insets(16));
        card.setStyle("-fx-background-color: rgba(255,255,255,0.08); -fx-background-radius: 20;"
                + "-fx-border-color: rgba(255,255,255,0.14); -fx-border-radius: 20; -fx-border-width: 1;");
        return card;
    }

    private void playSong(Song song) {
        playerView.setQueue(catalogue); // queue strip UI
        int index = catalogue.indexOf(song);
        service.playQueue(catalogue, Math.max(0, index)); // shared queue: Prev/Next/shuffle/repeat work
        showPlayer.run();
    }
}

