package de.discordclouddrive.ui;

import de.discordclouddrive.configuration.Language;
import de.discordclouddrive.transfer.DeletionStats;
import de.discordclouddrive.transfer.TransferStatus;
import javafx.application.Platform;
import lombok.extern.slf4j.Slf4j;

import java.awt.*;
import java.util.HashMap;
import java.util.Map;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

@Slf4j
final class TrayMenu {

    private final Map<String, Image> images = new HashMap<>();
    private final MenuItem pause;
    private final MenuItem open;
    private final MenuItem disconnect;
    private final TrayIcon icon;
    private boolean installed;
    private String current = "icon";

    TrayMenu(final DriveController controller) {
        final PopupMenu menu = new PopupMenu();
        item(menu, Language.text("openApp"), controller::show);
        this.open = item(menu, Language.text("openDrive"), controller::explore);

        menu.addSeparator();
        this.pause = item(menu, Language.text("pause"), controller::pause);
        item(menu, Language.text("showTransfers"), () -> controller.show(DriveWindow.ACTIVITY));
        item(menu, Language.text("showQueue"), () -> controller.show(DriveWindow.DELETIONS));
        item(menu, Language.text("showSettings"), () -> controller.show(DriveWindow.SETTINGS));

        menu.addSeparator();
        this.disconnect = item(menu, Language.text("disconnect"), () -> controller.disconnect(false));
        item(menu, Language.text("exitApp"), controller::exit);

        this.icon = new TrayIcon(this.images.computeIfAbsent(this.current, IconManager::tray), "DiscordCloudDrive", menu);
        this.icon.setImageAutoSize(true);
        this.icon.addActionListener(event -> Platform.runLater(controller::show));
    }

    private static MenuItem item(final PopupMenu menu, final String label, final Runnable action) {
        final MenuItem item = new MenuItem(label);
        item.addActionListener(event -> Platform.runLater(action));
        menu.add(item);

        return item;
    }

    static String badge(final TransferStatus status, final int pending, final int failures, final DeletionStats deletions) {
        if (status.getUntil().get() > System.currentTimeMillis()) return "limited";
        if (status.isPaused()) return "paused";
        if (status.isOffline()) return "offline";
        if (failures > 0 || deletions.failed() > 0 || !status.getError().isEmpty()) return "error";
        if (deletions.active() > 0) return "delete";
        if (status.getDownloads().get() > 0) return status.getUploads().get() > 0 ? "sync" : "download";
        if (status.getUploads().get() > 0) return "upload";
        if (pending > 0 || deletions.pending() > 0) return "sync";

        return "synced";
    }

    boolean install() {
        try {
            SystemTray.getSystemTray().add(this.icon);
            this.installed = true;

            return true;
        } catch (final AWTException | RuntimeException failure) {
            log.warn(Language.text("noTray"), failure);
            return false;
        }
    }

    void update(final boolean connected, final boolean paused, final String status, final String badge) {
        EventQueue.invokeLater(() -> {
            this.pause.setEnabled(connected);
            this.open.setEnabled(connected);
            this.disconnect.setEnabled(connected);
            this.pause.setLabel(paused ? Language.text("continueSync") : Language.text("pause"));
            this.icon.setToolTip("DiscordCloudDrive · " + status);
            if (badge.equals(this.current)) return;

            this.icon.setImage(this.images.computeIfAbsent(badge, IconManager::tray));
            this.current = badge;
        });
    }

    void notifyUser(final String message) {
        if (this.installed)
            EventQueue.invokeLater(() -> this.icon.displayMessage("DiscordCloudDrive", message, TrayIcon.MessageType.INFO));
    }

    void remove() {
        if (this.installed) EventQueue.invokeLater(() -> SystemTray.getSystemTray().remove(this.icon));
    }
}
