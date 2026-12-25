package aura;

import aura.model.Song;
import aura.service.PlaybackService;
import aura.service.PlaylistIo;
import aura.store.PlaylistStore;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.TextInputDialog;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Item 7 — My Library › Playlists: create / rename / delete playlists, add
 * and remove tracks, play them, and share them as {@code .aura-playlist.json}
 * or {@code .m3u} (metadata only — never audio) with import for both
 * formats. All state lives in {@link PlaylistStore} ({@code data/playlists.json});
 * this class is JavaFX view code with no parsing of its own.
 */
public final class PlaylistsPanel extends BorderPane {

    private final PlaybackService playback;
    private final Supplier<List<Song>> candidates;
    private final PlaylistStore store = new PlaylistStore(Path.of("data"));

    private final ListView<String> names = new ListView<>();
    private final ListView<Song> songs = new ListView<>();
    private final Label head = new Label("Select a playlist");
    private final Label status = new Label();

    private final Button newBtn = new Button("New…");
    private final Button renameBtn = new Button("Rename…");
    private final Button deleteBtn = new Button("Delete");
    private final Button addBtn = new Button("Add songs…");
    private final Button playBtn = new Button("Play all");
    private final Button exportJsonBtn = new Button("Export JSON…");
    private final Button exportM3uBtn = new Button("Export M3U…");
    private final Button importBtn = new Button("Import…");

    /**
     * @param playback   the one shared player (Play all / row Play)
     * @param candidates every song the app knows, offered by "Add songs…"
     *                   (catalogue ∪ favourites ∪ history ∪ My Music)
     */
    public PlaylistsPanel(PlaybackService playback, Supplier<List<Song>> candidates) {
        this.playback = playback;
        this.candidates = candidates;
        buildUi();
        refresh();
    }

    /** Live playlist count for My Library's count line. */
    public int count() { return names.getItems().size(); }

    /** Re-read the store (tab switches, after mutations elsewhere). */
    public void refresh() {
        String selected = names.getSelectionModel().getSelectedItem();
        names.getItems().setAll(store.names());
        if (selected != null && names.getItems().contains(selected)) {
            names.getSelectionModel().select(selected);
        } else if (!names.getItems().isEmpty()) {
            names.getSelectionModel().select(0);
        } else {
            loadSelected();
        }
        String warning = store.getWarning();
        if (warning != null) status.setText(warning);
        updateButtons();
    }

    // ------------------------------------------------------------------ ui

    private void buildUi() {
        head.setStyle("-fx-font-size: 15px; -fx-font-weight: bold; -fx-text-fill: white;");
        status.setWrapText(true);
        status.setStyle("-fx-text-fill: #fbbf24; -fx-font-size: 12px;");

        names.setPrefWidth(230);
        Label namesCaption = new Label("Playlists");
        namesCaption.setStyle("-fx-text-fill: #cbd5e1; -fx-font-size: 12px; -fx-font-weight: bold;");
        Label namesPlaceholder = new Label("No playlists yet — create one\nor import a file below.");
        namesPlaceholder.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 12px;");
        names.setPlaceholder(namesPlaceholder);
        HBox mgmt = new HBox(8, newBtn, renameBtn, deleteBtn);
        mgmt.setAlignment(Pos.CENTER_LEFT);
        VBox left = new VBox(8, namesCaption, names, mgmt);
        left.setPadding(new Insets(0, 12, 0, 0));
        left.setPrefWidth(270);
        VBox.setVgrow(names, Priority.ALWAYS);

        songs.setPlaceholder(new Label("No tracks in this playlist yet — use “Add songs…”."));
        songs.getPlaceholder().setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 13px;");
        configureSongCells();

        HBox addRow = new HBox(8, addBtn, playBtn);
        addRow.setAlignment(Pos.CENTER_LEFT);
        HBox shareRow = new HBox(8, exportJsonBtn, exportM3uBtn, importBtn);
        shareRow.setAlignment(Pos.CENTER_LEFT);
        Label shareCaption = new Label("Share (metadata only — never audio files):");
        shareCaption.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 12px;");

        VBox right = new VBox(8, head, songs, addRow, shareCaption, shareRow, status);
        right.setPadding(new Insets(0, 0, 0, 4));
        VBox.setVgrow(songs, Priority.ALWAYS);

        setLeft(left);
        setCenter(right);
        setPadding(new Insets(0));

        names.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> loadSelected());

