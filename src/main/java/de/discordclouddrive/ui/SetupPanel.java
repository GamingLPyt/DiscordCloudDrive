package de.discordclouddrive.ui;

import de.discordclouddrive.bootstrap.ConnectionService.Request;
import de.discordclouddrive.bootstrap.DesktopStartup;
import de.discordclouddrive.compression.BlockCompression;
import de.discordclouddrive.configuration.*;
import de.discordclouddrive.database.Profile;
import de.discordclouddrive.storage.block.BlockCodec;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import lombok.Getter;

import java.io.IOException;
import java.util.List;

import static de.discordclouddrive.ui.Design.*;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

final class SetupPanel extends VBox {

    private final ToggleButton remote = new ToggleButton(Language.text("bot"));
    private final ToggleButton local = new ToggleButton(Language.text("local"));
    private final ComboBox<String> letter = new ComboBox<>();
    private final TextField mount = new TextField();
    private final PasswordField password = new PasswordField();
    private final DiscordPicker discord;
    private final Spinner<Integer> block;
    private final Spinner<Integer> level;
    private final Spinner<Integer> cache;
    private final Spinner<Integer> uploads;
    private final Spinner<Integer> downloads;
    private final Spinner<Integer> retries;
    @Getter
    private final CheckBox automatic = new CheckBox(Language.text("automatic"));
    @Getter
    private final CheckBox startup = new CheckBox();
    @Getter
    private final VBox transfer;
    @Getter
    private final CleanupPanel cleanup;
    @Getter
    private final VBox backgroundPage;
    @Getter
    private final Button forget = button(Language.text("forget"), "");
    @Getter
    private final HBox modes;
    private DrivePreferences saved;
    private final Label driveName = label("", "drive-name");
    private final Label location = label("", "drive-subtitle");

    SetupPanel(final DrivePreferences preferences) {
        super(16);
        final Settings settings = preferences.settings();
        this.discord = new DiscordPicker(preferences);
        this.block = spinner(settings.block(), 1, BlockCodec.MAX_MIB);
        this.level = spinner(settings.level(), 0, BlockCompression.MAX_LEVEL);
        this.cache = spinner(settings.cache(), 0, Settings.MAX_CACHE);
        this.uploads = spinner(settings.uploads(), 1, Settings.MAX_PARALLEL);
        this.downloads = spinner(settings.downloads(), 1, Settings.MAX_PARALLEL);
        this.retries = spinner(settings.retries(), 0, Settings.MAX_RETRIES);
        this.cleanup = new CleanupPanel(settings.cleanup());
        this.transfer = this.transferPage();

        for (char drive = 'D'; drive <= 'Z'; drive++) this.letter.getItems().add(drive + ":");

        this.mount.setText(settings.drive());
        this.mount.textProperty().addListener((_, _, _) -> this.updateBanner());
        this.letter.setValue(settings.drive());
        this.letter.valueProperty().addListener((_, _, _) -> this.updateBanner());
        final ToggleGroup modes = new ToggleGroup();
        modes.getToggles().addAll(this.remote, this.local);
        modes.selectToggle(settings.remote() ? this.remote : this.local);
        modes.selectedToggleProperty().addListener((_, previous, next) -> {
            if (next == null) {
                modes.selectToggle(previous);
                return;
            }

            this.password.clear();
            this.updateBanner();
        });

        this.modes = style(row(3, this.remote, this.local), "modes");
        this.remote.selectedProperty().addListener((_, _, selected) -> {
            if (!selected) this.discord.cancel();
        });

        this.discord.visibleProperty().bind(this.remote.selectedProperty());
        this.discord.managedProperty().bind(this.discord.visibleProperty());
        this.discord.onSelection(this::passwordHint);
        this.password.setId("password");
        this.automatic.setSelected(preferences.automatic() || Host.WINDOWS && preferences.settings().remote() && preferences.settings().channel().isEmpty());
        this.automatic.selectedProperty().addListener((_, _, selected) -> {
            if (!selected) this.startup.setSelected(false);
        });

        this.startup.setSelected(preferences.startWithWindows() && DesktopStartup.available());
        if (DesktopStartup.available()) this.startup.disableProperty().bind(this.automatic.selectedProperty().not());
        else this.startup.setDisable(true);

        this.backgroundPage = this.backgroundPage();
        this.restore(preferences);
        this.getChildren().addAll(DriveBanner.create(this.driveName, this.location), this.discord, card("lock", Language.text("access"), columns(Host.WINDOWS ? field(Language.text("driveLetter"), this.letter) : field(Language.text("mountPoint"), this.mount), field(Language.text("password"), this.password))));
    }

