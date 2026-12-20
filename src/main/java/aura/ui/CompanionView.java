package aura.ui;

import aura.model.Song;
import aura.service.FocusTimer;
import aura.service.PlaybackService;
import aura.service.PlaybackService.PlaybackState;
import aura.store.MomentPinsStore;
import aura.store.QuickNotesStore;
import aura.store.TasksStore;
import javafx.animation.PauseTransition;
import javafx.beans.value.ChangeListener;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.stage.FileChooser;
import javafx.util.Duration;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Companion Edition (Item 1): the Companion page — quick notes (search, tag,
 * edit, export), tasks, Moment Pins and the focus timer, plus the toggle for
 * the always-on-top Companion Dock.
 *
 * <p>All music interaction goes through the ONE shared
 * {@link PlaybackService}; the focus timer is the ONE shared
 * {@link FocusTimer}. Everything is persisted under {@code data/} by the
 * stores (quicknotes.json, tasks.json, pins.json) and never leaves the
 * device.
 */
public class CompanionView extends VBox {

    private final PlaybackService service;
    private final FocusTimer focusTimer;
    private final QuickNotesStore quickNotes;
    private final TasksStore tasks;
    private final MomentPinsStore pins;
    private final List<Song> queue;
    private final CompanionDock dock;

    // ---- Quick notes
    private final TextField noteField = new TextField();
    private final TextField tagField = new TextField();
    private final Button addNoteBtn = new Button("Add");
    private final Button cancelEditBtn = new Button("Cancel");
    private final TextField searchField = new TextField();
    private final ComboBox<String> tagFilter = new ComboBox<>();
    private final VBox notesList = new VBox(6);
    private final Label notesStatus = new Label("");
    private String editingNoteId;
    private final PauseTransition notesHide = new PauseTransition(Duration.millis(2800));

    // ---- Tasks
    private final TextField taskField = new TextField();
    private final VBox tasksList = new VBox(6);
    private final Label tasksCounter = new Label("");
    private final Label tasksStatus = new Label("");
    private final PauseTransition tasksHide = new PauseTransition(Duration.millis(2800));

    // ---- Moment pins
    private final VBox pinsList = new VBox(6);
    private final Label pinsStatus = new Label("");
    private final PauseTransition pinsHide = new PauseTransition(Duration.millis(2800));
    private ChangeListener<PlaybackState> pendingPinSeek;
    private PauseTransition pendingPinTimeout;

    // ---- Focus timer
    private final ComboBox<String> studyBox = new ComboBox<>();
    private final ComboBox<String> breakBox = new ComboBox<>();
    private final Button focusBtn = new Button("Start Focus");
    private final Label focusReadout = new Label("");
    private final ProgressBar focusBar = new ProgressBar(0);
    private final Label focusSummary = new Label("");

    // ---- Dock
    private final Button dockBtn = new Button("Show Dock");
    private final Label warningLabel = new Label("");

    private static final String FIELD =
            "-fx-background-color: rgba(255,255,255,0.10); -fx-background-radius: 12;"
            + " -fx-text-fill: #e2e8f0; -fx-prompt-text-fill: #94a3b8; -fx-padding: 6 10 6 10;";
    private static final String BTN =
            "-fx-background-color: rgba(255,255,255,0.12); -fx-text-fill: #e2e8f0;"
            + " -fx-background-radius: 10; -fx-cursor: hand; -fx-padding: 6 12 6 12;";

    public CompanionView(PlaybackService service, FocusTimer focusTimer, QuickNotesStore quickNotes,
                         TasksStore tasks, MomentPinsStore pins, List<Song> queue, CompanionDock dock) {
        this.service = service;
        this.focusTimer = focusTimer;
        this.quickNotes = quickNotes;
        this.tasks = tasks;
        this.pins = pins;
        this.queue = queue;
        this.dock = dock;
        build();
        refresh();
    }

    // --------------------------------------------------------------- layout