        newBtn.setOnAction(e -> createPlaylist());
        renameBtn.setOnAction(e -> renamePlaylist());
        deleteBtn.setOnAction(e -> deletePlaylist());
        addBtn.setOnAction(e -> addSongsDialog());
        playBtn.setOnAction(e -> playAll());
        exportJsonBtn.setOnAction(e -> exportJson());
        exportM3uBtn.setOnAction(e -> exportM3U());
        importBtn.setOnAction(e -> importFile());
    }

    private void configureSongCells() {
        songs.setCellFactory(list -> new ListCell<>() {
            private final Label title = new Label();
            private final Label meta = new Label();
            private final Button play = new Button("Play");
            private final Button remove = new Button("Remove");
            private final VBox text = new VBox(2, title, meta);
            private final Region spacer = new Region();
            private final HBox row = new HBox(10, text, spacer, play, remove);
            {
                title.setStyle("-fx-font-weight: bold; -fx-text-fill: #e2e8f0;");
                meta.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 12px;");
                HBox.setHgrow(spacer, Priority.ALWAYS);
                row.setAlignment(Pos.CENTER_LEFT);
                row.setPadding(new Insets(5, 4, 5, 4));
                play.setOnAction(e -> {
                    Song song = getItem();
                    if (song == null) return;
                    playback.playQueue(List.copyOf(songs.getItems()), Math.max(0, getIndex()));
                });
                remove.setOnAction(e -> {
                    Song song = getItem();
                    String name = currentName();
                    if (song == null || name == null) return;
                    if (store.removeSong(name, song.getId())) {
                        status.setText("Removed “" + song.getTitle() + "” from “" + name + "”.");
                    } else {
                        status.setText(store.getWarning() == null ? "Could not remove the track."
                                : store.getWarning());
                    }
                    loadSelected();
                });
            }
            @Override protected void updateItem(Song song, boolean empty) {
                super.updateItem(song, empty);
                if (empty || song == null) { setGraphic(null); return; }
                title.setText(song.getTitle() == null || song.getTitle().isBlank()
                        ? "(untitled track)" : song.getTitle());
                StringBuilder m = new StringBuilder(song.getArtist() == null || song.getArtist().isBlank()
                        ? "Unknown artist" : song.getArtist());
                long ms = song.getDurationMillis();
                if (ms > 0) {
                    long total = ms / 1000;
                    m.append("  •  ").append(total / 60).append(':')
                      .append(String.format("%02d", total % 60));
                }
                meta.setText(m.toString());
                setGraphic(row);
            }
        });
    }

    // ------------------------------------------------------------- actions

    private String currentName() { return names.getSelectionModel().getSelectedItem(); }

    private void loadSelected() {
        String name = currentName();
        if (name == null) {
            songs.getItems().clear();
            head.setText("Select a playlist");
            updateButtons();
            return;
        }
        List<Song> list = store.songs(name);
        songs.getItems().setAll(list);
        head.setText("“" + name + "” — " + list.size() + " track" + (list.size() == 1 ? "" : "s"));
        updateButtons();
    }

    private void updateButtons() {
        boolean has = currentName() != null;
        renameBtn.setDisable(!has);
        deleteBtn.setDisable(!has);
        addBtn.setDisable(!has);
        exportJsonBtn.setDisable(!has);
        exportM3uBtn.setDisable(!has);
        playBtn.setDisable(!has || songs.getItems().isEmpty());
    }

    private void createPlaylist() {
        TextInputDialog dialog = new TextInputDialog();
        dialog.setTitle("New playlist");
        dialog.setHeaderText("Name your new playlist");
        dialog.setContentText("Name:");
        Optional<String> result = dialog.showAndWait();
        if (result.isEmpty()) return;
        String name = result.get().strip();
        if (name.isEmpty()) { status.setText("Playlist name cannot be empty."); return; }
        if (store.create(name)) {
            refresh();
            names.getSelectionModel().select(name);
            status.setText("Created playlist “" + name + "”.");
        } else {
            status.setText(store.getWarning() == null ? "Could not create the playlist."
                    : store.getWarning());
        }
    }

    private void renamePlaylist() {
        String old = currentName();
        if (old == null) return;
        TextInputDialog dialog = new TextInputDialog(old);
        dialog.setTitle("Rename playlist");
        dialog.setHeaderText("Rename “" + old + "”");
        dialog.setContentText("Name:");
        Optional<String> result = dialog.showAndWait();
        if (result.isEmpty()) return;
        String name = result.get().strip();
        if (name.isEmpty()) { status.setText("Playlist name cannot be empty."); return; }
        if (store.rename(old, name)) {
            refresh();
            names.getSelectionModel().select(name);
            status.setText("Renamed to “" + name + "”.");
        } else {
            status.setText(store.getWarning() == null ? "Could not rename the playlist."
                    : store.getWarning());
        }
    }

    private void deletePlaylist() {
        String name = currentName();
        if (name == null) return;
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.setTitle("Delete playlist");
        confirm.setHeaderText("Delete “" + name + "”?");
        confirm.setContentText("Only the playlist is removed — no audio files are touched.");
        Optional<ButtonType> answer = confirm.showAndWait();
        if (answer.isEmpty() || answer.get() != ButtonType.OK) return;
        if (store.delete(name)) {
            status.setText("Deleted playlist “" + name + "”.");
            refresh();
        } else {
            status.setText(store.getWarning() == null ? "Could not delete the playlist."
                    : store.getWarning());
        }
    }

    private void addSongsDialog() {
        String name = currentName();
        if (name == null) { status.setText("Select a playlist first."); return; }
        List<Song> all = candidates.get();
        if (all.isEmpty()) {
            status.setText("There are no songs to add yet — play some music or import files first.");
            return;
        }
        Dialog<List<Song>> dialog = new Dialog<>();
        dialog.setTitle("Add songs to “" + name + "”");
        dialog.setHeaderText("Pick the tracks to add — hold Ctrl (⌘ on Mac) to select several.");
        ListView<Song> picker = new ListView<>();
        picker.getItems().setAll(all);
        picker.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        picker.setPrefSize(480, 380);
        picker.setCellFactory(list -> new ListCell<>() {
            @Override protected void updateItem(Song song, boolean empty) {
                super.updateItem(song, empty);
                setText(empty || song == null ? null
                        : song.getTitle() + "  —  " + (song.getArtist() == null || song.getArtist().isBlank()
                        ? "Unknown artist" : song.getArtist()));
            }
        });
        dialog.getDialogPane().setContent(picker);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dialog.setResultConverter(bt -> bt == ButtonType.OK
                ? new ArrayList<>(picker.getSelectionModel().getSelectedItems()) : null);
        Optional<List<Song>> result = dialog.showAndWait();
        if (result.isEmpty() || result.get() == null) return;
        List<Song> chosen = result.get();
        if (chosen.isEmpty()) { status.setText("No tracks selected."); return; }
        int added = 0;
        for (Song s : chosen) {
            if (store.addSong(name, s)) added++;
        }
        status.setText(added == chosen.size()
                ? "Added " + added + " track" + (added == 1 ? "" : "s") + " to “" + name + "”."
                : "Added " + added + " of " + chosen.size() + " selected — duplicates were skipped.");
        loadSelected();
    }

    private void playAll() {
        String name = currentName();
        if (name == null || songs.getItems().isEmpty()) return;
        playback.playQueue(List.copyOf(songs.getItems()), 0);
        status.setText("Playing “" + name + "”.");
    }

    private void exportJson() {
        String name = currentName();
        if (name == null) { status.setText("Select a playlist first."); return; }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export playlist as AURA JSON");
        chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("AURA playlist (*.aura-playlist.json)", "*.aura-playlist.json"));
        chooser.setInitialFileName(safeFileName(name) + ".aura-playlist.json");
        File target = chooser.showSaveDialog(getScene() == null ? null : getScene().getWindow());
        if (target == null) return;
        try {
            PlaylistIo.exportJson(store, name, target.toPath());
            status.setText("Exported “" + name + "” to " + target.getName() + " ("
                    + songs.getItems().size() + " track metadata records — no audio).");
        } catch (Exception e) {
            status.setText("Could not export: " + e.getMessage());
        }
    }

    private void exportM3U() {
        String name = currentName();
        if (name == null) { status.setText("Select a playlist first."); return; }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export playlist as M3U");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("M3U playlist (*.m3u)", "*.m3u"));
        chooser.setInitialFileName(safeFileName(name) + ".m3u");
        File target = chooser.showSaveDialog(getScene() == null ? null : getScene().getWindow());
        if (target == null) return;
        try {
            PlaylistIo.exportM3U(store.songs(name), name, target.toPath());
            status.setText("Exported “" + name + "” to " + target.getName()
                    + " — each entry points at the file/URL the song already has.");
        } catch (Exception e) {
            status.setText("Could not export: " + e.getMessage());
        }
    }

    private void importFile() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Import a playlist file");
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Playlist files", "*.m3u", "*.m3u8", "*.aura-playlist.json", "*.json"),
                new FileChooser.ExtensionFilter("All files", "*.*"));
        File source = chooser.showOpenDialog(getScene() == null ? null : getScene().getWindow());
        if (source == null) return;
        try {
            PlaylistIo.ImportResult result =
                    PlaylistIo.importFile(source.toPath(), store, candidates.get());
            refresh();
            names.getSelectionModel().select(result.playlistName());
            status.setText(result.summary());
        } catch (Exception e) {
            status.setText("Could not import: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------- helpers

    private static String safeFileName(String name) {
        String cleaned = name.replaceAll("[\\\\/:*?\"<>|]", "_").strip();
        return cleaned.isEmpty() ? "playlist" : cleaned;
    }
}
