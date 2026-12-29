package de.discordclouddrive.bootstrap;

import de.discordclouddrive.DiscordCloudDrive;
import de.discordclouddrive.configuration.Host;
import de.discordclouddrive.configuration.Language;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

public final class DesktopStartup {

    private DesktopStartup() {
    }

    public static boolean available() {
        return DiscordCloudDrive.class.getProtectionDomain().getCodeSource().getLocation().getPath().endsWith(".jar");
    }

    public static void apply(final boolean enabled) throws IOException {
        if (!available()) return;
        if (Host.WINDOWS) {
            WindowsStartup.apply(enabled);
            return;
        }

        final Path config = Path.of(System.getenv().getOrDefault("XDG_CONFIG_HOME", Host.HOME.resolve(".config").toString()));
        final Path entry = Host.MAC ? Host.HOME.resolve("Library/LaunchAgents/de.discordclouddrive.desktop.plist") : config.resolve("autostart/DiscordCloudDrive.desktop");

        if (!enabled) {
            Files.deleteIfExists(entry);
            return;
        }

        final Path java = Path.of(System.getProperty("java.home"), "bin", "java");
        final Path jar;

        try {
            jar = Path.of(DiscordCloudDrive.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        } catch (final URISyntaxException failure) {
            throw new IOException(Language.text("invalidLocation"), failure);
        }

        if (!Files.isRegularFile(java) || !Files.isRegularFile(jar))
            throw new IOException(Language.text("missingJava"));

        Files.createDirectories(entry.getParent());
        final Path temporary = Files.createTempFile(entry.getParent(), "startup-", ".tmp");

        try {
            Files.writeString(temporary, Host.MAC ? launchAgent(java, jar) : desktop(java, jar));
            Files.move(temporary, entry, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    static String desktop(final Path java, final Path jar) throws IOException {
        return """
            [Desktop Entry]
            Type=Application
            Name=DiscordCloudDrive
            Exec=%s --enable-native-access=ALL-UNNAMED -jar %s --background
            Terminal=false
            """.formatted(quote(java), quote(jar));
    }

    private static String quote(final Path path) throws IOException {
        final String value = path.toString();
        if (value.chars().anyMatch(Character::isISOControl)) throw new IOException(Language.text("invalidLocation"));

        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$").replace("`", "\\`").replace("\\", "\\\\").replace("%", "%%") + "\"";
    }

    static String launchAgent(final Path java, final Path jar) {
        return """
            <?xml version="1.0" encoding="UTF-8"?>
            <plist version="1.0">
            <dict>
                <key>Label</key><string>de.discordclouddrive.desktop</string>
                <key>ProgramArguments</key>
                <array>
                    <string>%s</string>
                    <string>--enable-native-access=ALL-UNNAMED</string>
                    <string>-jar</string>
                    <string>%s</string>
                    <string>--background</string>
                </array>
                <key>RunAtLoad</key><true/>
            </dict>
            </plist>
            """.formatted(xml(java), xml(jar));
    }

    private static String xml(final Path path) {
        return path.toString().replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
