package de.discordclouddrive.ui;

import de.discordclouddrive.configuration.Language;
import de.discordclouddrive.database.entity.TrashItem;
import de.discordclouddrive.transfer.DeletionStats;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.*;
import javafx.scene.text.TextAlignment;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import static de.discordclouddrive.ui.Design.*;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

final class DeletionPanel extends VBox {

    private final TextField search = style(new TextField(), "trash-search");
    private final ListView<TrashItem> list = style(new ListView<>(), "trash-list");
    private final Label count = label("0", "trash-count");
    private final Label emptyTitle = label("", "section-title");
    private final Label emptyHint = hint("");
    private final Label completed = label("", "field-label");
    private final Label details = hint("");
    private final Label error = style(hint(""), "warning");
    private final Button empty = style(button(Language.text("emptyTrash"), "trash"), "destructive");
    private final Button retry = button(Language.text("retry"), "refresh");
    private List<TrashItem> items = List.of();
    private Consumer<TrashItem> restore;
    private boolean connected;

    DeletionPanel() {
        super(16);
        this.search.setPromptText(Language.text("search"));
        this.search.setId("trash-search");
        this.search.textProperty().addListener((_, _, _) -> this.filter());
        HBox.setHgrow(this.search, Priority.ALWAYS);
        this.search.setMinWidth(80);
        this.list.setId("trash-items");
        this.list.setFixedCellSize(70);
        this.list.setPrefHeight(282);
        this.list.setCellFactory(_ -> new TrashRow());
        this.list.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ENTER && this.list.getSelectionModel().getSelectedItem() != null)
                this.restore.accept(this.list.getSelectionModel().getSelectedItem());
        });

        final VBox placeholder = new VBox(10, style(icon("trash"), "trash-placeholder"), this.emptyTitle, this.emptyHint);
        placeholder.setAlignment(Pos.CENTER);
        this.emptyHint.setMaxWidth(365);
        this.emptyHint.setTextAlignment(TextAlignment.CENTER);
        this.list.setPlaceholder(placeholder);
        this.error.managedProperty().bind(this.error.visibleProperty());
        this.retry.managedProperty().bind(this.retry.visibleProperty());
        this.getChildren().addAll(
            style(new VBox(12, row(12, this.search, this.count, this.empty), this.list), "trash-card"),
            card("activity", Language.text("deleteQueue"), this.completed, this.details, this.error, this.retry));
        this.connection(false);
    }

    void bind(final DriveController controller) {
        this.retry.setOnAction(event -> controller.retry());
        this.empty.setOnAction(event -> controller.emptyTrash());
        this.restore = controller::restoreItem;
    }

    void connection(final boolean connected) {
        this.connected = connected;
        this.search.clear();
        this.items = List.of();
        this.filter();
        this.update(DeletionStats.EMPTY, List.of());
    }

    private void filter() {
        final String query = this.search.getText().strip().toLowerCase(Locale.ROOT);
        final TrashItem selected = this.list.getSelectionModel().getSelectedItem();
        final List<TrashItem> matches = this.items.stream().filter(item -> item.path().toLowerCase(Locale.ROOT).contains(query)).toList();
        this.list.getItems().setAll(matches);
        if (selected != null && matches.contains(selected)) this.list.getSelectionModel().select(selected);
        this.count.setText(query.isBlank() ? Integer.toString(matches.size()) : matches.size() + " / " + this.items.size());
        this.empty.setDisable(this.items.isEmpty() || !query.isBlank());
        this.search.setDisable(!this.connected);
        this.emptyTitle.setText(!this.connected ? Language.text("noMount") : query.isBlank() ? Language.text("trashEmpty") : Language.text("noResults"));
        this.emptyHint.setText(!this.connected ? Language.text("connectTrash")
            : query.isBlank() ? Language.text("enableHint") : Language.text("trySearch"));
    }

    static String summary(final DeletionStats stats) {
        return Language.text("deleteSummary")
            .formatted(stats.active(), stats.pending(), stats.failed(), stats.bytes());
    }

    void update(final DeletionStats stats, final List<TrashItem> items) {
        this.completed.setText(Language.text("completed").formatted(stats.completed()));
        this.details.setText(summary(stats));
        this.error.setText(stats.error());
        this.error.setVisible(!stats.error().isBlank());
        this.retry.setVisible(stats.failed() > 0);
        if (this.items.equals(items)) return;

        this.items = items;
        this.filter();
    }

    private final class TrashRow extends ListCell<TrashItem> {

        private final Label name = label("", "trash-name");
        private final Label path = label("", "trash-path");
        private final Label date = label("", "trash-date");
        private final StackPane badge = style(new StackPane(), "trash-badge");
        private final Button recover = style(button(Language.text("restore"), "restore"), "recover");
        private final HBox content;
        private final DateTimeFormatter formatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
            .withLocale(Locale.getDefault()).withZone(ZoneId.systemDefault());

        private TrashRow() {
            final VBox file = new VBox(4, this.name, this.path);
            file.setAlignment(Pos.CENTER_LEFT);
            HBox.setHgrow(file, Priority.ALWAYS);
            file.setMinWidth(0);
            this.name.setMinWidth(0);
            this.path.setMinWidth(0);
            this.badge.setMinSize(38, 38);
            this.badge.setMaxSize(38, 38);
            this.recover.setMinWidth(Region.USE_PREF_SIZE);
            this.date.setMinWidth(Region.USE_PREF_SIZE);
            this.content = row(13, this.badge, file, space(), this.date, this.recover);
            this.content.prefWidthProperty().bind(this.widthProperty().subtract(28));
            this.recover.setOnAction(event -> {
                if (this.getItem() != null) DeletionPanel.this.restore.accept(this.getItem());
            });
        }

        @Override
        protected void updateItem(final TrashItem item, final boolean empty) {
            super.updateItem(item, empty);
            if (empty || item == null) {
                this.setGraphic(null);
                this.setTooltip(null);
                return;
            }

            final int separator = item.path().lastIndexOf('/');
            this.name.setText(item.path().substring(separator + 1));
            this.path.setText(separator <= 0 ? "/" : item.path().substring(0, separator));
            this.date.setText(this.formatter.format(Instant.ofEpochMilli(item.deleted())));
            this.badge.getChildren().setAll(icon(item.directory() ? "folder" : "file"));
            this.badge.getStyleClass().setAll("trash-badge", item.directory() ? "folder-badge" : "file-badge");
            this.setTooltip(new Tooltip(item.path()));
            this.setGraphic(this.content);
        }
    }
}
