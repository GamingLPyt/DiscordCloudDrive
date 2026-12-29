package de.discordclouddrive.ui;

import de.discordclouddrive.configuration.DrivePreferences;
import de.discordclouddrive.configuration.Host;
import de.discordclouddrive.configuration.Language;
import de.discordclouddrive.database.entity.TrashItem;
import de.discordclouddrive.storage.block.BlockCodec;
import de.discordclouddrive.transfer.DeletionStats;
import de.discordclouddrive.transfer.TransferStatus;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Screen;
import javafx.stage.Stage;
import lombok.Getter;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.*;

import static de.discordclouddrive.ui.Design.*;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

final class DriveWindow {

    static final String DELETIONS = "nav.trash";
    static final String SETTINGS = "nav.settings";
    static final String ACTIVITY = "nav.activity";
    private final Button german = button("DE", "");
    private final Button english = button("EN", "");
    private final Stage stage;
    private final BorderPane root = new BorderPane();
    private final ScrollPane content = new ScrollPane();
    private final VBox navigation = style(new VBox(5), "sidebar");
    private final Map<String, Button> buttons = new LinkedHashMap<>();
    private final Label title = label("", "page-title");
    private final Label subtitle = label("", "hint");
    private final Label state = label(Language.text("disconnected"), "state");
    private final Label message = hint("");
    private final Label target = label("", "drive-name");
    private final Label channel = label("", "drive-subtitle");
    private final StackPane connectedBanner = DriveBanner.create(this.target, this.channel);
    private final Label current = label(Language.text("noConnection"), "section-title");
    private final Label pending = label("–", "metric");
    private final Label failures = label("–", "metric");
    private final Label sent = label("–", "metric");
    private final Label read = label("–", "metric");
    private final Label error = style(hint(""), "warning");
    private final DeletionPanel deletionPanel = new DeletionPanel();
    private final Label active = hint("");
    private final Label removed = hint("");
    private final Label location = hint("");
    private final Button pause = button(Language.text("pause"), "pause");
    private final Button retry = button(Language.text("retry"), "refresh");
    private final Button folder = button(Language.text("openFolder"), "folder");
    private final Button backup = button(Language.text("export"), "database");
    private final Button clean = button(Language.text("clean"), "");
    private final Button explore = button(Language.text("openDrive"), "folder");
    private final Button action = style(button(Language.text("connect"), "arrow"), "primary");
    private final Button exit = style(button(Language.text("quit"), "exit"), "nav");
    private final Label locked = hint(Language.text("locked"));
    private final ProgressIndicator progress = new ProgressIndicator();
    private final HBox footer;
    private final VBox activity;
    private final VBox data;
    @Getter
    private String selectedPage;
    @Getter
    private final SetupPanel form;
    private boolean connected;

    DriveWindow(final Stage stage, final DrivePreferences preferences, final Path home) {
        this.stage = stage;
        this.form = new SetupPanel(preferences);
        this.activity = this.activityPage();
        this.data = this.dataPage(home);

        if (!Host.WINDOWS) this.navigation.getStyleClass().add("unix");

        this.buildNavigation();
        this.content.setFitToWidth(true);
        this.content.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        this.content.setFocusTraversable(false);
        this.progress.setMaxSize(20, 20);

        final HBox heading = style(row(16, new VBox(4, this.title, this.subtitle), space(), this.form.getModes()), "heading");
        final BorderPane main = new BorderPane(this.content);

        main.setTop(heading);
        this.message.setMaxWidth(Double.MAX_VALUE);
        this.message.managedProperty().bind(this.message.visibleProperty());
        this.progress.managedProperty().bind(this.progress.visibleProperty());
        this.form.getModes().managedProperty().bind(this.form.getModes().visibleProperty());
        this.locked.managedProperty().bind(this.locked.visibleProperty());
        this.form.getAutomatic().managedProperty().bind(this.form.getAutomatic().visibleProperty());

        final CheckBox startup = new CheckBox(Language.text("startup"));
        startup.selectedProperty().bindBidirectional(this.form.getStartup().selectedProperty());
        startup.disableProperty().bind(this.form.getStartup().disableProperty());
        startup.visibleProperty().bind(this.form.getAutomatic().visibleProperty());
        startup.managedProperty().bind(startup.visibleProperty());
        this.footer = style(row(16, this.form.getAutomatic(), startup, this.locked, space(), this.progress, this.action), "footer");
        main.setBottom(new VBox(this.message, this.footer));

        this.root.heightProperty().addListener((_, _, height) -> {
            this.navigation.getStyleClass().remove("compact");
            if (height.doubleValue() < 690) this.navigation.getStyleClass().add("compact");
        });

        this.root.setLeft(this.navigation);
        this.root.setCenter(main);

        final Scene scene = new Scene(this.root, 1024, 780);
        scene.getStylesheets().add(Objects.requireNonNull(DriveWindow.class.getResource("/ui/drive.css")).toExternalForm());
        this.stage.setTitle("DiscordCloudDrive");
        this.stage.setScene(scene);
        IconManager.apply(this.stage);
        this.stage.setMinWidth(940);
        this.stage.setMinHeight(560);
        final double height = Screen.getPrimary().getVisualBounds().getHeight();
        if (height < 835) this.stage.setHeight(height - 35);

        this.busy(false);
        this.connection(false, null);
        this.notice("", false);
    }

