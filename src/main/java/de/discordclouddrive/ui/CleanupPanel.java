package de.discordclouddrive.ui;

import de.discordclouddrive.configuration.Language;
import de.discordclouddrive.configuration.CleanupSettings;
import de.discordclouddrive.configuration.Settings;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Spinner;
import javafx.scene.layout.VBox;
import lombok.Getter;

import java.util.List;

import static de.discordclouddrive.ui.Design.*;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

final class CleanupPanel extends VBox {

    private final CheckBox trash = style(new CheckBox(), "switch");
    private final CheckBox automatic = style(new CheckBox(), "switch");
    private final CheckBox expire = style(new CheckBox(), "switch");
    @Getter
    private final CheckBox tray = style(new CheckBox(), "switch");
    private final Spinner<Integer> retention;
    private final Spinner<Integer> parallelism;
    private final Spinner<Integer> retries;
    private final Spinner<Integer> interval;

    CleanupPanel(final CleanupSettings settings) {
        super(16);
        this.trash.setSelected(settings.trash());
        this.automatic.setSelected(settings.automatic());
        this.expire.setSelected(settings.expire());
        this.tray.setSelected(settings.tray());
        this.retention = SetupPanel.spinner(settings.retentionDays(), 1, 3650);
        this.parallelism = SetupPanel.spinner(settings.parallelism(), 1, Settings.MAX_PARALLEL);
        this.retries = SetupPanel.spinner(settings.retries(), 0, 20);
        this.interval = SetupPanel.spinner(settings.intervalSeconds(), 1, 3600);
        this.expire.disableProperty().bind(this.trash.selectedProperty().not());
        this.retention.disableProperty().bind(this.expire.selectedProperty().not().or(this.trash.selectedProperty().not()));

        this.getChildren().addAll(
            card("trash", Language.text("nav.trash"),
                option(Language.text("enableTrash"), Language.text("shiftDelete"), this.trash),
                option(Language.text("expire"), Language.text("expireHint"), this.expire),
                option(Language.text("retention"), Language.text("retentionHint"), this.retention)),
            card("cloud", Language.text("blockCleanup"),
                option(Language.text("deleteDiscord"), Language.text("deleteDiscordHint"), this.automatic),
                option(Language.text("parallelDeletes"), Language.text("parallelDeletesHint"), this.parallelism),
                option(Language.text("retries"), Language.text("retryHint"), this.retries),
                option(Language.text("interval"), Language.text("intervalHint"), this.interval)));
    }

    CleanupSettings settings() {
        for (final Spinner<?> spinner : List.of(this.retention, this.parallelism, this.retries, this.interval)) spinner.commitValue();

        return new CleanupSettings(this.trash.isSelected(), this.retention.getValue(), this.expire.isSelected(), this.automatic.isSelected(),
            this.parallelism.getValue(), this.retries.getValue(), this.interval.getValue(), this.tray.isSelected());
    }
}
