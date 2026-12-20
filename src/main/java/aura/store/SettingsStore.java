package aura.store;

import aura.model.Song;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Companion Edition settings (Item 5): the single source of truth for the
 * Settings page, persisted to {@code data/settings.json} on this device.
 * Pure file I/O + {@link JsonMini}, no JavaFX — every value is validated on
 * the way in, so a hand-edited or corrupt file can never put the app in a
 * state the UI cannot explain.
 *
 * <p>JSON shape: {@code { "theme", "mode", "fontScale", "reduceMotion",
 * "phonePreview" }}. Unknown theme keys fall back to {@link #THEME_AUTO}
 * (follow the song); unknown modes fall back to {@link #MODE_NORMAL}.
 *
 * <p>This class also owns the two Settings <b>modes</b> as pure policy:
 * {@link #isKidFriendly(Song)} (public-domain catalogue only) and
 * {@link #filterFor(...)} / {@link #trackPolicy(...)} (what a mode lists and
 * what it will let the one shared PlaybackService start).
 */
public final class SettingsStore {

    // ---- appearance: one of these keys, or "auto" (follow the song) ----
    public static final String THEME_AUTO = "auto";
    public static final Set<String> THEME_KEYS = Set.of(
            "auto", "default", "calm", "classical", "focus", "happy", "energetic", "pop");

    // ---- modes (exactly one at a time) ----
    public static final String MODE_NORMAL = "normal";
    public static final String MODE_EASY = "easy";
    public static final String MODE_KIDS = "kids";
    public static final String MODE_TRAVEL = "travel";
    public static final Set<String> MODES = Set.of(MODE_NORMAL, MODE_EASY, MODE_KIDS, MODE_TRAVEL);

    // ---- font scale: a zoom of text + layout, clamped to a sane range ----
    public static final double FONT_MIN = 0.80;
    public static final double FONT_MAX = 1.50;
    /** Easy Mode never lets the effective scale drop below this. */
    public static final double EASY_FONT_FLOOR = 1.10;

    private final Path file;
    private String themeKey = THEME_AUTO;
    private String mode = MODE_NORMAL;
    private double fontScale = 1.0;
    private boolean reduceMotion = false;
    private boolean phonePreview = false;

    private boolean loaded;
    private String warning;

    public SettingsStore(Path dataDir) {
        this.file = dataDir.resolve("settings.json");
    }

    public Path getFile() { return file; }

    /** Non-null when the file could not be read (original kept for recovery). */
    public String getWarning() {
        ensureLoaded();
        return warning;
    }

    // ------------------------------------------------------------------ getters

    /** {@link #THEME_AUTO} or a pinned theme key from {@link #THEME_KEYS}. */
    public synchronized String getThemeKey() {
        ensureLoaded();
        return themeKey;
    }

    /** One of {@link #MODES}. */
    public synchronized String getMode() {
        ensureLoaded();
        return mode;
    }

    /** Requested font scale, clamped to [{@link #FONT_MIN}, {@link #FONT_MAX}]. */
    public synchronized double getFontScale() {
        ensureLoaded();
        return fontScale;
    }

    public synchronized boolean isReduceMotion() {
        ensureLoaded();
        return reduceMotion;
    }

    public synchronized boolean isPhonePreview() {
        ensureLoaded();
        return phonePreview;
    }

    /**
     * The scale actually applied to the app: clamped, and floored at
     * {@link #EASY_FONT_FLOOR} while Easy Mode is on (bigger text is the
     * whole point of Easy Mode, so the slider cannot undo it).
     */
    public synchronized double effectiveFontScale() {
        ensureLoaded();
        double s = Math.max(FONT_MIN, Math.min(FONT_MAX, fontScale));
        if (MODE_EASY.equals(mode) && s < EASY_FONT_FLOOR) s = EASY_FONT_FLOOR;
        return s;
    }

    // ------------------------------------------------------------------ setters

    /** Validated + saved immediately (best effort; see {@link #save()}). */
    public synchronized void setThemeKey(String key) {
        ensureLoaded();
        themeKey = validateTheme(key);
        save();
    }

    /** Session-only theme choice (demo launch flags): applies, never saves. */
    public synchronized void setThemeKeySilent(String key) {
        ensureLoaded();
        themeKey = validateTheme(key);
    }

    private static String validateTheme(String key) {
        String k = key == null ? "" : key.trim().toLowerCase(Locale.ROOT);
        return THEME_KEYS.contains(k) ? k : THEME_AUTO;
    }

    private static String validateMode(String newMode) {
        String m = newMode == null ? "" : newMode.trim().toLowerCase(Locale.ROOT);
        return MODES.contains(m) ? m : MODE_NORMAL;
    }

    public synchronized void setMode(String newMode) {
        ensureLoaded();
        mode = validateMode(newMode);
        save();
    }

    /** Session-only mode change (demo launch flags): applies, never saves. */
    public synchronized void setModeSilent(String newMode) {
        ensureLoaded();
        mode = validateMode(newMode);
    }

    public synchronized void setFontScale(double scale) {
        ensureLoaded();
        fontScale = clampScale(scale);
        save();
    }

    /** Session-only font scale (demo launch flags): applies, never saves. */
    public synchronized void setFontScaleSilent(double scale) {
        ensureLoaded();
        fontScale = clampScale(scale);
    }

    private static double clampScale(double scale) {
        if (Double.isNaN(scale)) return 1.0;
        double s = Math.round(scale * 100.0) / 100.0;
        return Math.max(FONT_MIN, Math.min(FONT_MAX, s));
    }

    public synchronized void setReduceMotion(boolean on) {
        ensureLoaded();
        reduceMotion = on;
        save();
    }

    public synchronized void setPhonePreview(boolean on) {
        ensureLoaded();
        phonePreview = on;
        save();
    }

    /** Session-only phone preview (demo launch flags): applies, never saves. */
    public synchronized void setPhonePreviewSilent(boolean on) {
        ensureLoaded();
        phonePreview = on;
    }

    // -------------------------------------------------------------- mode policy

    /**
     * Kids Mode lists and plays only tracks whose recorded licence is a
     * verified public-domain dedication (Public Domain / Public Domain Mark /
     * CC0). Attribution-only (CC BY) and NC/ND licences are excluded on
     * purpose: the kids catalogue is deliberately the honest PD subset, and
     * the Settings page always shows how many tracks that is.
     */
    public static boolean isKidFriendly(Song song) {
        if (song == null) return false;
        String lic = song.getLicenseAttribution();
        if (lic == null || lic.isBlank()) return false;
        String l = lic.toLowerCase(Locale.ROOT);
        return l.contains("public domain") || l.contains("cc0") || l.contains("pd mark");
    }

    /**
     * The catalogue a mode lists, in order. {@code normal}/{@code easy} keep
     * everything; {@code kids} keeps the PD subset; {@code travel} keeps only
     * tracks already downloaded ({@code downloaded} is evaluated live, so a
     * track cached a moment ago appears immediately).
     */
    public static List<Song> filterFor(String mode, List<Song> all, Predicate<Song> downloaded) {
        List<Song> out = new ArrayList<>();
        if (all == null) return out;
        Predicate<Song> dl = downloaded == null ? s -> false : downloaded;
        for (Song s : all) {
            boolean keep = switch (mode == null ? MODE_NORMAL : mode) {
                case MODE_KIDS -> isKidFriendly(s);
                case MODE_TRAVEL -> dl.test(s);
                default -> true;
            };
            if (keep) out.add(s);
        }
        return out;
    }

    /**
     * What the one shared PlaybackService refuses to start in a mode.
     * {@code null} policy = no gate (normal / easy).
     */
    public static Predicate<Song> trackPolicy(String mode, Predicate<Song> downloaded) {
        Predicate<Song> dl = downloaded == null ? s -> false : downloaded;
        return switch (mode == null ? MODE_NORMAL : mode) {
            case MODE_KIDS -> SettingsStore::isKidFriendly;
            case MODE_TRAVEL -> dl;
            default -> null;
        };
    }

    /** The friendly, non-judgemental message shown when a mode blocks a track. */
    public static String policyMessage(String mode) {
        return switch (mode == null ? MODE_NORMAL : mode) {
            case MODE_KIDS -> "Kids Mode is on — AURA only plays public-domain tracks.";
            case MODE_TRAVEL -> "Travel Mode is on — only tracks you have already downloaded can play.";
            default -> null;
        };
    }

    /** How many songs a mode would list (Settings shows this live). */
    public static int countFor(String mode, List<Song> all, Predicate<Song> downloaded) {
        return filterFor(mode, all, downloaded).size();
    }

    // ------------------------------------------------------------------ persistence

    /** Persist atomically; false + warning on I/O failure. */
    public synchronized boolean save() {
        warning = null;
        try {
            Path dir = file.getParent();
            if (dir != null) Files.createDirectories(dir);
            Map<String, Object> doc = new LinkedHashMap<>();
            doc.put("theme", themeKey);
            doc.put("mode", mode);
            doc.put("fontScale", fontScale);
            doc.put("reduceMotion", reduceMotion);
            doc.put("phonePreview", phonePreview);
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, JsonMini.stringify(doc), StandardCharsets.UTF_8);
            try {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException e) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (Exception e) {
            warning = "Could not save your settings: " + (e.getMessage() == null
                    ? e.getClass().getSimpleName() : e.getMessage());
            return false;
        }
    }

    private void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        warning = null;
        try {
            if (!Files.exists(file)) return;
            String text = Files.readString(file, StandardCharsets.UTF_8);
            if (text.isBlank()) return;
            Object parsed = JsonMini.parse(text);
            if (!(parsed instanceof Map<?, ?> m)) throw new IllegalArgumentException("settings.json is not an object");
            String t = str(m.get("theme"));
            themeKey = t != null && THEME_KEYS.contains(t.toLowerCase(Locale.ROOT))
                    ? t.toLowerCase(Locale.ROOT) : THEME_AUTO;
            String md = str(m.get("mode"));
            mode = md != null && MODES.contains(md.toLowerCase(Locale.ROOT))
                    ? md.toLowerCase(Locale.ROOT) : MODE_NORMAL;
            if (m.get("fontScale") instanceof Number n) setScaleField(n.doubleValue());
            if (m.get("reduceMotion") instanceof Boolean b) reduceMotion = b;
            if (m.get("phonePreview") instanceof Boolean b) phonePreview = b;
        } catch (Exception e) {
            // Never trust a corrupt file: keep it for recovery, start clean.
            warning = "Settings could not be read (" + file.getFileName()
                    + "). The original file was kept as settings.invalid; defaults are in use.";
            themeKey = THEME_AUTO;
            mode = MODE_NORMAL;
            fontScale = 1.0;
            reduceMotion = false;
            phonePreview = false;
            try {
                Path kept = file.resolveSibling("settings.invalid");
                Files.move(file, kept, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException ignored) {
                // Keeping the original is best-effort; defaults still apply.
            }
        }
    }

    private void setScaleField(double scale) {
        if (Double.isNaN(scale)) { fontScale = 1.0; return; }
        fontScale = Math.max(FONT_MIN, Math.min(FONT_MAX, Math.round(scale * 100.0) / 100.0));
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }
}
