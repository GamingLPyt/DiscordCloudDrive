package de.discordclouddrive.bootstrap;

import com.sun.jna.platform.win32.Advapi32Util;
import de.discordclouddrive.DiscordCloudDrive;
import de.discordclouddrive.configuration.Language;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;

import static com.sun.jna.platform.win32.WinReg.HKEY_CURRENT_USER;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

public final class WindowsStartup {

    private static final String RUN = "Software\\Microsoft\\Windows\\CurrentVersion\\Run";
    private static final String NAME = "DiscordCloudDrive";

    private WindowsStartup() {
    }

    public static boolean available() {
        return System.getProperty("os.name").startsWith("Windows") && DiscordCloudDrive.class.getProtectionDomain()
            .getCodeSource().getLocation().getPath().endsWith(".jar");
    }

    private static String command() throws IOException {
        try {
            final Path jar = Path.of(DiscordCloudDrive.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            final Path java = Path.of(System.getProperty("java.home"), "bin", "javaw.exe");
            if (!Files.isRegularFile(jar) || !Files.isRegularFile(java))
                throw new IOException(Language.text("missingJava"));

            final String launcher = System.getProperty("jpackage.app-path");
            final String command = launcher != null && Files.isRegularFile(Path.of(launcher)) ? "\"%s\" --background".formatted(launcher) : "\"%s\" -Xmx1536m -jar \"%s\" --background".formatted(java, jar);
            if (command.length() > 260) throw new IOException(Language.text("startupPathTooLong"));

            return command;
        } catch (final URISyntaxException failure) {
            throw new IOException(Language.text("invalidLocation"), failure);
        }
    }

    public static void apply(final boolean enabled) throws IOException {
        if (!available()) return;

        try {
            if (enabled) {
                final String command = command();
                Advapi32Util.registryCreateKey(HKEY_CURRENT_USER, RUN);
                Advapi32Util.registrySetStringValue(HKEY_CURRENT_USER, RUN, NAME, command);
            } else if (Advapi32Util.registryValueExists(HKEY_CURRENT_USER, RUN, NAME))
                Advapi32Util.registryDeleteValue(HKEY_CURRENT_USER, RUN, NAME);
        } catch (final RuntimeException | LinkageError failure) {
            throw new IOException(Language.text("startupFailed"), failure);
        }
    }
}
