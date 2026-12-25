package aura;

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
import aura.model.Song.CacheStatus;
import aura.service.PlaybackService;
import aura.service.PlaybackService.PlaybackState;
import aura.theme.ThemeService;
import aura.ui.PlayerView;
import aura.ui.MoodJourneyView;
import aura.ui.HomeView;
import aura.ui.CompanionDock;
import aura.ui.CompanionView;

/**
 * AURA desktop entry point. Creates the single shared {@link PlaybackService} and
 * {@link ThemeController} and injects them into {@link PlayerView}; no other
 * component creates its own MediaPlayer.
 *
 * <p>Pass {@code --play-first} to auto-play the first queue track shortly after launch.
 */
public class AuraPlayerApp extends Application {

    private PlaybackService playbackService;
    private aura.activity.StudioView studioView;
    private aura.activity.UnwindView unwindView;
    private aura.ui.RelaxView relaxView;
    private aura.ui.CreateView createView;
    private aura.ui.RelaxOverlay relaxOverlay;
    private aura.ui.VisualModeOverlay visualMode;
    private aura.service.BreathingTimer breathingTimer;
    private PlayerView playerView;
    private ThemeService.ThemeController themeController;
    private aura.activity.GalleryStore galleryStore;
    private aura.ui.GalleryView galleryView;
    private aura.store.ListeningStats listeningStats;
    private aura.store.DailyChallenge dailyChallenge;
    private aura.store.MoodGarden moodGarden;
    private javafx.animation.AnimationTimer gardenTicker;
    private aura.service.FocusTimer focusTimer;
    private aura.ui.CompanionDock companionDock;
    private aura.ui.SettingsView settingsView;

    /** Phone preview (Settings): a phone-sized frame around the pages area. */
    private static final String PHONE_FRAME =
            "-fx-background-color: #120d22; -fx-border-color: #a78bfa; -fx-border-width: 2;"
            + " -fx-border-radius: 18; -fx-background-radius: 18;";
    private static final String PHONE_BACKDROP = "-fx-background-color: #04060f;";