    void select(final String name) {
        this.buttons.get(name).fire();
    }

    private void buildNavigation() {
        final ImageView logo = new ImageView(IconManager.logo());
        logo.setFitWidth(36);
        logo.setFitHeight(36);

        final HBox brand = style(row(11, logo, label("DiscordCloudDrive", "brand")), "brand-row");
        this.navigation.getChildren().addAll(brand, label(Language.text("nav.preferences"), "group-label"));
        this.page(SETTINGS, "drive", Language.text("connectDescription"), this.form);
        this.page("nav.transfer", "transfer", Language.text("transferDescription"), this.form.getTransfer());
        this.page("nav.cleanup", "trash", Language.text("cleanupDescription"), this.form.getCleanup());
        this.page("nav.background", "power", Language.text("backgroundDescription"), this.form.getBackgroundPage());
        this.navigation.getChildren().add(label(Language.text("nav.manage"), "group-label"));
        this.page(ACTIVITY, "activity", Language.text("activityDescription"), this.activity);
        this.page(DELETIONS, "trash", Language.text("trashDescription"), this.deletionPanel);
        this.page("nav.backup", "shield", Language.text("backupDescription"), this.data);

        final Region dot = style(new Region(), "status-dot");
        dot.setMinSize(8, 8);
        dot.setMaxSize(8, 8);
        this.state.setGraphic(dot);
        this.german.setAccessibleText("Deutsch");
        this.english.setAccessibleText("English");
        style(Language.code().equals("de") ? this.german : this.english, "selected");

        final HBox language = style(row(2, this.german, this.english), "language");
        final VBox status = new VBox(4, this.state, label("Version 0.4.0", "version"));
        this.navigation.getChildren().addAll(space(), style(row(2, status, space(), language), "status-box"), this.exit);
    }

    private void page(final String name, final String icon, final String description, final VBox page) {
        final String caption = Language.text(name);
        final Button button = style(button(caption, icon), "nav");

        button.setMaxWidth(Double.MAX_VALUE);
        this.buttons.put(name, button);
        this.navigation.getChildren().add(button);
        style(page, "page");

        button.setOnAction(event -> {
            this.buttons.values().forEach(item -> item.getStyleClass().remove("active"));
            button.getStyleClass().add("active");
            this.selectedPage = name;
            this.title.setText(caption);
            this.subtitle.setText(description);
            this.form.getModes().setVisible(name.equals(SETTINGS));
            this.content.setContent(page);
            this.content.requestLayout();
            this.content.setVvalue(0);
        });
    }

    private VBox activityPage() {
        final VBox tasks = card("activity", Language.text("sync"), this.current, this.active, this.removed, this.error, row(12, this.pause, this.retry));

        this.error.managedProperty().bind(this.error.visibleProperty());
        this.error.setVisible(false);
        this.current.setWrapText(true);
        this.connectedBanner.managedProperty().bind(this.connectedBanner.visibleProperty());

        return new VBox(16, this.connectedBanner, tasks, card("transfer", Language.text("session"),
            columns(new VBox(5, label(Language.text("pending"), "hint"), this.pending), new VBox(5, label(Language.text("errors"), "hint"), this.failures)),
            columns(new VBox(5, label(Language.text("sent"), "hint"), this.sent), new VBox(5, label(Language.text("read"), "hint"), this.read))), this.explore);
    }

    private VBox dataPage(final Path home) {
        this.location.setText(home.toString());

        return new VBox(16,
            card("folder", Language.text("storage"), this.location, this.folder),
            card("database", Language.text("export"), hint(Language.text("indexHint")), this.backup),
            card("shield", Language.text("cleanStorage"), hint(Language.text("cleanHint")), this.clean));
    }

    void bind(final DriveController controller) {
        this.german.setOnAction(event -> controller.language("de"));
        this.english.setOnAction(event -> controller.language("en"));
        this.action.setOnAction(event -> {
            if (this.connected) controller.disconnect(false);
            else controller.connect();
        });

        this.deletionPanel.bind(controller);
        this.pause.setOnAction(event -> controller.pause());
        this.retry.setOnAction(event -> controller.retry());
        this.explore.setOnAction(event -> controller.explore());
        this.clean.setOnAction(event -> controller.clean());
        this.backup.setOnAction(event -> controller.backup());
        this.exit.setOnAction(event -> controller.exit());
        this.form.getForget().setOnAction(event -> controller.forget());
        this.folder.setOnAction(event -> controller.openProfile());
        this.stage.setOnCloseRequest(event -> {
            event.consume();
            controller.hide();
        });
    }

