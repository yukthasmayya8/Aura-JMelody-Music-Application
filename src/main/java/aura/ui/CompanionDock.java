package aura.ui;

import aura.service.FocusTimer;
import aura.service.PlaybackService;
import aura.service.PlaybackService.PlaybackState;
import aura.store.QuickNotesStore;
import aura.store.TasksStore;
import javafx.animation.PauseTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Duration;

import java.util.List;

/**
 * Companion Edition (Item 1): the always-on-top Companion Dock — a small
 * utility window that floats above every other window so the user can jot a
 * work note, tick a task, check the focus timer and drive the music without
 * ever leaving their document.
 *
 * <p>Everything musical goes through the ONE shared {@link PlaybackService}
 * (transport + volume only — never a second MediaPlayer, so playback never
 * stutters). The focus timer is the ONE shared {@link FocusTimer}. The dock
 * owns no timers of its own: it renders from property listeners and stops
 * rendering when hidden.
 */
public final class CompanionDock {

    private final Stage stage;
    private final PlaybackService service;
    private final FocusTimer focusTimer;
    private final QuickNotesStore quickNotes;
    private final TasksStore tasks;
    private final Runnable openCompanion;

    private final Label songLabel = new Label();
    private final Button playButton = new Button("▶");
    private final javafx.scene.control.Slider volumeSlider = new javafx.scene.control.Slider(0, 100, 80);
    private final Label volumeLabel = new Label("80%");
    private final Label focusLabel = new Label("");
    private final Button focusButton = new Button("Start Focus");
    private final TextField noteField = new TextField();
    private final Label noteStatus = new Label("");
    private final VBox taskRows = new VBox(4);
    private final TextField taskField = new TextField();
    private final Label taskCounter = new Label("");
    private final Label dockWarning = new Label("");

    private boolean syncingVolume;
    private final PauseTransition noteHide = new PauseTransition(Duration.millis(2400));
    private final PauseTransition taskHide = new PauseTransition(Duration.millis(2400));

    private static final String BTN =
            "-fx-background-color: rgba(255,255,255,0.12); -fx-text-fill: #e2e8f0;"
            + " -fx-background-radius: 10; -fx-cursor: hand; -fx-font-size: 12; -fx-padding: 4 10 4 10;";
    private static final String FIELD =
            "-fx-background-color: rgba(255,255,255,0.10); -fx-background-radius: 10;"
            + " -fx-text-fill: #e2e8f0; -fx-prompt-text-fill: #94a3b8; -fx-padding: 5 8 5 8;";

    /**
     * @param owner the main window (the dock closes with it)
     * @param openCompanion navigates the main window to the Companion page
     */
    public CompanionDock(Stage owner, PlaybackService service, FocusTimer focusTimer,
                         QuickNotesStore quickNotes, TasksStore tasks, Runnable openCompanion) {
        this.service = service;
        this.focusTimer = focusTimer;
        this.quickNotes = quickNotes;
        this.tasks = tasks;
        this.openCompanion = openCompanion == null ? () -> { } : openCompanion;
        stage = new Stage(StageStyle.UTILITY);
        if (owner != null) stage.initOwner(owner);
        stage.setTitle("AURA Companion");
        stage.setAlwaysOnTop(true);
        stage.setScene(new javafx.scene.Scene(buildRoot()));
        stage.setMinWidth(280);
        stage.setMinHeight(320);
        // Closing the utility frame hides it (it can be re-shown any time);
        // no timer of the dock's ever outlives this window.
        stage.setOnCloseRequest(e -> { e.consume(); hide(); });
        wire();
    }

    // --------------------------------------------------------------- building