    @Override
    public void start(Stage stage) throws Exception {
        // 1) Open-licensed demo catalogue. Tracks download once through the
        // existing cache service and are then reused locally; no database.
        List<Song> queue = new ArrayList<>(aura.catalog.DemoCatalog.songs());

        // Optional: first CLI arg = a real audio file the user wants queued/played
        List<String> params = getParameters().getRaw();
        boolean playFirst = params.contains("--play-first");
        for (String p : params) {
            if (p.startsWith("-")) continue;
            Path f = Path.of(p);
            if (Files.isRegularFile(f)) {
                String fn = f.getFileName().toString();
                String title = fn.contains(".") ? fn.substring(0, fn.lastIndexOf('.')) : fn;
                queue.add(0, Song.builder("cli-" + System.currentTimeMillis(), title)
                        .artist("Local file").localCachePath(f.toAbsolutePath().toString())
                        .sourceFileName(fn).downloadPermitted(true)
                        .cacheStatus(Song.CacheStatus.CACHED).build());
            }
        }

        // Companion Edition (Item 5): Settings live in one local JSON file and
        // are loaded before anything is built, so modes/themes apply from the
        // very first frame. allSongs is the unfiltered catalogue — modes filter
        // the shared queue in place against it (and can restore it).
        aura.store.SettingsStore settings = new aura.store.SettingsStore(Path.of("data"));
        List<Song> allSongs = List.copyOf(queue);
        // Optional demo launch flags (screenshots/scripts): apply to THIS run
        // only — they never rewrite the user's saved settings.json.
        for (String p : params) {
            if (p.startsWith("--mode=")) settings.setModeSilent(p.substring("--mode=".length()));
            if (p.startsWith("--font=")) {
                try {
                    settings.setFontScaleSilent(Double.parseDouble(p.substring("--font=".length())));
                } catch (NumberFormatException ignored) {
                    // A non-numeric --font value keeps the saved scale.
                }
            }
            if (p.equals("--phone")) settings.setPhonePreviewSilent(true);
        }

        // 2) The ONE shared playback engine + theme controller for the whole app
        LocalLibraryStore libraryStore = new LocalLibraryStore(Path.of("data"));
        // Item 6: old favourites/history files predate Song.language/occasion —
        // fill the missing values from the catalogue's own record for the same
        // id before any service loads them (idempotent; corrupt files untouched).
        aura.service.LibraryMigration.fillMissingMetadata(libraryStore, allSongs);
        LibraryService libraryService = new LibraryService(libraryStore);
        RecentlyPlayedService historyService = new RecentlyPlayedService(libraryStore, 20);
        MyMusicService myMusicService = new MyMusicService(libraryStore);
        listeningStats = new aura.store.ListeningStats(Path.of("data"));
        dailyChallenge = new aura.store.DailyChallenge(Path.of("data"));
        moodGarden = new aura.store.MoodGarden(Path.of("data"));
        // Every confirmed playback start feeds My Listening (stats stay on disk only).
        aura.service.PlaybackService.HistoryService recordingHistory = (song, position) -> {
            historyService.recordStartedPlayback(song, position);
            listeningStats.recordPlay(song, System.currentTimeMillis());
            Thread save = new Thread(() -> listeningStats.save(), "aura-stats-save");
            save.setDaemon(true);
            save.start();
            // Mood Garden (Phase 5): every real play plants a seed, once.
            Thread seed = new Thread(() -> moodGarden.plant(song.getId(), song.getThemeKey(),
                    song.getTitle(), java.time.LocalDate.now()), "aura-garden-seed");
            seed.setDaemon(true);
            seed.start();
        };
        PlaybackService.FileAudioCacheService audioCache = new PlaybackService.FileAudioCacheService();
        playbackService = new PlaybackService(audioCache, recordingHistory);
        ThemeService.DefaultThemeService themes = new ThemeService.DefaultThemeService();
        themeController = new ThemeService.ThemeController(themes, playbackService);
        // Settings modes (Item 5): filter the catalogue in place and gate the
        // ONE service — Kids lists only the verified PD subset, Travel lists
        // and plays only what is already downloaded (no network hop).
        java.util.function.Predicate<Song> downloaded = s -> audioCache.getCachedFile(s).isPresent();
        String initialMode = settings.getMode();
        queue.clear();
        queue.addAll(aura.store.SettingsStore.filterFor(initialMode, allSongs, downloaded));
        playbackService.setTrackPolicy(aura.store.SettingsStore.trackPolicy(initialMode, downloaded),
                aura.store.SettingsStore.policyMessage(initialMode));
        audioCache.setOfflineMode(aura.store.SettingsStore.MODE_TRAVEL.equals(initialMode));
        // Optional demo launch: --theme=<key> pins a theme for this run only.
        for (String p : params) {
            if (p.startsWith("--theme=")) {
                String key = p.substring("--theme=".length()).trim();
                java.util.Optional<ThemeService.Theme> t = themes.byKey(key);
                settings.setThemeKeySilent(t.isPresent() ? key : aura.store.SettingsStore.THEME_AUTO);
                t.ifPresent(themeController::setPinnedTheme);
            }
        }
        aura.store.NotesStore notesStore = new aura.store.NotesStore(Path.of("data"));
        galleryStore = new aura.activity.GalleryStore(Path.of("data"));

        // 3) Player UI (reusable view)
        playerView = new PlayerView(playbackService, themeController);
        playerView.setQueue(queue);
        playerView.setLibraryService(libraryService);
        playerView.setNotesStore(notesStore);

        // Companion Edition (Item 1): companion stores + the ONE focus timer
        // shared by the player, the Companion page and the always-on-top Dock.
        aura.store.QuickNotesStore quickNotesStore = new aura.store.QuickNotesStore(Path.of("data"));
        aura.store.TasksStore tasksStore = new aura.store.TasksStore(Path.of("data"));
        aura.store.MomentPinsStore momentPinsStore = new aura.store.MomentPinsStore(Path.of("data"));
        playerView.setMomentPins(momentPinsStore);
        focusTimer = new aura.service.FocusTimer(playbackService, playerView::startMoodMatchedMusic);
        // Item 3: the honest session summary diffs these real counts at stop.
        focusTimer.setLedger(() -> new aura.service.FocusTimer.Ledger() {
            @Override public int notes() { return quickNotesStore.size(); }
            @Override public int tasksDone() { return tasksStore.doneCount(); }
        });

        // 4) Pages (one shared PlaybackService): Home, Player, Library, Relax,
        //    Create, Companion, Insights — the Companion Edition navigation
        //    (Play & Do dissolved: studio → Create, games → Relax › Unwind).
        Runnable[] showPlayer = { () -> { } };
        Runnable[] showHome = { () -> { } };
        Runnable[] showJourney = { () -> { } };
        Runnable[] showLibrary = { () -> { } };
        Runnable[] showGallery = { () -> { } };
        Runnable[] showCompanion = { () -> { } };
        Runnable[] openRelaxMode = { () -> { } };
        Runnable[] openVisualMode = { () -> { } };
        LibraryView libraryView = new LibraryView(libraryService, historyService, playbackService,
                myMusicService, () -> showPlayer[0].run());
        MoodJourneyView journeyView = new MoodJourneyView(queue, playbackService, playerView, () -> showPlayer[0].run());
        breathingTimer = new aura.service.BreathingTimer(playbackService, focusTimer);
        galleryView = new aura.ui.GalleryView(galleryStore);
        studioView = new aura.activity.StudioView(playbackService, themeController);
        studioView.setGalleryStore(galleryStore);
        studioView.setChallenge(dailyChallenge);
        studioView.setOnArtworkSaved(galleryView::refresh);
        unwindView = new aura.activity.UnwindView(playbackService, themeController);
        unwindView.setGarden(moodGarden);
        relaxView = new aura.ui.RelaxView(playbackService, breathingTimer, journeyView, unwindView,
                () -> openRelaxMode[0].run(), () -> openVisualMode[0].run());
        createView = new aura.ui.CreateView(studioView, galleryView);

        // ---- Mood Garden (Phase 5): plants grow with REAL listening time ----
        // One ticker owns growth (not the garden page), so plants grow no
        // matter which screen is open; growth only accrues while PLAYING.
        // An AnimationTimer is deliberate: an INDEFINITE PauseTransition's
        // onFinished never fires per cycle in JavaFX (only on stop()), so a
        // transition ticker would silently never tick.
        final long[] gardenLastNanos = { -1L };
        final long[] gardenAccNanos = { 0L };
        final int[] gardenTicks = {0};
        gardenTicker = new javafx.animation.AnimationTimer() {
            @Override
            public void handle(long now) {
                if (gardenLastNanos[0] < 0) {
                    gardenLastNanos[0] = now;
                    return;
                }
                long dt = now - gardenLastNanos[0];
                gardenLastNanos[0] = now;
                if (playbackService.getState() != PlaybackState.PLAYING) return; // clock runs only with the music
                if (dt > 2_000_000_000L) dt = 2_000_000_000L; // system stall: never credit phantom time
                gardenAccNanos[0] += dt;
                while (gardenAccNanos[0] >= 1_000_000_000L) {
                    gardenAccNanos[0] -= 1_000_000_000L;
                    Song s = playbackService.getCurrentSong();
                    if (s == null || s.getId() == null) continue;
                    if (moodGarden.addListening(s.getId(), 1.0) && ++gardenTicks[0] >= 15) {
                        gardenTicks[0] = 0;
                        Thread save = new Thread(() -> moodGarden.save(), "aura-garden-save");
                        save.setDaemon(true);
                        save.start();
                    }
                }
            }
        };
        gardenTicker.start();
        HomeView homeView = new HomeView(queue, playbackService, playerView,
                () -> showPlayer[0].run(), () -> showJourney[0].run(), () -> showLibrary[0].run(),
                focusTimer, () -> showCompanion[0].run());
        homeView.setLibraryService(libraryService);
        homeView.setStats(listeningStats);
        // Item 3 demo launch flags (session-only): preselect the mood check-in
        // and optionally start its first preset so screenshots are deterministic.
        for (String p : params) {
            if (p.startsWith("--session=")) homeView.preselectMood(p.substring("--session=".length()));
            if (p.startsWith("--sessionstart=")) {
                homeView.preselectMood(p.substring("--sessionstart=".length()));
                homeView.startFirstPreset();
            }
            if (p.startsWith("--sessionstop=")) {
                // Start the first preset and end it at once: the honest
                // "less than a minute" summary appears (screenshots/tests).
                homeView.preselectMood(p.substring("--sessionstop=".length()));
                homeView.startFirstPreset();
                focusTimer.stop();
            }
        }
        aura.ui.ListeningView listeningView = new aura.ui.ListeningView(queue, listeningStats, dailyChallenge);
        // Companion Edition (Item 1): the always-on-top Dock + the Companion page.
        companionDock = new CompanionDock(stage, playbackService, focusTimer,
                quickNotesStore, tasksStore, () -> showCompanion[0].run());
        CompanionView companionView = new CompanionView(playbackService, focusTimer,
                quickNotesStore, tasksStore, momentPinsStore, queue, companionDock);
        playbackService.stateProperty().addListener((obs, o, n) -> {
            if (n == PlaybackState.PLAYING) {
                Platform.runLater(libraryView::refresh);
            }
        });

        // ---- My Listening: real minutes while the music is actually PLAYING ----
        final long[] playingSince = {0L};
        playbackService.stateProperty().addListener((obs, o, n) -> {
            long now = System.currentTimeMillis();
            if (o == PlaybackState.PLAYING && playingSince[0] > 0) {
                listeningStats.addListening(now - playingSince[0]);
            }
            playingSince[0] = n == PlaybackState.PLAYING ? now : 0L;
        });

        // ---- Song Fingerprint: manual button + automatic poster at track end ----
        playerView.setPosterAction(song -> saveFingerprint(song));
        playbackService.setTrackFinishedListener(song -> {
            aura.service.SpectrumRecorder rec = playbackService.getSpectrumRecorder();
            if (!rec.isRenderable() || song == null) return;
            if (song.getId() != null && rec.getSongId() != null && !song.getId().equals(rec.getSongId())) {
                return; // a newer track already started recording
            }
            Thread render = new Thread(() -> {
                String status = saveFingerprint(song);
                Platform.runLater(() -> playerView.showPosterStatus(status));
            }, "aura-fingerprint-auto");
            render.setDaemon(true);
            render.start();
        });

        // ---- Settings (Item 5): the eighth page + live mode application ----
        // A mode change re-filters the shared catalogue in place (every view
        // holds the same list), re-gates the ONE service, and stops the current
        // track only if the new mode forbids it — with a written reason.
        Runnable[] applyAppearance = { () -> { } };
        java.util.function.Function<String, String> modeChanged = mode -> {
            java.util.function.Predicate<Song> policy =
                    aura.store.SettingsStore.trackPolicy(mode, downloaded);
            List<Song> allowed = aura.store.SettingsStore.filterFor(mode, allSongs, downloaded);
            queue.clear();
            queue.addAll(allowed);
            playbackService.setTrackPolicy(policy, aura.store.SettingsStore.policyMessage(mode));
            audioCache.setOfflineMode(aura.store.SettingsStore.MODE_TRAVEL.equals(mode));
            StringBuilder result = new StringBuilder();
            Song current = playbackService.getCurrentSong();
            if (current != null && policy != null && !policy.test(current)) {
                playbackService.stop();
                result.append(" The current track stopped — it isn’t allowed in this mode.");
            }
            playerView.setQueue(queue);
            if (allowed.isEmpty()) {
                homeView.setEmptyHint(switch (mode) {
                    case aura.store.SettingsStore.MODE_TRAVEL -> "Travel Mode: no downloaded tracks yet. "
                            + "Turn Travel Mode off in Settings to browse and stream the full catalogue.";
                    case aura.store.SettingsStore.MODE_KIDS -> "Kids Mode: no public-domain tracks are "
                            + "available yet — AURA never fakes a kids catalogue.";
                    default -> null;
                });
            } else {
                homeView.setEmptyHint(null);
            }
            homeView.refreshCatalogue();
            applyAppearance[0].run(); // Easy Mode restyles nav + font floor
            return "Listing " + allowed.size() + " of " + allSongs.size() + " tracks." + result;
        };
        settingsView = new aura.ui.SettingsView(settings, allSongs, themes, themeController,
                downloaded, modeChanged, () -> applyAppearance[0].run());
        if (settings.getWarning() != null) {
            // A corrupt file was kept for recovery — say so instead of hiding it.
            aura.util.AuraLog.warn("Settings storage: " + settings.getWarning());
        }
        aura.util.AuraLog.info("AURA started — data dir: data/, catalogue: " + allSongs.size() + " tracks");

        javafx.scene.layout.StackPane pages = new javafx.scene.layout.StackPane(
                wrapScroll(homeView), playerView, libraryView, wrapScrollCentered(relaxView),
                wrapScrollCentered(createView), wrapScrollCentered(companionView),
                wrapScroll(listeningView), wrapScrollCentered(settingsView));
        // The pages area must fit the scene exactly: without this, a page's
        // wide content (long labels, the activity button row) inflates the
        // StackPane's minimum size, BorderPane then honours that minimum, and
        // the whole layout shifts right/clips off-screen.
        pages.setMinWidth(0);
        pages.setMinHeight(0);
        for (javafx.scene.Node child : pages.getChildren()) {
            if (child instanceof javafx.scene.layout.Region r) {
                r.setMinWidth(0);
                r.setMinHeight(0);
            }
        }
        Button homeBtn = new Button("Home");
        Button playerBtn = new Button("Player");
        Button libraryBtn = new Button("My Library");
        Button relaxBtn = new Button("Relax");
        Button createBtn = new Button("Create");
        Button companionBtn = new Button("Companion");
        Button insightsBtn = new Button("Insights");
        Button settingsBtn = new Button("Settings");
        settingsBtn.setAccessibleText("Settings: themes, modes, font size, accessibility");
        Button[] navButtons = { homeBtn, playerBtn, libraryBtn, relaxBtn, createBtn,
                companionBtn, insightsBtn, settingsBtn };
        int[] currentPage = { 0 };
        java.util.function.IntConsumer showPage = idx -> {
            currentPage[0] = idx;
            for (int i = 0; i < pages.getChildren().size(); i++) {
                pages.getChildren().get(i).setVisible(i == idx);
            }
            // Easy Mode (Settings) makes every nav target bigger; the styles
            // are re-applied on every navigation, so the change is instant.
            boolean easy = aura.store.SettingsStore.MODE_EASY.equals(settings.getMode());
            String pad = easy ? "14 16 14 16" : "11 14 11 14";
            String size = easy ? "-fx-font-size: 15px;" : "-fx-font-size: 13px;";
            for (int i = 0; i < navButtons.length; i++) {
                boolean active = i == idx;
                navButtons[i].setStyle("-fx-font-weight: bold; -fx-background-radius: 12; -fx-padding: " + pad + ";"
                        + "-fx-background-color: " + (active ? "linear-gradient(to right, #7c5cff, #a78bfa)" : "transparent") + ";"
                        + "-fx-text-fill: " + (active ? "white" : "#d8d1ea") + ";"
                        + "-fx-border-color: " + (active ? "rgba(196,181,253,0.55)" : "transparent") + ";"
                        + "-fx-border-radius: 12; -fx-border-width: 1;"
                        + "-fx-alignment: CENTER_LEFT;" + size + " -fx-cursor: hand;");
            }
            if (idx == 0) {
                homeView.refreshStretch();
                homeView.refreshSessions();
            }
            if (idx == 1) playerView.refreshPins();
            if (idx == 2) libraryView.refresh();
            if (idx == 3) relaxView.refresh();
            if (idx == 4) createView.refresh();
            if (idx == 5) companionView.refresh();
            if (idx == 6) listeningView.refresh();
            if (idx == 7) settingsView.refresh();
            // Leaving a page must stop its AnimationTimers (breathing, stress pond,
            // games, Draw Along pace dot) — no timer outlives the page.
            if (idx != 3) relaxView.stopTransient();
            if (idx != 4) createView.stopTimers();
        };
        showHome[0] = () -> showPage.accept(0);
        showPlayer[0] = () -> showPage.accept(1);
        showJourney[0] = () -> {
            showPage.accept(3);
            relaxView.showSection("journey");
        };
        showLibrary[0] = () -> showPage.accept(2);
        showGallery[0] = () -> {
            showPage.accept(4);
            createView.showSection("artwork");
        };
        showCompanion[0] = () -> showPage.accept(5);
        homeBtn.setOnAction(e -> showPage.accept(0));
        playerBtn.setOnAction(e -> showPage.accept(1));
        libraryBtn.setOnAction(e -> showPage.accept(2));
        relaxBtn.setOnAction(e -> showPage.accept(3));
        createBtn.setOnAction(e -> showPage.accept(4));
        companionBtn.setOnAction(e -> showPage.accept(5));
        insightsBtn.setOnAction(e -> showPage.accept(6));
        settingsBtn.setOnAction(e -> showPage.accept(7));
        // Optional demo launch: --page=home|player|library|relax|create|companion|insights
        // (default home, or player when --play-first is used). Harmless in normal use.
        int startPage = 0;
        for (String p : params) {
            if (p.startsWith("--page=")) {
                startPage = switch (p.substring("--page=".length()).toLowerCase(java.util.Locale.ROOT)) {
                    case "player" -> 1;
                    case "library" -> 2;
                    case "relax", "journey", "breathe", "wind", "stress", "unwind", "scenes" -> 3;
                    case "create", "playdo", "play-do", "do", "studio", "artwork", "drawalong", "gallery" -> 4;
                    case "companion", "notes", "tasks" -> 5;
                    case "listening", "stats", "insights" -> 6;
                    case "settings", "prefs", "options" -> 7;
                    default -> 0;
                };
            }
        }
        if (playFirst && startPage == 0 && params.stream().noneMatch(p -> p.startsWith("--page="))) {
            startPage = 1;
        }
        final int initialPage = startPage;
        showPage.accept(initialPage);
        // Optional demo launch: --section=<key> opens one Relax/Create section
        // (journey|breathe|wind|stress|unwind / sketch|along|artwork) — used for
        // screenshots and the demo script; harmless in normal use.
        for (String p : params) {
            if (p.startsWith("--section=")) {
                String key = p.substring("--section=".length()).toLowerCase(java.util.Locale.ROOT);
                switch (key) {
                    case "journey", "breathe", "wind", "stress", "unwind", "scenes" -> {
                        showPage.accept(3);
                        relaxView.showSection(key);
                    }
                    case "sketch", "along", "artwork" -> {
                        showPage.accept(4);
                        createView.showSection(key);
                    }
                    default -> { }
                }
            }
        }
        // Old alias: --page=gallery meant My Artwork (now Create › artwork).
        for (String p : params) {
            if (p.equals("--page=gallery")) createView.showSection("artwork");
        }
        // Optional demo launch: --relaxmode opens the near-black Relax mode.
        // The overlay is created later in this method, so remember the request
        // and honour it right after relaxOverlay exists.
        boolean[] relaxModeRequested = { false };
        for (String p : params) {
            if (p.equals("--relaxmode")) {
                showPage.accept(3);
                relaxView.showSection("breathe");
                relaxModeRequested[0] = true;
            }
        }
        // Optional demo launch: --visual[=scene] opens the fullscreen Visual
        // Mode on Relax › Scenes (screenshots/demo script; never persisted).
        boolean[] visualRequested = { false };
        String[] visualScene = { aura.service.AmbientScenes.ALL.get(0).id() };
        for (String p : params) {
            if (p.equals("--visual") || p.startsWith("--visual=")) {
                showPage.accept(3);
                relaxView.showSection("scenes");
                visualRequested[0] = true;
                if (p.startsWith("--visual=")) visualScene[0] = p.substring("--visual=".length());
            }
        }
        // Optional demo launch: --activity=along opens Draw Along on Create
        // (used for screenshots/the demo script; harmless in normal use).
        for (String p : params) {
            if (p.equals("--activity=along")) {
                showPage.accept(4);
                createView.showSection("along");
            }
        }
        // Optional demo launch: --game=beat|ripple|garden|memory opens a game
        // on Relax › Unwind (screenshots/demo script; harmless in normal use).
        for (String p : params) {
            if (p.startsWith("--game=")) {
                showPage.accept(3);
                relaxView.showSection("unwind");
                unwindView.openGame(p.substring("--game=".length()));
            }
        }
        // Optional demo launch: --import=<path> runs the real My Music import
        // pipeline on that file/folder at launch — the exact code path behind
        // the Import button and drag-and-drop (screenshots/demo script; never
        // persisted as a setting).
        for (String p : params) {
            if (p.startsWith("--import=")) {
                String raw = p.substring("--import=".length());
                if (!raw.isBlank()) {
                    showPage.accept(2);
                    libraryView.importFromFlag(List.of(java.nio.file.Path.of(raw)));
                }
            }
        }
        // Optional demo launch: --journey-demo generates a real journey on
        // Relax › Mood Journey so the step indicator is visible in screenshots.
        for (String p : params) {
            if (p.equals("--journey-demo")) {
                showPage.accept(3);
                relaxView.showSection("journey");
                journeyView.generateJourney();
            }
        }

        Label logo = new Label("AURA");
        logo.setFont(Font.font("Segoe UI", javafx.scene.text.FontWeight.EXTRA_BOLD, 30));
        logo.setTextFill(Color.web("#c4b5fd"));
        Label logoSub = new Label("Your Music. Your Space.");
        logoSub.setFont(Font.font("Segoe UI", javafx.scene.text.FontWeight.SEMI_BOLD, 11));
        logoSub.setTextFill(Color.web("#a89bc4"));
        VBox brand = new VBox(4, logo, logoSub);
        brand.setPadding(new Insets(6, 6, 18, 6));

        // Nav labels with icons (music-app style, grouped)
        homeBtn.setText("\u2302  Home");
        playerBtn.setText("\u266B  Now Playing");
        libraryBtn.setText("\u2630  My Library");
        relaxBtn.setText("\u25CC  Relax");
        createBtn.setText("\u270E  Create");
        companionBtn.setText("\u25CE  Companion");
        insightsBtn.setText("\u266A  Insights");
        settingsBtn.setText("\u2699  Settings");

        Label navMain = new Label("MENU");
        navMain.setFont(Font.font("Segoe UI", javafx.scene.text.FontWeight.BOLD, 10));
        navMain.setTextFill(Color.web("#8f84ad"));
        navMain.setPadding(new Insets(6, 0, 4, 8));
        Label navMore = new Label("MORE");
        navMore.setFont(Font.font("Segoe UI", javafx.scene.text.FontWeight.BOLD, 10));
        navMore.setTextFill(Color.web("#8f84ad"));
        navMore.setPadding(new Insets(10, 0, 4, 8));

        for (Button b : navButtons) {
            b.setMaxWidth(Double.MAX_VALUE);
            b.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
            b.setFont(Font.font("Segoe UI", javafx.scene.text.FontWeight.SEMI_BOLD, 13));
        }

        javafx.scene.layout.Region navSpacer = new javafx.scene.layout.Region();
        VBox.setVgrow(navSpacer, Priority.ALWAYS);

        Label tip = new Label("Music keeps playing\nwhile you explore.");
        tip.setFont(Font.font("Segoe UI", 11));
        tip.setTextFill(Color.web("#a89bc4"));
        tip.setWrapText(true);
        VBox tipBox = new VBox(tip);
        tipBox.setPadding(new Insets(12));
        tipBox.setStyle("-fx-background-color: rgba(167,139,250,0.10); -fx-background-radius: 12;"
                + " -fx-border-color: rgba(167,139,250,0.18); -fx-border-radius: 12;");

        VBox sidebar = new VBox(6, brand, navMain, homeBtn, playerBtn, libraryBtn, relaxBtn,
                new javafx.scene.layout.Region() {{ setMinHeight(4); }}, navMore, createBtn, companionBtn, insightsBtn, settingsBtn,
                navSpacer, tipBox);
        sidebar.setPrefWidth(220);
        sidebar.setMinWidth(220);
        sidebar.setPadding(new Insets(22, 14, 18, 14));
        sidebar.setStyle("-fx-background-color: linear-gradient(to bottom, #1a1430, #120d22);"
                + " -fx-border-color: rgba(167,139,250,0.16); -fx-border-width: 0 1 0 0;");

        BorderPane root = new BorderPane();
        root.setLeft(sidebar);
        // Phone preview (Settings): the pages area becomes a phone-sized frame
        // centred in a darker backdrop; the navigation stays outside it.
        javafx.scene.layout.StackPane centerWrap = new javafx.scene.layout.StackPane(pages);
        root.setCenter(centerWrap);

        // ---- Mini-player: compact transport visible on every page ----
        Label miniTitle = new Label("Nothing playing ? choose a song to start");
        miniTitle.setMaxWidth(360);
        miniTitle.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 13));
        miniTitle.setTextFill(Color.web("#f3eeff"));
        miniTitle.setOnMouseClicked(e -> showPlayer[0].run());
        Button miniPrev = new Button("?");
        Button miniPlay = new Button("?");
        Button miniNext = new Button("?");
        javafx.scene.control.ProgressBar miniProgress = new javafx.scene.control.ProgressBar(0);
        miniProgress.setPrefWidth(260);
        miniProgress.setStyle("-fx-accent: #a78bfa;");
        Label miniTime = new Label("0:00 / 0:00");
        miniTime.setFont(Font.font("Segoe UI", 12));
        miniTime.setTextFill(Color.web("#b8a9d8"));
        String miniBtnStyle = "-fx-background-color: rgba(167,139,250,0.16); -fx-text-fill: #f3eeff;"
                + " -fx-background-radius: 18; -fx-border-radius: 18; -fx-border-color: rgba(167,139,250,0.28);"
                + " -fx-cursor: hand; -fx-font-size: 13; -fx-padding: 6 14 6 14;";
        for (Button b : new Button[]{miniPrev, miniPlay, miniNext}) b.setStyle(miniBtnStyle);
        miniPlay.setMinWidth(74);
        miniPlay.setStyle("-fx-background-color: linear-gradient(to right, #7c5cff, #a78bfa); -fx-text-fill: white;"
                + " -fx-background-radius: 18; -fx-border-radius: 18; -fx-border-color: rgba(196,181,253,0.45);"
                + " -fx-cursor: hand; -fx-font-size: 13; -fx-padding: 6 18 6 18; -fx-font-weight: bold;");
        HBox mini = new HBox(12, miniTitle, miniPrev, miniPlay, miniNext, miniProgress, miniTime);
        mini.setAlignment(javafx.geometry.Pos.CENTER);
        mini.setPadding(new Insets(10, 18, 10, 18));
        mini.setStyle("-fx-background-color: linear-gradient(to right, #1a1430, #17122a);"
                + " -fx-border-color: rgba(167,139,250,0.22); -fx-border-width: 1 0 0 0;");
        HBox.setHgrow(miniTitle, Priority.ALWAYS);
        miniPrev.setOnAction(e -> playbackService.prev());
        miniNext.setOnAction(e -> playbackService.next());
        miniPlay.setOnAction(e -> playbackService.togglePlayPause());

        playbackService.currentSongProperty().addListener((obs, o, n) -> miniTitle.setText(
                n == null ? "Nothing playing — choose a song to start"
                        : n.getTitle() + (n.getArtist() == null || n.getArtist().isBlank() ? "" : " — " + n.getArtist())));
        playbackService.stateProperty().addListener((obs, o, n) ->
                miniPlay.setText(n == PlaybackState.PLAYING ? "⏸" : "▶"));
        Runnable updateMiniProgress = () -> {
            Duration dur = playbackService.durationProperty().get();
            Duration cur = playbackService.currentTimeProperty().get();
            double total = dur == null || dur.equals(Duration.UNKNOWN) ? 0 : Math.max(0, dur.toSeconds());
            double pos = cur == null ? 0 : Math.max(0, cur.toSeconds());
            miniProgress.setProgress(total > 0 ? Math.min(1, pos / total) : 0);
            miniTime.setText(mss(pos) + " / " + mss(total));
        };
        playbackService.currentTimeProperty().addListener((obs, o, n) -> updateMiniProgress.run());
        playbackService.durationProperty().addListener((obs, o, n) -> updateMiniProgress.run());

        Label footer = new Label("AURA  •  Your Music. Your Space. Your Experience.");
        footer.setFont(Font.font("Segoe UI", 11));
        footer.setTextFill(Color.web("#b8a9d8"));
        footer.setAlignment(javafx.geometry.Pos.CENTER);
        VBox footerBox = new VBox(footer);
        footerBox.setAlignment(javafx.geometry.Pos.CENTER);
        footerBox.setPadding(new Insets(2, 0, 8, 0));
        root.setBottom(new VBox(mini, footerBox));
        root.setStyle("-fx-background-color: linear-gradient(to bottom, #120d22, #0b0816);");

        // ---- Near-black Relax mode: full-window overlay above everything ----
        relaxOverlay = new aura.ui.RelaxOverlay(playbackService, breathingTimer);
        openRelaxMode[0] = relaxOverlay::show;
        // ---- Visual Mode (Item 4): fullscreen ambient scene overlay ----
        visualMode = new aura.ui.VisualModeOverlay(playbackService, stage);
        openVisualMode[0] = () -> {
            relaxView.suspendScenes(); // only one scene timer runs at a time
            visualMode.show(relaxView.sceneId());
        };
        visualMode.setOnHidden(() -> relaxView.refresh()); // preview resumes
        javafx.scene.layout.StackPane appRoot =
                new javafx.scene.layout.StackPane(root, relaxOverlay, visualMode);

        // Apply theme colors to the app background (mood-based / pinned theme).
        Runnable applyThemeBackground = () -> {
            ThemeService.Theme t = themeController.getCurrentTheme();
            if (t == null) t = themes.defaultTheme();
            String top = toWeb(t.getTopColor());
            String mid = toWeb(t.getMidColor());
            String bot = toWeb(t.getBottomColor());
            root.setStyle("-fx-background-color: linear-gradient(to bottom, " + top + ", " + mid + ", " + bot + ");");
            appRoot.setStyle("-fx-background-color: " + top + ";");
        };
        themeController.currentThemeProperty().addListener((obs, o, n) -> applyThemeBackground.run());
        applyThemeBackground.run();

        Scene scene = new Scene(appRoot, 1180, 760);
        appRoot.setStyle("-fx-background-color: #0b0816;");
        // --relaxmode: the scene exists now, so the overlay can register its
        // Esc filter and open (deferred from the flag loop above).
        if (relaxModeRequested[0]) relaxOverlay.show();
        // --visual[=scene]: same deferral for the fullscreen Visual Mode.
        if (visualRequested[0]) {
            relaxView.suspendScenes();
            visualMode.show(visualScene[0]);
        }

        // ---- Settings (Item 5): font zoom, phone preview, reduce motion ----
        // Font scale zooms text and layout TOGETHER: root is laid out at
        // sceneSize/scale and rendered at `scale`, so the window never changes
        // size while bigger text reflows the pages instead of clipping them.
        final Runnable fitRoot = () -> {
            double s = settings.effectiveFontScale();
            root.setScaleX(s);
            root.setScaleY(s);
            double w = scene.getWidth() / s;
            double h = scene.getHeight() / s;
            root.setMinSize(w, h);
            root.setPrefSize(w, h);
            root.setMaxSize(w, h);
        };
        applyAppearance[0] = () -> {
            fitRoot.run();
            showPage.accept(currentPage[0]); // Easy Mode: restyle the nav buttons
            if (settings.isPhonePreview()) {
                // Explicit min overrides the children's computed min-width,
                // so the frame really is phone-wide; the clip keeps any wider
                // child from bleeding outside it.
                pages.setMinSize(0, 0);
                pages.setMaxSize(390, 844);
                javafx.scene.shape.Rectangle clip = new javafx.scene.shape.Rectangle();
                clip.widthProperty().bind(pages.widthProperty());
                clip.heightProperty().bind(pages.heightProperty());
                clip.setArcWidth(36);
                clip.setArcHeight(36);
                pages.setClip(clip);
                pages.setStyle(PHONE_FRAME);
                centerWrap.setStyle(PHONE_BACKDROP);
            } else {
                pages.setMinSize(0, 0);
                pages.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
                pages.setClip(null);
                pages.setStyle("");
                centerWrap.setStyle("");
            }
            playerView.setReduceMotion(settings.isReduceMotion());
            relaxOverlay.setReduceMotion(settings::isReduceMotion);
            relaxView.setSceneMotion(settings::isReduceMotion);
            visualMode.setReduceMotion(settings::isReduceMotion);
            visualMode.refreshMotion();
        };
        scene.widthProperty().addListener((obs, o, n) -> fitRoot.run());
        scene.heightProperty().addListener((obs, o, n) -> fitRoot.run());
        applyAppearance[0].run();

        // ---- Keyboard shortcuts (documented in the README) ----
        // Space = play/pause (ignored while typing or when a button has focus),
        // Ctrl+←/→ = prev/next, Ctrl+↑/↓ = volume, Ctrl+S = shuffle,
        // Ctrl+T = repeat cycle, Ctrl+F = focus the Home search box.
        scene.getAccelerators().put(new javafx.scene.input.KeyCodeCombination(javafx.scene.input.KeyCode.SPACE), () -> {
            javafx.scene.Node focus = scene.getFocusOwner();
            if (focus instanceof TextInputControl || focus instanceof javafx.scene.control.ButtonBase) return;
            playbackService.togglePlayPause();
        });
        scene.getAccelerators().put(new javafx.scene.input.KeyCodeCombination(javafx.scene.input.KeyCode.RIGHT,
                javafx.scene.input.KeyCombination.CONTROL_DOWN), () -> playbackService.next());
        scene.getAccelerators().put(new javafx.scene.input.KeyCodeCombination(javafx.scene.input.KeyCode.LEFT,
                javafx.scene.input.KeyCombination.CONTROL_DOWN), () -> playbackService.prev());
        scene.getAccelerators().put(new javafx.scene.input.KeyCodeCombination(javafx.scene.input.KeyCode.UP,
                javafx.scene.input.KeyCombination.CONTROL_DOWN),
                () -> playbackService.setVolume(playbackService.getVolume() + 0.05));
        scene.getAccelerators().put(new javafx.scene.input.KeyCodeCombination(javafx.scene.input.KeyCode.DOWN,
                javafx.scene.input.KeyCombination.CONTROL_DOWN),
                () -> playbackService.setVolume(playbackService.getVolume() - 0.05));
        scene.getAccelerators().put(new javafx.scene.input.KeyCodeCombination(javafx.scene.input.KeyCode.S,
                javafx.scene.input.KeyCombination.CONTROL_DOWN),
                () -> playbackService.setShuffle(!playbackService.isShuffle()));
        scene.getAccelerators().put(new javafx.scene.input.KeyCodeCombination(javafx.scene.input.KeyCode.T,
                javafx.scene.input.KeyCombination.CONTROL_DOWN),
                () -> playbackService.cycleRepeat());
        scene.getAccelerators().put(new javafx.scene.input.KeyCodeCombination(javafx.scene.input.KeyCode.F,
                javafx.scene.input.KeyCombination.CONTROL_DOWN), () -> {
            showHome[0].run();
            Platform.runLater(homeView::focusSearch);
        });
        // Sketch Studio undo/redo (no-op unless the studio is open; text fields keep native undo).
        scene.getAccelerators().put(new javafx.scene.input.KeyCodeCombination(javafx.scene.input.KeyCode.Z,
                javafx.scene.input.KeyCombination.CONTROL_DOWN), () -> {
            if (scene.getFocusOwner() instanceof TextInputControl) return;
            studioView.undoSketch();
        });
        scene.getAccelerators().put(new javafx.scene.input.KeyCodeCombination(javafx.scene.input.KeyCode.Y,
                javafx.scene.input.KeyCombination.CONTROL_DOWN), () -> {
            if (scene.getFocusOwner() instanceof TextInputControl) return;
            studioView.redoSketch();
        });
        scene.getAccelerators().put(new javafx.scene.input.KeyCodeCombination(javafx.scene.input.KeyCode.Z,
                javafx.scene.input.KeyCombination.CONTROL_DOWN, javafx.scene.input.KeyCombination.SHIFT_DOWN), () -> {
            if (scene.getFocusOwner() instanceof TextInputControl) return;
            studioView.redoSketch();
        });
        stage.setScene(scene);
        stage.setTitle("AURA — Your Music. Your Space.");
        stage.setMinWidth(860);
        stage.setMinHeight(620);
        stage.centerOnScreen();

        stage.setOnCloseRequest(e -> {
            if (playbackService != null) playbackService.dispose();
            Platform.exit();
        });

        stage.show();
        fitWindowToScreen(stage);
        // Optional demo launch: --dock opens the always-on-top Companion Dock
        // (screenshots/demo script; harmless in normal use).
        for (String p : params) {
            if (p.equals("--dock")) companionDock.show();
        }
        // Startup geometry log (helps diagnose display/DPI issues).
        System.out.println("AURA window " + (int) stage.getWidth() + "x" + (int) stage.getHeight()
                + " at " + (int) stage.getX() + "," + (int) stage.getY()
                + " | scene " + (int) scene.getWidth() + "x" + (int) scene.getHeight()
                + " | screen " + (int) javafx.stage.Screen.getPrimary().getBounds().getWidth()
                + "x" + (int) javafx.stage.Screen.getPrimary().getBounds().getHeight()
                + " scale " + javafx.stage.Screen.getPrimary().getOutputScaleX());

        if (playFirst && playerView.getDisplaySong() != null) {
            Song first = playerView.getDisplaySong();
            Platform.runLater(() -> {
                // Small delay lets the window render in its Default theme first.
                Thread t = new Thread(() -> {
                    try { Thread.sleep(900); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
                    Platform.runLater(() -> playbackService.play(first));
                }, "aura-demo-autostart");
                t.setDaemon(true);
                t.start();
            });
        }
    }

    /**
     * Song Fingerprint (Phase 4): render a poster from the spectrum that was
     * actually recorded for this track and store it in My Artwork. Always runs
     * off the FX thread (called by PlayerView's button worker and by the
     * automatic end-of-track renderer).
     */
    private String saveFingerprint(Song song) {
        aura.service.SpectrumRecorder rec = playbackService.getSpectrumRecorder();
        if (!rec.isRenderable()) return "Not enough spectrum recorded for a poster yet.";
        ThemeService.Theme theme = themeController.getCurrentTheme();
        String mood = song.getMoods() != null && !song.getMoods().isEmpty()
                ? song.getMoods().get(0)
                : (theme == null ? "AURA" : theme.getDisplayName());
        try {
            Path file = aura.activity.FingerprintPoster.save(
                    song, mood, java.time.LocalDate.now(), rec.columns(), palette(theme), galleryStore);
            Platform.runLater(galleryView::refresh);
            return "✓ Saved " + file.getFileName() + " — see My Artwork.";
        } catch (IOException e) {
            return "Could not save the poster: " + e.getMessage();
        }
    }

    /** {top, mid, bottom, accent} ARGB ints from the active theme. */
    private static int[] palette(ThemeService.Theme theme) {
        if (theme == null) return new int[]{0xFF0B1026, 0xFF111A3D, 0xFF0B1026, 0xFF22D3EE};
        return new int[]{argb(theme.getTopColor()), argb(theme.getMidColor()),
                argb(theme.getBottomColor()), argb(theme.getAccentColor())};
    }

    private static int argb(Color c) {
        if (c == null) return 0xFF22D3EE;
        return 0xFF000000
                | ((int) Math.round(c.getRed() * 255) << 16)
                | ((int) Math.round(c.getGreen() * 255) << 8)
                | (int) Math.round(c.getBlue() * 255);
    }

    /** Transparent scroll shell for pages that outgrow the window (Home + Stretch Me). */
    private static javafx.scene.control.ScrollPane wrapScroll(javafx.scene.Node content) {
        javafx.scene.control.ScrollPane scroller = new javafx.scene.control.ScrollPane(content);
        // A ScrollPane's min size tracks its content, so a tall page (My Listening)
        // would refuse to shrink inside the pages StackPane: the StackPane then
        // centres the oversized pane and clips the page's heading off the top.
        scroller.setMinWidth(0);
        scroller.setMinHeight(0);
        scroller.setFitToWidth(true);
        scroller.setHbarPolicy(javafx.scene.control.ScrollPane.ScrollBarPolicy.NEVER);
        scroller.setVbarPolicy(javafx.scene.control.ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroller.setStyle("-fx-background-color: transparent; -fx-background: transparent; -fx-border-width: 0;");
        return scroller;
    }

    /**
     * Same shell, but keeps a width-capped page centred. ScrollPane has no
     * alignment API, so a StackPane inside it reproduces exactly what the
     * outer StackPane used to do: stretch to the viewport, centre the
     * page's capped 860px width, and scroll vertically only when needed.
     */
    private static javafx.scene.control.ScrollPane wrapScrollCentered(javafx.scene.Node content) {
        javafx.scene.layout.StackPane centered = new javafx.scene.layout.StackPane(content);
        centered.setAlignment(javafx.geometry.Pos.TOP_CENTER);
        centered.setMinWidth(0);
        centered.setMinHeight(0);
        return wrapScroll(centered);
    }

    /**
     * Keep the whole window on the current display. On high-DPI screens the
     * OS surface is {@code outputScale ×} the JavaFX unit size, so a window
     * that fits in units can still spill off the physical screen (this
     * machine: 1.25 scale made 980×730 need 1242×960 physical pixels on a
     * 1536×864 display, cutting off the mini-player and part of the card).
     * Shrinks and re-centres only when it actually overflows; a normal
     * 100% display is untouched.
     */
    private static void fitWindowToScreen(javafx.stage.Stage stage) {
        javafx.stage.Screen screen = javafx.stage.Screen.getPrimary();
        javafx.geometry.Rectangle2D vis = screen.getVisualBounds();
        // Screen bounds and Stage coordinates share one coordinate system — no
        // scale conversion (only physical-pixel math needs outputScale).
        double maxW = vis.getWidth();
        double maxH = vis.getHeight();
        double w = Math.max(stage.getMinWidth(), Math.min(stage.getWidth(), maxW));
        double h = Math.max(stage.getMinHeight(), Math.min(stage.getHeight(), maxH));
        boolean overflow = w < stage.getWidth() - 1 || h < stage.getHeight() - 1;
        if (!overflow) return;
        stage.setWidth(w);
        stage.setHeight(h);
        stage.setX(vis.getMinX() + Math.max(0, (maxW - w) / 2));
        stage.setY(vis.getMinY() + Math.max(0, (maxH - h) / 2));
    }

    /** m:ss for the mini-player time readout. */
    private static String mss(double seconds) {
        long s = Math.max(0, (long) seconds);
        return (s / 60) + ":" + String.format("%02d", s % 60);
    }

    @Override
    public void stop() {
        if (gardenTicker != null) gardenTicker.stop(); // no timer outlives the window
        if (relaxOverlay != null) relaxOverlay.dispose(); // stops auto-hide, leaves near-black mode
        if (visualMode != null) visualMode.dispose(); // stops the scene timer, leaves fullscreen
        if (relaxView != null) relaxView.stopTransient(); // breathing restores the volume, games stop
        if (createView != null) createView.stopTimers(); // Draw Along pace dot stops
        if (breathingTimer != null) breathingTimer.dispose();
        if (focusTimer != null) focusTimer.dispose(); // stops the focus ticker while the service still lives
        if (companionDock != null) companionDock.dispose(); // the dock never outlives the window
        if (playbackService != null) playbackService.dispose(); // final state change flushes listening time
        if (playerView != null) playerView.dispose();
        if (listeningStats != null) listeningStats.save(); // My Listening persists on exit
        if (moodGarden != null) moodGarden.save(); // Mood Garden persists on exit
    }

    private static String toWeb(Color c) {
        return String.format("#%02x%02x%02x", Math.round(c.getRed()*255), Math.round(c.getGreen()*255), Math.round(c.getBlue()*255));
    }

    public static void main(String[] args) {
        launch(args);
    }
}