    private void build() {
        Label title = new Label("Companion");
        title.setFont(Font.font("Segoe UI", FontWeight.EXTRA_BOLD, 26));
        title.setTextFill(Color.WHITE);

        Label intro = new Label("Your sidekick while the music plays — jot a work note, tick a task, "
                + "run a focus block or jump back to a moment you pinned. Everything is stored on this "
                + "device under data/ and never uploaded.");
        intro.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 13));
        intro.setTextFill(Color.web("#6ee7b7"));
        intro.setWrapText(true);
        intro.setMaxWidth(760);

        warningLabel.setFont(Font.font("Segoe UI", 12));
        warningLabel.setTextFill(Color.web("#fbbf24"));
        warningLabel.setWrapText(true);

        buildNotes();
        buildTasks();
        buildPins();
        buildFocus();
        buildDock();

        getChildren().addAll(title, intro, warningLabel,
                section("Quick notes"), notesBox(),
                section("Tasks"), tasksBox(),
                section("Moment pins"), pinsList, pinsStatus,
                section("Focus timer"), focusBox(),
                section("Companion Dock"), dockBox);
        setSpacing(10);
        setPadding(new Insets(24, 28, 22, 28));
        setMaxWidth(880);
        setAlignment(Pos.TOP_LEFT);
    }

    private static Label section(String text) {
        Label l = new Label(text);
        l.setFont(Font.font("Segoe UI", FontWeight.EXTRA_BOLD, 17));
        l.setTextFill(Color.WHITE);
        return l;
    }

    private void buildNotes() {
        noteField.setPromptText("Jot a note…");
        noteField.setStyle(FIELD);
        noteField.setOnAction(e -> commitNote());
        tagField.setPromptText("tag (optional)");
        tagField.setStyle(FIELD);
        tagField.setPrefWidth(130);
        tagField.setOnAction(e -> commitNote());
        addNoteBtn.setStyle(BTN);
        addNoteBtn.setOnAction(e -> commitNote());
        cancelEditBtn.setStyle(BTN);
        cancelEditBtn.setVisible(false);
        cancelEditBtn.setManaged(false);
        cancelEditBtn.setOnAction(e -> clearNoteEditing());
        addRow = new HBox(8, noteField, tagField, addNoteBtn, cancelEditBtn);
        HBox.setHgrow(noteField, Priority.ALWAYS);

        searchField.setPromptText("Search notes…");
        searchField.setStyle(FIELD);
        searchField.textProperty().addListener((obs, o, n) -> rebuildNotes());
        tagFilter.getItems().setAll("All tags");
        tagFilter.setValue("All tags");
        tagFilter.setStyle(FIELD);
        tagFilter.setPrefWidth(130);
        tagFilter.setOnAction(e -> rebuildNotes());
        exportBtn = new Button("Export…");
        exportBtn.setStyle(BTN);
        exportBtn.setOnAction(e -> exportNotes());
        toolRow = new HBox(8, searchField, tagFilter, exportBtn);
        HBox.setHgrow(searchField, Priority.ALWAYS);

        notesStatus.setFont(Font.font("Segoe UI", 12));
        notesStatus.setTextFill(Color.web("#6ee7b7"));
        notesHide.setOnFinished(e -> notesStatus.setText(""));
        notesList.setMaxWidth(820);
    }

    private VBox notesBox() {
        VBox box = new VBox(8, addRow, toolRow, notesList, notesStatus);
        box.setMaxWidth(820);
        box.setPadding(new Insets(4));
        return box;
    }

    private HBox addRow;
    private HBox toolRow;
    private Button exportBtn;

    private void buildTasks() {
        taskField.setPromptText("Add a task…");
        taskField.setStyle(FIELD);
        taskField.setOnAction(e -> addTask());
        Button addBtn = new Button("Add");
        addBtn.setStyle(BTN);
        addBtn.setOnAction(e -> addTask());
        HBox addRow = new HBox(8, taskField, addBtn);
        HBox.setHgrow(taskField, Priority.ALWAYS);
        tasksAddRow = addRow;

        Button clearBtn = new Button("Clear completed");
        clearBtn.setStyle(BTN);
        clearBtn.setOnAction(e -> {
            int n = tasks.clearCompleted();
            tasks.save();
            flash(tasksStatus, n == 0 ? "Nothing completed yet." : "Cleared " + n + " completed task(s).",
                    n == 0 ? "#94a3b8" : "#6ee7b7");
            rebuildTasks();
        });
        HBox head = new HBox(8, tasksCounter, new javafx.scene.layout.Region(), clearBtn);
        head.setAlignment(Pos.CENTER_LEFT);
        tasksHead = head;
        tasksList.setMaxWidth(820);
        tasksHide.setOnFinished(e -> tasksStatus.setText(""));
    }

    private HBox tasksAddRow;
    private HBox tasksHead;

    private VBox tasksBox() {
        VBox box = new VBox(8, tasksHead, tasksAddRow, tasksList, tasksStatus);
        box.setMaxWidth(820);
        box.setPadding(new Insets(4));
        return box;
    }

    private void buildPins() {
        pinsStatus.setFont(Font.font("Segoe UI", 12));
        pinsStatus.setTextFill(Color.web("#6ee7b7"));
        pinsHide.setOnFinished(e -> pinsStatus.setText(""));
        pinsList.setMaxWidth(820);
    }

    private void buildFocus() {
        studyBox.getItems().addAll("15 min", "20 min", "25 min", "30 min", "45 min", "50 min");
        studyBox.setValue("25 min");
        breakBox.getItems().addAll("3 min", "5 min", "10 min", "15 min");
        breakBox.setValue("5 min");
        studyBox.setStyle(FIELD);
        breakBox.setStyle(FIELD);
        studyBox.setPrefWidth(92);
        breakBox.setPrefWidth(88);

        focusBtn.setStyle(BTN);
        focusBtn.setOnAction(e -> focusTimer.toggle(parseMinutes(studyBox.getValue(), 25),
                parseMinutes(breakBox.getValue(), 5)));
        focusTimer.runningProperty().addListener((obs, o, n) ->
                focusBtn.setText(Boolean.TRUE.equals(n) ? "Stop Focus" : "Start Focus"));
        focusBtn.setText(focusTimer.isRunning() ? "Stop Focus" : "Start Focus");

        focusReadout.setFont(Font.font("Segoe UI", FontWeight.BOLD, 14));
        focusReadout.setTextFill(Color.web("#a5b4fc"));
        focusReadout.setPrefWidth(190);
        focusTimer.readoutProperty().addListener((obs, o, n) -> focusReadout.setText(
                n == null || n.isBlank() ? "Idle — pick your blocks and press Start" : n));
        focusReadout.setText(focusTimer.isRunning() ? focusTimer.getReadout()
                : "Idle — pick your blocks and press Start");

        focusBar.setMaxWidth(520);
        focusBar.progressProperty().bind(focusTimer.progressProperty());
        focusSummary.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 12));
        focusSummary.setTextFill(Color.web("#6ee7b7"));
        focusSummary.textProperty().bind(focusTimer.summaryProperty());

        HBox row = new HBox(10, new Caption("Study"), studyBox, new Caption("Break"), breakBox,
                focusBtn, focusReadout);
        row.setAlignment(Pos.CENTER_LEFT);
        focusRow = row;
    }

    private HBox focusRow;

    private VBox focusBox() {
        VBox box = new VBox(8, focusRow, focusBar, focusSummary,
                new Caption("The music keeps playing — it eases down on breaks and comes back after. "
                        + "Stopping restores your volume."));
        box.setMaxWidth(820);
        box.setPadding(new Insets(4));
        return box;
    }

    private void buildDock() {
        dockBtn.setStyle(BTN);
        dockBtn.setOnAction(e -> {
            if (dock.isShown()) dock.hide(); else dock.show();
            refreshDockButton();
        });
        Label hint = new Label("A small always-on-top window with transport, volume, the focus timer, "
                + "a quick-note box and your top tasks — for working in another app while AURA plays.");
        hint.setFont(Font.font("Segoe UI", 12));
        hint.setTextFill(Color.web("#94a3b8"));
        hint.setWrapText(true);
        hint.setMaxWidth(620);
        HBox box = new HBox(12, dockBtn, hint);
        box.setAlignment(Pos.CENTER_LEFT);
        box.setPadding(new Insets(4));
        dockBox = box;
    }

    private HBox dockBox;

    private static final class Caption extends Label {
        Caption(String text) {
            super(text);
            setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 13));
            setTextFill(Color.web("#e2e8f0"));
        }
    }

    // ------------------------------------------------------------ public API

    /** Rebuild every list from the stores; called on page show and after edits. */
    public void refresh() {
        rebuildTagFilter();
        rebuildNotes();
        rebuildTasks();
        rebuildPins();
        refreshDockButton();
        String w = quickNotes.getWarning() != null ? quickNotes.getWarning()
                : tasks.getWarning() != null ? tasks.getWarning() : pins.getWarning();
        warningLabel.setText(w == null ? "" : w);
    }

    private void refreshDockButton() {
        dockBtn.setText(dock.isShown() ? "Hide Dock" : "Show Dock");
    }

    // ----------------------------------------------------------- quick notes

    private void commitNote() {
        String text = noteField.getText();
        if (editingNoteId != null) {
            if (quickNotes.edit(editingNoteId, text, tagField.getText())) {
                quickNotes.save();
                flash(notesStatus, "✓ Note updated.", "#6ee7b7");
            } else {
                flash(notesStatus, "That note could not be updated — type some text first.", "#fbbf24");
            }
            clearNoteEditing();
        } else {
            if (quickNotes.add(text, tagField.getText()) == null) {
                flash(notesStatus, "Type something first.", "#fbbf24");
                return;
            }
            quickNotes.save();
            noteField.clear();
            tagField.clear();
            flash(notesStatus, "✓ Note saved on this device.", "#6ee7b7");
        }
        rebuildTagFilter();
        rebuildNotes();
    }

    private void clearNoteEditing() {
        editingNoteId = null;
        noteField.clear();
        tagField.clear();
        addNoteBtn.setText("Add");
        cancelEditBtn.setVisible(false);
        cancelEditBtn.setManaged(false);
    }

    private void rebuildTagFilter() {
        String selected = tagFilter.getValue();
        List<String> items = new ArrayList<>();
        items.add("All tags");
        items.addAll(quickNotes.tags());
        tagFilter.getItems().setAll(items);
        tagFilter.setValue(items.contains(selected) ? selected : "All tags");
    }

    private void rebuildNotes() {
        notesList.getChildren().clear();
        List<QuickNotesStore.Note> view = quickNotes.search(searchField.getText());
        String tag = tagFilter.getValue();
        if (tag != null && !tag.isBlank() && !"All tags".equals(tag)) {
            view.removeIf(n -> n.tag() == null || !n.tag().equalsIgnoreCase(tag));
        }
        if (view.isEmpty()) {
            Label empty = new Label(quickNotes.size() == 0
                    ? "No notes yet — jot one above. They stay on this device."
                    : "No notes match this search/tag.");
            empty.setFont(Font.font("Segoe UI", 13));
            empty.setTextFill(Color.web("#94a3b8"));
            notesList.getChildren().add(empty);
            return;
        }
        for (QuickNotesStore.Note n : view) {
            Label text = new Label(n.text());
            text.setFont(Font.font("Segoe UI", 13));
            text.setTextFill(Color.web("#e2e8f0"));
            text.setWrapText(true);
            HBox.setHgrow(text, Priority.ALWAYS);

            Label meta = new Label((n.tag() == null ? "no tag" : "#" + n.tag()) + " · " + stamp(n.updated()));
            meta.setFont(Font.font("Segoe UI", 11));
            meta.setTextFill(Color.web("#94a3b8"));

            Button edit = new Button("Edit");
            edit.setStyle(BTN);
            edit.setOnAction(e -> {
                editingNoteId = n.id();
                noteField.setText(n.text());
                tagField.setText(n.tag() == null ? "" : n.tag());
                addNoteBtn.setText("Save");
                cancelEditBtn.setVisible(true);
                cancelEditBtn.setManaged(true);
                noteField.requestFocus();
            });
            Button del = new Button("✕");
            del.setStyle(BTN);
            del.setOnAction(e -> {
                quickNotes.remove(n.id());
                quickNotes.save();
                if (n.id().equals(editingNoteId)) clearNoteEditing();
                rebuildTagFilter();
                rebuildNotes();
                flash(notesStatus, "Note deleted.", "#94a3b8");
            });
            HBox controls = new HBox(6, edit, del);
            HBox row = new HBox(10, new VBox(2, text, meta), controls);
            row.setAlignment(Pos.CENTER_LEFT);
            HBox.setHgrow(row, Priority.ALWAYS);
            notesList.getChildren().add(row);
        }
    }

    private void exportNotes() {
        if (quickNotes.size() == 0) {
            flash(notesStatus, "Nothing to export yet — jot a note first.", "#fbbf24");
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export quick notes");
        chooser.setInitialFileName("aura-quick-notes.md");
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Markdown (*.md)", "*.md"),
                new FileChooser.ExtensionFilter("Text (*.txt)", "*.txt"));
        java.io.File file = chooser.showSaveDialog(getScene() == null ? null : getScene().getWindow());
        if (file == null) return; // cancelled — no error, no fake success
        try {
            java.nio.file.Files.writeString(file.toPath(), quickNotes.exportMarkdown(),
                    java.nio.charset.StandardCharsets.UTF_8);
            flash(notesStatus, "✓ Exported " + quickNotes.size() + " note(s) to " + file.getName(), "#6ee7b7");
        } catch (java.io.IOException e) {
            flash(notesStatus, "Could not export: " + e.getMessage(), "#fbbf24");
        }
    }

    // ---------------------------------------------------------------- tasks

    private void addTask() {
        if (tasks.add(taskField.getText()) == null) {
            flash(tasksStatus, "Type a task first.", "#fbbf24");
            return;
        }
        tasks.save();
        taskField.clear();
        rebuildTasks();
    }

    private void rebuildTasks() {
        tasksList.getChildren().clear();
        List<TasksStore.Task> all = tasks.all();
        int done = tasks.doneCount();
        tasksCounter.setText(all.isEmpty() ? "" : done + " of " + all.size() + " done");
        if (all.isEmpty()) {
            Label empty = new Label("No tasks yet — add one above.");
            empty.setFont(Font.font("Segoe UI", 13));
            empty.setTextFill(Color.web("#94a3b8"));
            tasksList.getChildren().add(empty);
            return;
        }
        for (TasksStore.Task t : all) {
            CheckBox box = new CheckBox();
            box.setSelected(t.done());
            Label text = new Label(t.text());
            text.setFont(Font.font("Segoe UI", 13));
            text.setTextFill(Color.web(t.done() ? "#94a3b8" : "#e2e8f0"));
            text.setWrapText(true);
            HBox.setHgrow(text, Priority.ALWAYS);
            Button del = new Button("✕");
            del.setStyle(BTN);
            box.setOnAction(e -> {
                tasks.setDone(t.id(), box.isSelected());
                tasks.save();
                rebuildTasks();
            });
            del.setOnAction(e -> {
                tasks.remove(t.id());
                tasks.save();
                rebuildTasks();
            });
            HBox row = new HBox(10, box, text, del);
            row.setAlignment(Pos.CENTER_LEFT);
            tasksList.getChildren().add(row);
        }
    }

    // ----------------------------------------------------------- moment pins

    private void rebuildPins() {
        pinsList.getChildren().clear();
        List<MomentPinsStore.Pin> all = pins.all();
        if (all.isEmpty()) {
            Label empty = new Label("No pins yet — press 📌 Pin on Now Playing while a song plays "
                    + "to mark a moment worth returning to.");
            empty.setFont(Font.font("Segoe UI", 13));
            empty.setTextFill(Color.web("#94a3b8"));
            empty.setWrapText(true);
            pinsList.getChildren().add(empty);
            return;
        }
        for (MomentPinsStore.Pin p : all) {
            String pos = PlayerView.formatTime(Duration.seconds(p.seconds()));
            Label head = new Label(p.songTitle() + (p.songTitle().isBlank() ? "" : "  ·  ") + pos);
            head.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 13));
            head.setTextFill(Color.web("#e2e8f0"));
            Label sub = new Label(p.label() == null || p.label().isBlank() ? "pinned " + stamp(p.created()) : p.label());
            sub.setFont(Font.font("Segoe UI", 11));
            sub.setTextFill(Color.web("#94a3b8"));

            Button play = new Button("▶ Play from here");
            play.setStyle(BTN);
            play.setOnAction(e -> playFromPin(p));
            Button del = new Button("✕");
            del.setStyle(BTN);
            del.setOnAction(e -> {
                pins.remove(p.id());
                pins.save();
                rebuildPins();
                flash(pinsStatus, "Pin removed.", "#94a3b8");
            });
            HBox controls = new HBox(6, play, del);
            HBox row = new HBox(10, new VBox(2, head, sub), controls);
            row.setAlignment(Pos.CENTER_LEFT);
            HBox.setHgrow(row, Priority.ALWAYS);
            pinsList.getChildren().add(row);
        }
    }

    /**
     * Jump to a pinned moment. Same song → seek now; another song → play it
     * and seek the moment it is actually ready (one guarded listener, cleaned
     * up on success, on a foreign track, or by a 15s safety timeout).
     */
    private void playFromPin(MomentPinsStore.Pin p) {
        if (p.songId() == null || p.songId().isBlank()) return;
        Duration target = Duration.seconds(p.seconds());
        Song current = service.getCurrentSong();
        if (current != null && p.songId().equals(current.getId())) {
            service.seek(target);
            flash(pinsStatus, "Jumped to " + PlayerView.formatTime(target) + ".", "#6ee7b7");
            return;
        }
        int idx = -1;
        for (int i = 0; i < queue.size(); i++) {
            if (p.songId().equals(queue.get(i).getId())) { idx = i; break; }
        }
        if (idx < 0) {
            flash(pinsStatus, "“" + p.songTitle() + "” is no longer in your queue.", "#fbbf24");
            return;
        }
        clearPendingPinSeek();
        service.playQueue(queue, idx);
        pendingPinSeek = (obs, o, n) -> {
            Song now = service.getCurrentSong();
            boolean targetHere = now != null && p.songId().equals(now.getId());
            if (n == PlaybackState.PLAYING && targetHere) {
                clearPendingPinSeek();
                service.seek(target);
                flash(pinsStatus, "▶ " + p.songTitle() + " from " + PlayerView.formatTime(target) + ".",
                        "#6ee7b7");
            } else if (!targetHere && n != PlaybackState.PREPARING) {
                clearPendingPinSeek(); // another track took over
            }
        };
        service.stateProperty().addListener(pendingPinSeek);
        pendingPinTimeout = new PauseTransition(Duration.seconds(15));
        pendingPinTimeout.setOnFinished(e -> clearPendingPinSeek());
        pendingPinTimeout.play();
        flash(pinsStatus, "Opening “" + p.songTitle() + "”…", "#94a3b8");
    }

    private void clearPendingPinSeek() {
        if (pendingPinSeek != null) {
            service.stateProperty().removeListener(pendingPinSeek);
            pendingPinSeek = null;
        }
        if (pendingPinTimeout != null) {
            pendingPinTimeout.stop();
            pendingPinTimeout = null;
        }
    }

    // ----------------------------------------------------------------- misc

    private void flash(Label target, String text, String color) {
        target.setTextFill(Color.web(color));
        target.setText(text);
        PauseTransition hide = target == notesStatus ? notesHide
                : target == tasksStatus ? tasksHide : pinsHide;
        hide.playFromStart();
    }

    private static String stamp(long millis) {
        if (millis <= 0) return "";
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
    }

    private static int parseMinutes(String text, int fallback) {
        if (text == null) return fallback;
        String digits = text.replaceAll("[^0-9]", "");
        try {
            return digits.isEmpty() ? fallback : Integer.parseInt(digits);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
