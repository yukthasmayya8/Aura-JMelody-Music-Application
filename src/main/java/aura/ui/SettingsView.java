package aura.ui;

import aura.model.Song;
import aura.service.Credits;
import aura.store.SettingsStore;
import aura.theme.ThemeService.DefaultThemeService;
import aura.theme.ThemeService.Theme;
import aura.theme.ThemeService.ThemeController;
import aura.util.AuraLog;
import aura.util.DataBackup;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.TextArea;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Settings (Item 5) — the eighth page of the Companion Edition navigation.
 *
 * <p>Everything on this page is real and wired: the eight theme swatches pin
 * (or unpin) the visual theme on the one shared ThemeController; the four
 * mode chips re-filter the shared catalogue and gate the one PlaybackService
 * (Kids = verified public-domain subset, Travel = already-downloaded only);
 * the font slider zooms text and layout together; Reduce motion and Phone
 * preview toggle live. Every change saves to {@code data/settings.json}
 * immediately — nothing here is decorative, nothing is uploaded.
 *
 * <p>Pure JavaFX over {@link SettingsStore} policy; the store's static
 * helpers are unit-tested without a UI.
 */
public final class SettingsView extends VBox {

    private static final String CARD =
            "-fx-background-color: rgba(255,255,255,0.05); -fx-background-radius: 14; -fx-padding: 16 18 16 18;";
    private static final String HINT_FILL = "#94a3b8";

    private final SettingsStore settings;
    private final List<Song> allSongs;
    private final DefaultThemeService themes;
    private final ThemeController themeController;
    private final Predicate<Song> downloaded;
    private final Function<String, String> onModeChanged;
    private final Runnable onAppearance;

    private final Map<String, Button> themeButtons = new LinkedHashMap<>();
    private final Map<String, Button> modeButtons = new LinkedHashMap<>();
    private final Label themeStatus = hint("");
    private final Label modeDesc = hint("");
    private final Label modeResult = hint("");
    private final Label tracksLabel = hint("");
    private final Label fontLabel = new Label();
    private final Slider fontSlider = new Slider(
            SettingsStore.FONT_MIN, SettingsStore.FONT_MAX, 1.0);
    private final CheckBox reduceMotionBox = new CheckBox();
    private final CheckBox phonePreviewBox = new CheckBox();
    private final Label backupStatus = hint("");

    public SettingsView(SettingsStore settings, List<Song> allSongs,
                        DefaultThemeService themes, ThemeController themeController,
                        Predicate<Song> downloaded,
                        Function<String, String> onModeChanged, Runnable onAppearance) {
        this.settings = settings;
        this.allSongs = allSongs == null ? List.of() : allSongs;
        this.themes = themes;
        this.themeController = themeController;
        this.downloaded = downloaded == null ? s -> false : downloaded;
        this.onModeChanged = onModeChanged == null ? m -> "" : onModeChanged;
        this.onAppearance = onAppearance == null ? () -> { } : onAppearance;
        build();
        refresh();
    }

    // ------------------------------------------------------------------ layout

