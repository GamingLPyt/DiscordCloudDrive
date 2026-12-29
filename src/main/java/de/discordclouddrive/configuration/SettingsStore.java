package de.discordclouddrive.configuration;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

public record SettingsStore(Path base) {

    public void prepare() throws IOException {
        if (Host.WINDOWS) Files.createDirectories(this.home());
        else
            Files.createDirectories(this.home(), java.nio.file.attribute.PosixFilePermissions.asFileAttribute(java.nio.file.attribute.PosixFilePermissions.fromString("rwx------")));
    }

    public Path home() {
        return this.base.resolve("DiscordCloudDrive");
    }

    private Path resolve(final String name) {
        final Path current = this.home().resolve(name);
        final Path legacy = this.base.resolve("CloudDrive").resolve(name);

        return Files.notExists(current) && Files.exists(legacy) ? legacy : current;
    }

    public Path profile(final Settings settings) throws IOException {
        if (settings.remote() && !settings.channel().matches("[0-9]{1,20}"))
            throw new IOException(Language.text("invalidChannel"));

        return this.resolve(settings.remote() ? "discord-" + settings.channel() : "local");
    }

    public Settings load() throws IOException {
        return this.preferences().settings();
    }

    public DrivePreferences preferences() throws IOException {
        final Properties properties = new Properties();
        final Path file = this.resolve("settings.properties");

        if (Files.notExists(file)) properties.setProperty("mode", "1");
        if (Files.exists(file)) try (final InputStream input = Files.newInputStream(file)) {
            properties.load(input);
        }

        return DrivePreferences.from(properties);
    }

    public void save(final Settings settings) throws IOException {
        this.save(DrivePreferences.from(settings.properties()));
    }

    public void save(final DrivePreferences preferences) throws IOException {
        final Path folder = Files.createDirectories(this.home());
        final Path temporary = Files.createTempFile(folder, "settings-", ".tmp");
        final Path destination = folder.resolve("settings.properties");

        try {
            try (final OutputStream output = Files.newOutputStream(temporary)) {
                preferences.properties().store(output, "DiscordCloudDrive");
            }

            try {
                Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (final AtomicMoveNotSupportedException _) {
                Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
