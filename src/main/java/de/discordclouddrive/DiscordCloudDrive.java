package de.discordclouddrive;

import de.discordclouddrive.configuration.Language;
import de.discordclouddrive.bootstrap.ConsoleMode;
import de.discordclouddrive.configuration.Host;
import de.discordclouddrive.bootstrap.DesktopInstance;
import de.discordclouddrive.bootstrap.SelfTest;
import de.discordclouddrive.configuration.DrivePreferences;
import de.discordclouddrive.configuration.SettingsStore;
import de.discordclouddrive.filesystem.DriveIcon;
import de.discordclouddrive.ui.DriveController;
import de.discordclouddrive.ui.IconManager;
import javafx.application.Platform;
import javafx.stage.Stage;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

@Slf4j
public final class DiscordCloudDrive {

    private DiscordCloudDrive() {
    }

    public static void main(final String[] arguments) throws IOException {
        if (arguments.length == 1 && arguments[0].equals("--self-test")) {
            SelfTest.run();
            return;
        }

        final Path base = System.getenv("DCD_HOME") == null ? Host.base() : Path.of(System.getenv("DCD_HOME"));
        final SettingsStore store = new SettingsStore(base);

        store.prepare();
        Language.load(store.home());
        final boolean desktop = arguments.length == 0 || arguments[0].equals("--background");
        if (!desktop || java.awt.GraphicsEnvironment.isHeadless()) {
            ConsoleMode.run(store, desktop ? new String[0] : arguments);
            return;
        }

        try (final DesktopInstance instance = new DesktopInstance(store.home())) {
            final boolean background = Arrays.asList(arguments).contains("--background");
            if (!instance.acquire(background)) return;

            if (Host.WINDOWS) try {
                IconManager.initialize();
                DriveIcon.configure(IconManager.driveIcon(store.home()));
            } catch (final IOException failure) {
                log.warn(Language.text("iconUnavailable"), failure);
            }

            final DrivePreferences preferences = store.preferences();
            final CountDownLatch exit = new CountDownLatch(1);
            Platform.startup(() -> {
                Platform.setImplicitExit(false);
                try {
                    final DriveController controller = new DriveController(new Stage(), store, preferences, exit::countDown);
                    instance.listen(() -> Platform.runLater(controller::show));
                    controller.start(background);
                } catch (final RuntimeException | Error failure) {
                    exit.countDown();
                    throw failure;
                }
            });

            try {
                exit.await();
            } catch (final InterruptedException _) {
                Thread.currentThread().interrupt();
            } finally {
                Platform.exit();
            }
        }
    }
}
