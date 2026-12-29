package de.discordclouddrive.ui;

import com.sun.jna.Native;
import com.sun.jna.WString;
import com.sun.jna.win32.StdCallLibrary;
import de.discordclouddrive.configuration.Language;
import javafx.scene.control.Dialog;
import javafx.scene.image.Image;
import javafx.stage.Stage;
import lombok.extern.slf4j.Slf4j;

import javax.imageio.ImageIO;
import java.awt.image.BaseMultiResolutionImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

@Slf4j
public final class IconManager {

    private static final String ROOT = "/assets/icons/";
    private static final int[] SIZES = {16, 20, 24, 32, 40, 48, 64, 96, 128, 256, 512, 1024};

    private static final class Resources {
        private static final List<Image> IMAGES = Arrays.stream(SIZES).mapToObj(size -> new Image(resource("icon", size).toExternalForm())).toList();
    }

    private IconManager() {
    }

    private interface Shell extends StdCallLibrary {
        int SetCurrentProcessExplicitAppUserModelID(WString identifier);
    }

    public static Path driveIcon(final Path home) throws IOException {
        final Path icon = home.resolve("drive.ico");
        try (final InputStream stream = Objects.requireNonNull(IconManager.class.getResourceAsStream(ROOT + "icon.ico"))) {
            final Path temporary = Files.createTempFile(home, "drive-", ".ico");
            try {
                Files.copy(stream, temporary, StandardCopyOption.REPLACE_EXISTING);
                Files.move(temporary, icon, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temporary);
            }
        }

        return icon;
    }

    public static void initialize() {
        try {
            if (Native.load("shell32", Shell.class).SetCurrentProcessExplicitAppUserModelID(new WString("GamingLPyt.DiscordCloudDrive")) != 0)
                log.warn(Language.text("appIdFailed"));
        } catch (final RuntimeException | LinkageError failure) {
            log.warn(Language.text("appIdUnavailable"), failure);
        }
    }

    private static URL resource(final String name, final int size) {
        return Objects.requireNonNull(IconManager.class.getResource(ROOT + name + "-" + size + ".png"));
    }

    static Image logo() {
        return Resources.IMAGES.get(7);
    }

    static void apply(final Stage stage) {
        stage.getIcons().setAll(Resources.IMAGES);
    }

    static void apply(final Dialog<?> dialog) {
        dialog.setOnShowing(event -> apply((Stage) dialog.getDialogPane().getScene().getWindow()));
    }

    static java.awt.Image tray(final String name) {
        return new BaseMultiResolutionImage(Arrays.stream(SIZES).filter(size -> size <= 64).mapToObj(size -> {

            try {
                return ImageIO.read(resource(name, size));
            } catch (final IOException failure) {
                throw new UncheckedIOException(failure);
            }
        }).toArray(java.awt.Image[]::new));
    }
}