    private void passwordHint() {
        if (this.saved == null) return;

        final boolean matches = this.saved.settings().remote() == this.remote.isSelected()
            && (!this.remote.isSelected() || this.discord.destination() != null
            && this.saved.settings().channel().equals(this.discord.destination().id()));

        this.password.setPromptText(matches && this.saved.automatic() ? Language.text("passwordSaved") : Language.text("minChars"));
    }

    private String drive() {
        return Host.WINDOWS ? this.letter.getValue() : this.mount.getText().strip();
    }

    private void updateBanner() {
        this.passwordHint();
        this.driveName.setMaxWidth(365);
        this.driveName.setText(Language.text("drive") + this.drive());
        this.location.setText((this.remote.isSelected() ? "Discord" : Language.text("localTest")) + "   ·   AES-256-GCM");
    }

    static Spinner<Integer> spinner(final int value, final int minimum, final int maximum) {
        final Spinner<Integer> spinner = new Spinner<>(minimum, maximum, value);
        spinner.setEditable(true);
        spinner.setPrefWidth(110);
        spinner.setMaxWidth(110);

        return spinner;
    }

    private VBox transferPage() {
        return new VBox(16,
            card("database", Language.text("compression"),
                option(Language.text("blockSize"), Language.text("blockHint"), this.block),
                option("Zstandard", Language.text("levelHint"), this.level),
                option(Language.text("cache"), Language.text("cacheHint"), this.cache)),

            card("transfer", Language.text("concurrency"),
                option("Uploads", Language.text("uploadHint"), this.uploads),
                option("Downloads", Language.text("downloadHint"), this.downloads),
                option(Language.text("retries"), Language.text("networkRetry"), this.retries)));
    }

    private VBox backgroundPage() {
        final CheckBox automatic = style(new CheckBox(), "switch");

        automatic.selectedProperty().bindBidirectional(this.automatic.selectedProperty());
        style(this.startup, "switch");
        this.startup.setAccessibleText(Language.text("startup"));
        automatic.setAccessibleText(Language.text("automatic"));

        final String startupHint = DesktopStartup.available() ? Language.text("startupHint") : Language.text("startupJar");

        return new VBox(16,
            card("power", Language.text("startupTitle"),
                option(Language.text("automatic"), Language.text("autoHint"), automatic),
                option(Language.text("startupOption"), startupHint, this.startup)),

            card("shield", Language.text("storedLogin"),
                hint(Language.text("loginHint")),
                this.forget),

            card("cloud", Language.text("background"),
                option(Language.text("keepRunning"), Language.text("trayHint"), this.cleanup.getTray())));
    }

    void restore(final DrivePreferences saved) {
        this.password.clear();
        this.saved = saved;
        this.forget.setDisable(!saved.automatic());
        this.discord.restore(saved);
        this.updateBanner();
    }

    void cancelLookup() {
        this.discord.cancel();
    }

    Request request() throws IOException {
        final boolean online = this.remote.isSelected();
        if (online) this.discord.validateSelection();

        final CleanupSettings cleanupSettings;
        try {
            cleanupSettings = this.cleanup.settings();
            for (final Spinner<?> spinner : List.of(this.block, this.level, this.cache, this.uploads, this.downloads, this.retries))
                spinner.commitValue();
        } catch (final IllegalArgumentException invalid) {
            throw new IOException(Language.text("numberError"), invalid);
        }

        final Settings settings = new Settings(online, this.drive(), online ? this.discord.destination().id() : "",
            this.block.getValue(), this.level.getValue(), this.cache.getValue(), this.uploads.getValue(), this.downloads.getValue(), this.retries.getValue(), cleanupSettings);

        return new Request(settings, online ? this.discord.server().id() : "", online ? this.discord.server().name() : "",
            online ? this.discord.destination().name() : "", this.automatic.isSelected(), this.automatic.isSelected() && this.startup.isSelected());
    }

    Login input(final Settings settings) throws IOException {
        if (!this.password.getText().isEmpty() && this.password.getLength() < Profile.MIN_PASSWORD_LENGTH)
            throw new IOException(Language.text("shortPassword"));

        return new Login(this.password.getText().toCharArray(), settings.remote() ? this.discord.token() : new char[0]);
    }
}