    private VBox buildRoot() {
        Label header = new Label("AURA Companion");
        header.setFont(Font.font("Segoe UI", FontWeight.EXTRA_BOLD, 14));
        header.setTextFill(Color.web("#a78bfa"));
        Button hideBtn = new Button("Hide");
        hideBtn.setStyle(BTN);
        hideBtn.setOnAction(e -> hide());
        HBox head = new HBox(8, header, new Region(), hideBtn);
        head.setAlignment(Pos.CENTER_LEFT);

        songLabel.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 12));
        songLabel.setTextFill(Color.web("#e2e8f0"));
        songLabel.setWrapText(true);
        songLabel.setMaxWidth(272);
        songLabel.setText("Nothing playing");

        Button prevBtn = new Button("⏮");
        Button nextBtn = new Button("⏭");
        for (Button b : new Button[]{prevBtn, playButton, nextBtn}) b.setStyle(BTN);
        playButton.setMinWidth(64);
        prevBtn.setOnAction(e -> service.prev());
        nextBtn.setOnAction(e -> service.next());
        playButton.setOnAction(e -> service.togglePlayPause());
        HBox transport = new HBox(8, prevBtn, playButton, nextBtn);
        transport.setAlignment(Pos.CENTER);

        Label volIcon = new Label("🔊");
        volumeSlider.setMaxWidth(Double.MAX_VALUE);
        volumeLabel.setFont(Font.font("Segoe UI", 11));
        volumeLabel.setTextFill(Color.web("#94a3b8"));
        volumeLabel.setMinWidth(36);
        HBox volumeRow = new HBox(6, volIcon, volumeSlider, volumeLabel);
        HBox.setHgrow(volumeSlider, Priority.ALWAYS);

        focusLabel.setFont(Font.font("Segoe UI", FontWeight.BOLD, 12));
        focusLabel.setTextFill(Color.web("#a5b4fc"));
        HBox.setHgrow(focusLabel, Priority.ALWAYS);
        focusButton.setStyle(BTN);
        HBox focusRow = new HBox(8, focusLabel, focusButton);

        Label noteTitle = section("Quick note");
        noteField.setPromptText("Type a note…");
        noteField.setStyle(FIELD);
        noteField.setOnAction(e -> saveNote());
        Button noteSave = new Button("Save");
        noteSave.setStyle(BTN);
        noteSave.setOnAction(e -> saveNote());
        HBox noteRow = new HBox(6, noteField, noteSave);
        HBox.setHgrow(noteField, Priority.ALWAYS);
        noteStatus.setFont(Font.font("Segoe UI", 11));
        noteStatus.setTextFill(Color.web("#6ee7b7"));

        Label taskTitle = section("Tasks");
        taskCounter.setFont(Font.font("Segoe UI", 11));
        taskCounter.setTextFill(Color.web("#94a3b8"));
        taskRows.setMaxHeight(132);
        taskRows.setMinHeight(0);
        taskRows.setStyle("-fx-background-color: rgba(255,255,255,0.05); -fx-background-radius: 10;"
                + " -fx-padding: 6;");
        taskField.setPromptText("Add a task…");
        taskField.setStyle(FIELD);
        taskField.setOnAction(e -> addTask());
        Button taskAdd = new Button("Add");
        taskAdd.setStyle(BTN);
        taskAdd.setOnAction(e -> addTask());
        HBox taskAddRow = new HBox(6, taskField, taskAdd);
        HBox.setHgrow(taskField, Priority.ALWAYS);

        dockWarning.setFont(Font.font("Segoe UI", 11));
        dockWarning.setTextFill(Color.web("#fbbf24"));
        dockWarning.setWrapText(true);

        Button openBtn = new Button("Open Companion");
        openBtn.setStyle(BTN);
        openBtn.setMaxWidth(Double.MAX_VALUE);
        openBtn.setOnAction(e -> { openCompanion.run(); hide(); });
        HBox.setHgrow(openBtn, Priority.ALWAYS);

        VBox root = new VBox(7, head, songLabel, transport, volumeRow,
                new Separator(), focusRow,
                new Separator(), noteTitle, noteRow, noteStatus,
                taskTitle, taskCounter, taskRows, taskAddRow,
                dockWarning, openBtn);
        root.setPadding(new Insets(10, 12, 12, 12));
        root.setPrefWidth(300);
        root.setStyle("-fx-background-color: #0e1530;");
        return root;
    }

    private static Label section(String text) {
        Label l = new Label(text);
        l.setFont(Font.font("Segoe UI", FontWeight.BOLD, 12));
        l.setTextFill(Color.web("#e2e8f0"));
        return l;
    }

    // ----------------------------------------------------------------- wiring

    private void wire() {
        // Now playing (read-only mirror of the shared service).
        service.currentSongProperty().addListener((obs, o, n) -> songLabel.setText(
                n == null ? "Nothing playing"
                        : n.getTitle() + (n.getArtist() == null || n.getArtist().isBlank() ? "" : " — " + n.getArtist())));
        service.stateProperty().addListener((obs, o, n) ->
                playButton.setText(n == PlaybackState.PLAYING ? "⏸" : "▶"));
        songLabel.setText(service.getCurrentSong() == null ? "Nothing playing"
                : service.getCurrentSong().getTitle());
        playButton.setText(service.getState() == PlaybackState.PLAYING ? "⏸" : "▶");

        // Volume: user drag → service; service (incl. focus fade) → slider.
        volumeSlider.valueProperty().addListener((obs, o, n) -> {
            volumeLabel.setText(Math.round(n.doubleValue()) + "%");
            if (syncingVolume) return;
            syncingVolume = true;
            try {
                service.setVolume(n.doubleValue() / 100.0);
            } finally {
                syncingVolume = false;
            }
        });
        service.volumeProperty().addListener((obs, o, n) -> {
            if (syncingVolume) return;
            syncingVolume = true;
            try {
                volumeSlider.setValue(n.doubleValue() * 100);
            } finally {
                syncingVolume = false;
            }
            volumeLabel.setText(Math.round(n.doubleValue() * 100) + "%");
        });
        volumeSlider.setValue(service.getVolume() * 100);

        // Focus timer: the ONE shared session.
        focusLabel.setText(focusTimer.getStudyMinutes() + "/" + focusTimer.getBreakMinutes() + " study-break");
        focusTimer.readoutProperty().addListener((obs, o, n) -> focusLabel.setText(
                n == null || n.isBlank()
                        ? focusTimer.getStudyMinutes() + "/" + focusTimer.getBreakMinutes() + " study-break"
                        : n));
        focusTimer.runningProperty().addListener((obs, o, n) ->
                focusButton.setText(Boolean.TRUE.equals(n) ? "Stop Focus" : "Start Focus"));
        focusButton.setText(focusTimer.isRunning() ? "Stop Focus" : "Start Focus");
        focusButton.setOnAction(e -> focusTimer.toggle());

        noteHide.setOnFinished(e -> noteStatus.setText(""));
        taskHide.setOnFinished(e -> taskField.setPromptText("Add a task…"));
        rebuildTasks();
    }

    // ------------------------------------------------------------ dock actions

    private void saveNote() {
        String text = noteField.getText();
        if (quickNotes.add(text, null) == null) {
            noteStatus.setTextFill(Color.web("#fbbf24"));
            noteStatus.setText("Type something first.");
            noteHide.playFromStart();
            return;
        }
        boolean ok = quickNotes.save();
        noteStatus.setTextFill(Color.web(ok ? "#6ee7b7" : "#fbbf24"));
        noteStatus.setText(ok ? "✓ Saved to your quick notes" : quickNotes.getWarning());
        noteHide.playFromStart();
        noteField.clear();
    }

    private void addTask() {
        String text = taskField.getText();
        if (tasks.add(text) == null) {
            taskField.setPromptText("Type a task first…");
            taskHide.playFromStart();
            return;
        }
        tasks.save();
        taskField.clear();
        rebuildTasks();
    }

    private void rebuildTasks() {
        taskRows.getChildren().clear();
        List<TasksStore.Task> all = tasks.all();
        if (all.isEmpty()) {
            Label empty = new Label("No tasks yet — add one below.");
            empty.setFont(Font.font("Segoe UI", 11.5));
            empty.setTextFill(Color.web("#94a3b8"));
            taskRows.getChildren().add(empty);
        } else {
            int shown = 0;
            for (TasksStore.Task t : all) {
                if (shown++ >= 6) {
                    Label more = new Label("+" + (all.size() - 6) + " more on the Companion page");
                    more.setFont(Font.font("Segoe UI", 10.5));
                    more.setTextFill(Color.web("#94a3b8"));
                    taskRows.getChildren().add(more);
                    break;
                }
                CheckBox box = new CheckBox();
                box.setSelected(t.done());
                box.setStyle("-fx-text-fill: #e2e8f0;");
                Label text = new Label(t.text());
                text.setFont(Font.font("Segoe UI", 12));
                text.setTextFill(Color.web(t.done() ? "#94a3b8" : "#e2e8f0"));
                text.setWrapText(true);
                HBox.setHgrow(text, Priority.ALWAYS);
                Button del = new Button("✕");
                del.setStyle(BTN + " -fx-padding: 1 7 1 7;");
                TasksStore.Task task = t;
                box.setOnAction(e -> {
                    tasks.setDone(task.id(), box.isSelected());
                    tasks.save();
                    rebuildTasks();
                });
                del.setOnAction(e -> {
                    tasks.remove(task.id());
                    tasks.save();
                    rebuildTasks();
                });
                HBox row = new HBox(6, box, text, del);
                row.setAlignment(Pos.CENTER_LEFT);
                taskRows.getChildren().add(row);
            }
        }
        int done = tasks.doneCount();
        taskCounter.setText(all.isEmpty() ? "" : done + " of " + all.size() + " done");
        String warning = tasks.getWarning();
        dockWarning.setText(warning == null ? "" : warning);
    }

    // ------------------------------------------------------------ show / hide

    /** Show the dock (rebuilding its lists), parked at the owner's bottom-right corner. */
    public void show() {
        rebuildTasks();
        stage.show();
        // A dock belongs in a corner: park it inside the owner's bottom-right
        // so it never hides behind the main window (it is always-on-top).
        javafx.stage.Window owner = stage.getOwner();
        if (owner != null && owner.getWidth() > 0) {
            double x = owner.getX() + owner.getWidth() - stage.getWidth() - 24;
            double y = owner.getY() + owner.getHeight() - stage.getHeight() - 24;
            double minY = javafx.stage.Screen.getPrimary().getVisualBounds().getMinY() + 8;
            stage.setX(Math.max(x, owner.getX() + 8));
            stage.setY(Math.max(y, minY));
        }
        stage.toFront();
    }

    public void hide() { stage.hide(); }

    public boolean isShown() { return stage.isShowing(); }

    /** Hide for good; called when the app window closes. */
    public void dispose() { stage.hide(); }
}