    void busy(final boolean busy) {
        this.content.setDisable(busy);
        this.footer.setDisable(busy);
        this.english.setDisable(busy);
        this.german.setDisable(busy);
        this.form.getModes().setDisable(busy || this.connected);
        this.progress.setVisible(busy);
    }

    void connection(final boolean connected, final Path profile) {
        this.connected = connected;
        this.connectedBanner.setVisible(connected);
        this.state.setText(connected ? Language.text("connected") : Language.text("disconnected"));
        this.state.getStyleClass().remove("online");

        if (connected) this.state.getStyleClass().add("online");

        this.form.getAutomatic().setVisible(!connected);
        this.locked.setVisible(connected);
        this.action.setText(connected ? Language.text("disconnect") : Language.text("connect"));
        this.action.setGraphic(icon(connected ? "exit" : "arrow"));

        for (final Node control : new Node[]{this.form, this.form.getTransfer(), this.form.getCleanup(), this.form.getBackgroundPage(), this.form.getModes()})
            control.setDisable(connected);

        for (final Button button : new Button[]{this.explore, this.pause, this.retry, this.clean, this.backup})
            button.setDisable(!connected);

        if (profile != null) this.location.setText(profile.toString());

        this.current.setText(connected ? Language.text("ready") : Language.text("noConnection"));
        this.error.setVisible(false);
        this.deletionPanel.connection(connected);
        this.active.setText("");
        this.removed.setText("");

        if (!connected) for (final Label metric : new Label[]{this.sent, this.read, this.pending, this.failures})
            metric.setText("–");
        this.buttons.get(connected ? ACTIVITY : SETTINGS).fire();
    }

    void destinationInfo(final DrivePreferences preferences) {
        this.target.setMaxWidth(365);
        this.target.setText(Language.text("drive") + preferences.settings().drive());
        this.channel.setText(preferences.settings().remote() ? preferences.guildName() + "   ·   " + preferences.channelName() : Language.text("localTest"));
        this.channel.setMaxWidth(365);
        this.channel.setTooltip(new Tooltip(this.channel.getText()));
    }

    void update(final TransferStatus status, final int pending, final int failures, final DeletionStats stats, final List<TrashItem> items) {
        this.deletionPanel.update(stats, items);
        this.active.setText(Language.text("counts").formatted(status.getUploads().get(), status.getDownloads().get(), stats.completed()));
        this.removed.setText(DeletionPanel.summary(stats));
        this.current.setText(stats.active() > 0 && !status.isPaused() ? Language.text("deleting") : status.display());
        this.pending.setText(Integer.toString(pending));
        this.failures.setText(Integer.toString(failures));
        this.sent.setText("%.1f MiB".formatted((double) status.getUploaded().get() / BlockCodec.MIB));
        this.read.setText("%.1f MiB".formatted((double) status.getDownloaded().get() / BlockCodec.MIB));
        this.pause.setText(status.isPaused() ? Language.text("resume") : Language.text("pause"));
        this.retry.setDisable(failures == 0 && stats.failed() == 0 && status.getError().isEmpty());
        this.error.setVisible(!status.getError().isEmpty());
        this.error.setText(status.getError());
    }

    void notice(final String text, final boolean warning) {
        this.message.getStyleClass().setAll("label", "notice", warning ? "warning" : "info");
        this.message.setText(text);
        this.message.setVisible(!text.isBlank());
    }

    boolean confirm(final String text) {
        final Alert alert = new Alert(Alert.AlertType.CONFIRMATION, text, ButtonType.CANCEL, ButtonType.OK);
        alert.initOwner(this.stage);
        IconManager.apply(alert);
        alert.getDialogPane().getStylesheets().addAll(this.stage.getScene().getStylesheets());
        alert.setTitle("DiscordCloudDrive");
        alert.setHeaderText(null);

        return alert.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK;
    }

    boolean confirmPassword(final char[] password) throws IOException {
        final PasswordField repeat = new PasswordField();
        final Dialog<ButtonType> dialog = new Dialog<>();

        dialog.initOwner(this.stage);
        IconManager.apply(dialog);
        dialog.setTitle(Language.text("newProfile"));
        dialog.getDialogPane().setContent(new VBox(12, new Label(Language.text("repeat")), repeat));
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL, ButtonType.OK);
        dialog.getDialogPane().getStylesheets().addAll(this.stage.getScene().getStylesheets());
        dialog.setOnShown(event -> repeat.requestFocus());

        if (dialog.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return false;

        final char[] confirmation = repeat.getText().toCharArray();
        repeat.clear();

        try {
            if (!Arrays.equals(password, confirmation)) throw new java.io.IOException(Language.text("mismatch"));

            return true;
        } finally {
            Arrays.fill(confirmation, '\0');
        }
    }

    Path destination(final Path profile) {
        final FileChooser chooser = new FileChooser();
        chooser.setInitialFileName("DiscordCloudDrive-" + profile.getFileName() + "-" + System.currentTimeMillis() + ".db");

        final File file = chooser.showSaveDialog(this.stage);
        return file == null ? null : file.toPath();
    }
}