    private void build() {
        Label title = new Label("Settings");
        title.setFont(Font.font("Segoe UI", FontWeight.EXTRA_BOLD, 26));
        title.setTextFill(Color.WHITE);

        Label intro = new Label("These choices live in data/settings.json on this device — "
                + "no account, no upload, no telemetry. Themes follow the song unless you pin one.");
        intro.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 13));
        intro.setTextFill(Color.web("#6ee7b7"));
        intro.setWrapText(true);
        intro.setMaxWidth(820);

        getChildren().addAll(title, intro, themeCard(), modeCard(), fontCard(),
                accessibilityCard(), phoneCard(), aboutCard(), backupCard(), creditsCard(), footerNote());
        setSpacing(14);
        setPadding(new Insets(20, 26, 22, 26));
        setMaxWidth(940);
        setAlignment(Pos.TOP_CENTER);
    }

    /** Appearance: eight swatches — Auto (follows the song) + seven themes. */
    private VBox themeCard() {
        Label head = sectionTitle("Appearance · theme");
        Label sub = hint("Auto lets the theme follow what is playing; picking a swatch pins it.");
        FlowPane row = new FlowPane(10, 10);
        for (String key : new String[]{"auto", "default", "light", "sunset", "ocean", "rose", "forest",
                "calm", "classical", "focus", "happy", "energetic", "pop"}) {
            Button b = swatchButton(key);
            themeButtons.put(key, b);
            row.getChildren().add(b);
        }
        row.setMaxWidth(860);
        VBox card = new VBox(10, head, sub, row, themeStatus);
        card.setStyle(CARD);
        return card;
    }

    private Button swatchButton(String key) {
        boolean auto = SettingsStore.THEME_AUTO.equals(key);
        Theme t = auto ? themes.defaultTheme() : themes.byKey(key).orElse(themes.defaultTheme());
        String label = auto ? "Auto" : t.getDisplayName();
        Button b = new Button(label);
        // 84px keeps all eight swatches on one row at the default window
        // (FlowPane wraps gracefully at smaller widths).
        b.setPrefWidth(84);
        b.setMaxWidth(84);
        b.setPrefHeight(54);
        b.setStyle(swatchStyle(t, false));
        b.setOnAction(e -> selectTheme(key));
        b.setAccessibleText(auto
                ? "Theme: Auto, follows the song"
                : "Pin the " + label + " theme");
        return b;
    }

    private static String swatchStyle(Theme t, boolean selected) {
        String border = selected ? "#a78bfa" : "transparent";
        return "-fx-background-color: linear-gradient(from 0% 0% to 100% 100%, "
                + hex(t.getTopColor()) + " 0%, " + hex(t.getMidColor()) + " 55%, "
                + hex(t.getBottomColor()) + " 100%);"
                + " -fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 11;"
                + " -fx-background-radius: 10; -fx-cursor: hand; -fx-padding: 8 10 8 10;"
                + " -fx-border-color: " + border + "; -fx-border-width: 3; -fx-border-radius: 10;";
    }

    private void selectTheme(String key) {
        settings.setThemeKey(key);
        if (SettingsStore.THEME_AUTO.equals(key)) {
            themeController.setPinnedTheme(null);
        } else {
            themeController.setPinnedTheme(themes.byKey(key).orElse(null));
        }
        refreshTheme();
    }

    /** Modes: Normal / Easy / Kids / Travel — exactly one at a time. */
    private VBox modeCard() {
        Label head = sectionTitle("Mode");
        HBox chips = new HBox(8);
        for (String mode : new String[]{SettingsStore.MODE_NORMAL, SettingsStore.MODE_EASY,
                SettingsStore.MODE_KIDS, SettingsStore.MODE_TRAVEL}) {
            Button b = new Button(displayMode(mode));
            b.setOnAction(e -> {
                settings.setMode(mode);
                String result = onModeChanged.apply(mode);
                refreshModes();
                modeResult.setText(result == null ? "" : result);
            });
            b.setAccessibleText("Switch to " + displayMode(mode) + " Mode");
            modeButtons.put(mode, b);
            chips.getChildren().add(b);
        }
        chips.setAlignment(Pos.CENTER_LEFT);
        VBox card = new VBox(10, head, chips, modeDesc, tracksLabel, modeResult);
        card.setStyle(CARD);
        return card;
    }

    private VBox fontCard() {
        Label head = sectionTitle("Font size");
        fontSlider.setShowTickLabels(true);
        fontSlider.setShowTickMarks(true);
        fontSlider.setMajorTickUnit(0.1);
        fontSlider.setBlockIncrement(0.05);
        fontSlider.setPrefWidth(360);
        fontSlider.setStyle("-fx-accent: #a78bfa;");
        fontSlider.valueProperty().addListener((obs, o, n) -> {
            settings.setFontScale(n.doubleValue());
            refreshFont();
            onAppearance.run();
        });
        fontLabel.setFont(Font.font("Segoe UI", FontWeight.BOLD, 13));
        fontLabel.setTextFill(Color.web("#a78bfa"));
        Label sub = hint("Zooms text and layout together (80%–150%); the window itself keeps its size, "
                + "so pages reflow rather than clip.");
        HBox row = new HBox(16, fontSlider, fontLabel);
        row.setAlignment(Pos.CENTER_LEFT);
        VBox card = new VBox(10, head, row, sub);
        card.setStyle(CARD);
        return card;
    }

    private VBox accessibilityCard() {
        Label head = sectionTitle("Accessibility");
        reduceMotionBox.setText("Reduce motion — stop decorative fades and the Live Aura animation");
        reduceMotionBox.setStyle("-fx-text-fill: #e2e8f0; -fx-accent: #a78bfa;");
        reduceMotionBox.setFont(Font.font("Segoe UI", 13));
        reduceMotionBox.setSelected(settings.isReduceMotion());
        reduceMotionBox.setOnAction(e -> {
            settings.setReduceMotion(reduceMotionBox.isSelected());
            onAppearance.run();
        });
        Label sub = hint("Breathing guidance and the games keep moving — they are content you asked "
                + "for, not decoration. Theme changes become instant swaps.");
        VBox card = new VBox(10, head, reduceMotionBox, sub);
        card.setStyle(CARD);
        return card;
    }

    private VBox phoneCard() {
        Label head = sectionTitle("Phone preview");
        phonePreviewBox.setText("Preview pages at phone width (390 × 844)");
        phonePreviewBox.setStyle("-fx-text-fill: #e2e8f0; -fx-accent: #a78bfa;");
        phonePreviewBox.setFont(Font.font("Segoe UI", 13));
        phonePreviewBox.setSelected(settings.isPhonePreview());
        phonePreviewBox.setOnAction(e -> {
            settings.setPhonePreview(phonePreviewBox.isSelected());
            onAppearance.run();
        });
        Label sub = hint("Shows how each page reflows inside a phone-sized frame. The window and "
                + "the navigation stay exactly where they are.");
        VBox card = new VBox(10, head, phonePreviewBox, sub);
        card.setStyle(CARD);
        return card;
    }

    /** Item 3: About + the honest disclaimer, one source of truth (AboutText). */
    private VBox aboutCard() {
        Label head = sectionTitle("About");
        Label about = new Label(aura.service.AboutText.VERSION + " — " + aura.service.AboutText.ABOUT);
        about.setFont(Font.font("Segoe UI", 13));
        about.setTextFill(Color.web("#e2e8f0"));
        about.setWrapText(true);
        about.setMaxWidth(820);
        Label disc = new Label(aura.service.AboutText.DISCLAIMER);
        disc.setFont(Font.font("Segoe UI", 12.5));
        disc.setTextFill(Color.web(HINT_FILL));
        disc.setWrapText(true);
        disc.setMaxWidth(820);
        VBox card = new VBox(8, head, about, disc);
        card.setStyle(CARD);
        return card;
    }

    /**
     * Item 9 — backup & restore: zips the real data/ folder to a file the
     * user picks, and restores one back. Both run through
     * {@link DataBackup} (validates before writing, atomic per file); the
     * status line always says what actually happened, counts included.
     */
    private VBox backupCard() {
        Label head = sectionTitle("Backup & restore");
        Label sub = hint("A backup is a plain .zip of this device's data/ folder — "
                + "favourites, history, notes, tasks, settings. Nothing is uploaded; "
                + "the file goes wherever you save it.");
        Button exportBtn = new Button("Back up data…");
        exportBtn.setStyle("-fx-background-radius: 10; -fx-padding: 8 14 8 14; -fx-cursor: hand;");
        exportBtn.setOnAction(e -> runExport());
        Button importBtn = new Button("Restore from backup…");
        importBtn.setStyle("-fx-background-radius: 10; -fx-padding: 8 14 8 14; -fx-cursor: hand;");
        importBtn.setOnAction(e -> runRestore());
        HBox row = new HBox(10, exportBtn, importBtn);
        row.setAlignment(Pos.CENTER_LEFT);
        VBox card = new VBox(8, head, sub, row, backupStatus);
        card.setStyle(CARD);
        return card;
    }

    private Window owner() {
        return getScene() == null ? null : getScene().getWindow();
    }

    private void runExport() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Back up AURA data");
        chooser.setInitialFileName("aura-backup.zip");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("AURA backup (*.zip)", "*.zip"));
        Window w = owner();
        if (w == null) { backupStatus.setText("Open the Settings page in the app window first."); return; }
        java.io.File target = chooser.showSaveDialog(w);
        if (target == null) return; // cancelled — say nothing, nothing happened
        try {
            int n = DataBackup.export(Path.of("data"), target.toPath());
            backupStatus.setText("Backed up " + n + " file" + (n == 1 ? "" : "s")
                    + " to " + target.getName() + ".");
            aura.util.AuraLog.info("Backup exported: " + n + " files -> " + target.getName());
        } catch (IOException ex) {
            backupStatus.setText("Backup failed: " + ex.getMessage());
            aura.util.AuraLog.warn("Backup export failed", ex);
        }
    }

    private void runRestore() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Restore AURA data from a backup");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("AURA backup (*.zip)", "*.zip"));
        Window w = owner();
        if (w == null) { backupStatus.setText("Open the Settings page in the app window first."); return; }
        java.io.File source = chooser.showOpenDialog(w);
        if (source == null) return;
        try {
            int n = DataBackup.restore(source.toPath(), Path.of("data"));
            backupStatus.setText("Restored " + n + " file" + (n == 1 ? "" : "s")
                    + " from " + source.getName() + " — restart AURA to see everything reloaded.");
            aura.util.AuraLog.info("Backup restored: " + n + " files from " + source.getName());
        } catch (IOException ex) {
            backupStatus.setText("Restore failed — your current data was left untouched: " + ex.getMessage());
            aura.util.AuraLog.warn("Backup restore failed", ex);
        }
    }

    /** Item 9 — Credits & Licences, generated from the real catalogue data. */
    private VBox creditsCard() {
        Label head = sectionTitle("Credits & licences");
        Label sub = hint("Generated from the licence stored on each track — "
                + "no line here is written by hand.");
        TextArea body = new TextArea(Credits.page(allSongs));
        body.setEditable(false);
        body.setWrapText(true);
        body.setPrefRowCount(9);
        body.setStyle("-fx-background-color: rgba(0,0,0,0.25);"
                + " -fx-control-inner-background: #0e1430; -fx-control-inner-background-color: #0e1430;"
                + " -fx-text-fill: #e2e8f0;"
                + " -fx-font-size: 12.5; -fx-background-radius: 10;");
        VBox card = new VBox(8, head, sub, body);
        card.setStyle(CARD);
        return card;
    }

    private Label footerNote() {
        Label l = new Label("Saved automatically to data/settings.json · nothing leaves this device");
        l.setFont(Font.font("Segoe UI", 11));
        l.setTextFill(Color.web(HINT_FILL));
        return l;
    }

    // ---------------------------------------------------------------- refresh

    /** Called every time the page is shown — counts and states stay honest. */
    public void refresh() {
        refreshTheme();
        refreshModes();
        refreshFont();
        reduceMotionBox.setSelected(settings.isReduceMotion());
        phonePreviewBox.setSelected(settings.isPhonePreview());
    }

    private void refreshTheme() {
        String current = settings.getThemeKey();
        for (Map.Entry<String, Button> e : themeButtons.entrySet()) {
            boolean selected = e.getKey().equals(current);
            boolean auto = SettingsStore.THEME_AUTO.equals(e.getKey());
            Theme t = auto ? themes.defaultTheme() : themes.byKey(e.getKey()).orElse(themes.defaultTheme());
            e.getValue().setStyle(swatchStyle(t, selected));
        }
        if (SettingsStore.THEME_AUTO.equals(current)) {
            themeStatus.setText("Auto — the theme follows whatever is playing.");
        } else {
            Theme t = themes.byKey(current).orElse(themes.defaultTheme());
            themeStatus.setText("Pinned: " + t.getDisplayName()
                    + " — stays even when nothing is playing. Choose Auto to follow the song again.");
        }
    }

    private void refreshModes() {
        String current = settings.getMode();
        for (Map.Entry<String, Button> e : modeButtons.entrySet()) {
            boolean selected = e.getKey().equals(current);
            Button b = e.getValue();
            b.setStyle("-fx-background-radius: 14; -fx-padding: 8 15 8 15; -fx-cursor: hand;"
                    + " -fx-font-weight: bold;"
                    + " -fx-background-color: " + (selected ? "#a78bfa" : "rgba(255,255,255,0.12)") + ";"
                    + " -fx-text-fill: " + (selected ? "#120d22" : "#e2e8f0") + ";");
        }
        modeDesc.setText(switch (current) {
            case SettingsStore.MODE_EASY -> "Bigger navigation buttons and larger text — the font "
                    + "size never drops below 110% while Easy Mode is on.";
            case SettingsStore.MODE_KIDS -> "Public-domain tracks only: AURA lists exactly the "
                    + "PD/CC0 subset its licence metadata verifies — never a pretend kids catalogue.";
            case SettingsStore.MODE_TRAVEL -> "Offline. Only tracks you have already downloaded "
                    + "play; nothing is fetched from the network.";
            default -> "The full catalogue and standard controls.";
        });
        int listed = SettingsStore.countFor(current, allSongs, downloaded);
        tracksLabel.setText(listed + " of " + allSongs.size() + " catalogue tracks listed in this mode.");
    }

    private void refreshFont() {
        double requested = settings.getFontScale();
        double effective = settings.effectiveFontScale();
        String text = Math.round(requested * 100) + "%";
        if (Math.abs(effective - requested) > 0.001) {
            text += "  →  " + Math.round(effective * 100) + "% (Easy Mode floor)";
        }
        fontLabel.setText(text);
    }

    // ---------------------------------------------------------------- helpers

    private static String displayMode(String mode) {
        return switch (mode) {
            case SettingsStore.MODE_EASY -> "Easy";
            case SettingsStore.MODE_KIDS -> "Kids";
            case SettingsStore.MODE_TRAVEL -> "Travel";
            default -> "Normal";
        };
    }

    private static Label sectionTitle(String text) {
        Label l = new Label(text);
        l.setFont(Font.font("Segoe UI", FontWeight.EXTRA_BOLD, 17));
        l.setTextFill(Color.WHITE);
        return l;
    }

    private static Label hint(String text) {
        Label l = new Label(text);
        l.setFont(Font.font("Segoe UI", 12.5));
        l.setTextFill(Color.web(HINT_FILL));
        l.setWrapText(true);
        l.setMaxWidth(820);
        return l;
    }

    private static String hex(Color c) {
        int rgb = ((int) Math.round(c.getRed() * 255) << 16)
                | ((int) Math.round(c.getGreen() * 255) << 8)
                | (int) Math.round(c.getBlue() * 255);
        return String.format("#%06x", rgb);
    }
}

