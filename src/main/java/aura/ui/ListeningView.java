package aura.ui;

import aura.model.Song;
import aura.store.DailyChallenge;
import aura.store.ListeningStats;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * My Listening (Phase 4) — private-by-design statistics: minutes listened,
 * day streak, top moods and top tracks, plus today's Daily Challenge with its
 * badge row. Every number comes from {@link ListeningStats} /
 * {@link DailyChallenge} stored under {@code data/} on this machine; the UI
 * states plainly that nothing leaves the device, which is also true — this
 * class contains no network code.
 */
public class ListeningView extends VBox {

    private final ListeningStats stats;
    private final DailyChallenge challenge;
    private final List<Song> catalogue;

    private final VBox statCards = new VBox(10);
    private final VBox challengeBox = new VBox(10);
    private final VBox topMoodsBox = new VBox(6);
    private final VBox topSongsBox = new VBox(6);
    private final VBox weekBox = new VBox(6);
    private final FlowPane badgeRow = new FlowPane(8, 8);
    private final Label warningLabel = new Label("");

    public ListeningView(List<Song> catalogue, ListeningStats stats, DailyChallenge challenge) {
        this.catalogue = catalogue;
        this.stats = stats;
        this.challenge = challenge;
        build();
        refresh();
    }

    private void build() {
        Label title = new Label("My Listening");
        title.setFont(Font.font("Segoe UI", FontWeight.EXTRA_BOLD, 26));
        title.setTextFill(Color.WHITE);

        Label privacy = new Label("Private by design — every number below is computed from "
                + "data/stats.json and data/challenge.json on this device. No account, no analytics, "
                + "no data ever leaves your computer.");
        privacy.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 13));
        privacy.setTextFill(Color.web("#6ee7b7"));
        privacy.setWrapText(true);
        privacy.setMaxWidth(760);

        warningLabel.setFont(Font.font("Segoe UI", 12));
        warningLabel.setTextFill(Color.web("#fbbf24"));
        warningLabel.setWrapText(true);

        statCards.setMaxWidth(820);
        challengeBox.setMaxWidth(820);
        challengeBox.setPadding(new Insets(4));
        topMoodsBox.setMaxWidth(820);
        topSongsBox.setMaxWidth(820);
        weekBox.setMaxWidth(820);
        badgeRow.setMaxWidth(820);

        getChildren().addAll(title, privacy, warningLabel,
                section("Today's Daily Challenge"), challengeBox, badgeRow,
                section("At a glance"), statCards,
                section("Last 7 days"), weekBox,
                section("Top moods"), topMoodsBox,
                section("Most played"), topSongsBox);
        setSpacing(10);
        setPadding(new Insets(24, 28, 22, 28));
        setMaxWidth(880);
        setAlignment(Pos.TOP_LEFT);
    }

    private static Label section(String text) {
        Label l = new Label(text);
        l.setFont(Font.font("Segoe UI", FontWeight.EXTRA_BOLD, 17));
        l.setTextFill(Color.WHITE);
        l.setPadding(new Insets(8, 0, 0, 0));
        return l;
    }

    /** Re-read both stores and rebuild every number shown. */
    public void refresh() {
        LocalDate today = LocalDate.now();
        warningLabel.setText(stats.getWarning() != null ? stats.getWarning()
                : challenge.getWarning() != null ? challenge.getWarning() : "");

        // ---- At a glance -------------------------------------------------
        statCards.getChildren().clear();
        statCards.getChildren().add(new HBox(10,
                statCard("Minutes listened", String.valueOf(stats.totalMinutes())),
                statCard("Day streak", stats.streakDays(today) + " days"),
                statCard("Songs played", String.valueOf(stats.playCounts().size())),
                statCard("Challenges earned", String.valueOf(challenge.completedDays().size()))));

        // ---- Daily Challenge ---------------------------------------------
        renderChallenge(today);

        // ---- Last 7 days --------------------------------------------------
        weekBox.getChildren().clear();
        HBox bars = new HBox(10);
        bars.setAlignment(Pos.BOTTOM_CENTER);
        int max = 1;
        int[] mins = new int[7];
        LocalDate[] days = new LocalDate[7];
        for (int i = 0; i < 7; i++) {
            days[i] = today.minusDays(6 - i);
            mins[i] = stats.minutesOn(days[i]);
            max = Math.max(max, mins[i]);
        }
        for (int i = 0; i < 7; i++) {
            VBox col = new VBox(4);
            col.setAlignment(Pos.BOTTOM_CENTER);
            Label value = new Label(String.valueOf(mins[i]));
            value.setFont(Font.font("Segoe UI", 10));
            value.setTextFill(Color.web("#94a3b8"));
            Region bar = new Region();
            bar.setPrefWidth(46);
            bar.setPrefHeight(6 + Math.round(84.0 * mins[i] / max));
            bar.setMinHeight(bar.getPrefHeight());
            bar.setStyle("-fx-background-color: " + (mins[i] > 0 ? "#a78bfa" : "rgba(255,255,255,0.12)")
                    + "; -fx-background-radius: 6;");
            Label day = new Label(days[i].getDayOfWeek().toString().substring(0, 3));
            day.setFont(Font.font("Segoe UI", FontWeight.BOLD, 10));
            day.setTextFill(Color.web("#cbd5e1"));
            col.getChildren().addAll(value, bar, day);
            bars.getChildren().add(col);
        }
        Label weekHint = new Label("Real minutes from data/stats.json — a zero day shows as an empty bar, never a guess.");
        weekHint.setFont(Font.font("Segoe UI", 11));
        weekHint.setTextFill(Color.web("#94a3b8"));
        weekBox.getChildren().addAll(bars, weekHint);

        // ---- Top moods / most played --------------------------------------
        topMoodsBox.getChildren().clear();
        List<Map.Entry<String, Integer>> moods = stats.topMoods(5);
        if (moods.isEmpty()) {
            topMoodsBox.getChildren().add(hint("Nothing yet — press Play and your moods will appear here."));
        } else {
            int topValue = Math.max(1, moods.get(0).getValue());
            for (Map.Entry<String, Integer> e : moods) {
                topMoodsBox.getChildren().add(barRow(capitalise(e.getKey()), e.getValue(), topValue));
            }
        }

        topSongsBox.getChildren().clear();
        List<Map.Entry<String, Integer>> songs = stats.topSongs(5);
        if (songs.isEmpty()) {
            topSongsBox.getChildren().add(hint("No plays recorded yet."));
        } else {
            int topValue = Math.max(1, songs.get(0).getValue());
            for (Map.Entry<String, Integer> e : songs) {
                topSongsBox.getChildren().add(barRow(titleOf(e.getKey()), e.getValue(), topValue));
            }
        }
    }

    private void renderChallenge(LocalDate today) {
        challengeBox.getChildren().clear();
        DailyChallenge.Task task = DailyChallenge.taskFor(today);
        boolean earned = challenge.isCompleted(today);
        int progress = challenge.progressFor(task, stats, today);

        Label heading = new Label((earned ? "✓ " : "→ ") + task.label());
        heading.setFont(Font.font("Segoe UI", FontWeight.BOLD, 15));
        heading.setTextFill(Color.web(earned ? "#6ee7b7" : "#e2e8f0"));

        javafx.scene.control.ProgressBar bar = new javafx.scene.control.ProgressBar(
                task.target() <= 0 ? 0 : Math.min(1.0, progress / (double) task.target()));
        bar.setPrefWidth(420);
        bar.setStyle("-fx-accent: #a78bfa;");

        Label count = new Label(progress + " / " + task.target());
        count.setFont(Font.font("Segoe UI", FontWeight.BOLD, 13));
        count.setTextFill(Color.web("#a78bfa"));

        HBox progressRow = new HBox(10, bar, count);
        progressRow.setAlignment(Pos.CENTER_LEFT);

        Label streak = new Label("Challenge streak: " + challenge.streak(today)
                + " days · best " + challenge.bestStreak());
        streak.setFont(Font.font("Segoe UI", 13));
        streak.setTextFill(Color.web("#a5b4fc"));

        if (!earned && progress >= task.target()) {
            // The real meter reached the target: earn today's badge (idempotent, persisted).
            challenge.markCompleted(today);
            earned = true;
            heading.setText("✓ " + task.label());
            heading.setTextFill(Color.web("#6ee7b7"));
            streak.setText("Challenge streak: " + challenge.streak(today) + " days · best "
                    + challenge.bestStreak());
        }
        Label hint = earned
                ? new Label("Earned today — come back tomorrow for a new one.")
                : new Label("Progress updates live while you listen, sketch and play.");
        hint.setFont(Font.font("Segoe UI", 11.5));
        hint.setTextFill(Color.web("#94a3b8"));

        challengeBox.getChildren().addAll(heading, progressRow, streak, hint);

        // Badge row — earned badges light up with the current streak.
        badgeRow.getChildren().clear();
        for (DailyChallenge.Badge badge : challenge.badges(challenge.streak(today))) {
            Label chip = new Label((badge.earned() ? "★ " : "☆ ") + badge.label());
            chip.setFont(Font.font("Segoe UI", FontWeight.BOLD, 12));
            chip.setPadding(new Insets(5, 12, 5, 12));
            chip.setStyle("-fx-background-radius: 14;"
                    + "-fx-background-color: " + (badge.earned() ? "#a78bfa" : "rgba(255,255,255,0.10)") + ";"
                    + "-fx-text-fill: " + (badge.earned() ? "#120d22" : "#94a3b8") + ";");
            badgeRow.getChildren().add(chip);
        }
    }

    private VBox statCard(String label, String value) {
        Label v = new Label(value);
        v.setFont(Font.font("Segoe UI", FontWeight.EXTRA_BOLD, 24));
        v.setTextFill(Color.WHITE);
        Label l = new Label(label);
        l.setFont(Font.font("Segoe UI", 12));
        l.setTextFill(Color.web("#94a3b8"));
        VBox card = new VBox(2, v, l);
        card.setPadding(new Insets(12, 18, 12, 18));
        card.setPrefWidth(190);
        card.setStyle("-fx-background-color: rgba(255,255,255,0.07); -fx-background-radius: 14;"
                + " -fx-border-color: rgba(255,255,255,0.14); -fx-border-radius: 14; -fx-border-width: 1;");
        return card;
    }

    private HBox barRow(String label, int value, int topValue) {
        Label name = new Label(label);
        name.setFont(Font.font("Segoe UI", 13));
        name.setTextFill(Color.web("#e2e8f0"));
        name.setPrefWidth(300);
        Region track = new Region();
        track.setPrefWidth(300);
        track.setMaxHeight(10);
        track.setStyle("-fx-background-color: rgba(255,255,255,0.10); -fx-background-radius: 5;");
        Region fill = new Region();
        fill.setPrefWidth(Math.max(6, Math.round(300.0 * value / topValue)));
        fill.setMaxHeight(10);
        fill.setStyle("-fx-background-color: #a78bfa; -fx-background-radius: 5;");
        javafx.scene.layout.StackPane trackPane = new javafx.scene.layout.StackPane(track, fill);
        trackPane.setAlignment(Pos.CENTER_LEFT);
        trackPane.setPrefWidth(300);
        Label count = new Label(String.valueOf(value));
        count.setFont(Font.font("Segoe UI", FontWeight.BOLD, 13));
        count.setTextFill(Color.web("#a78bfa"));
        count.setPrefWidth(40);
        HBox row = new HBox(10, name, trackPane, count);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private static Label hint(String text) {
        Label l = new Label(text);
        l.setFont(Font.font("Segoe UI", 13));
        l.setTextFill(Color.web("#94a3b8"));
        return l;
    }

    private String titleOf(String songId) {
        for (Song s : catalogue) {
            if (songId != null && songId.equals(s.getId())) {
                return s.getTitle() == null ? songId : s.getTitle();
            }
        }
        return songId == null ? "(unknown)" : songId;
    }

    private static String capitalise(String s) {
        if (s == null || s.isBlank()) return "(none)";
        String t = s.strip();
        return Character.toUpperCase(t.charAt(0)) + t.substring(1);
    }
}

