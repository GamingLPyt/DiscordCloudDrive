package de.discordclouddrive.configuration;

import de.discordclouddrive.compression.BlockCompression;
import de.discordclouddrive.storage.block.BlockCodec;

import java.util.Properties;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

public record Settings(boolean remote, String drive, String channel, int block, int level, int cache, int uploads,
                       int downloads, int retries, CleanupSettings cleanup) {

    public Settings(final boolean remote, final String drive, final String channel, final int block, final int level, final int cache, final int uploads, final int downloads, final int retries) {
        this(remote, drive, channel, block, level, cache, uploads, downloads, retries, CleanupSettings.DEFAULT);
    }

    public static final int MAX_CACHE = 512;
    public static final int MAX_PARALLEL = 4;
    public static final int MAX_RETRIES = 8;

    public static Settings from(final Properties properties) {
        final String drive = properties.getProperty("drive", Host.defaultDrive());

        return new Settings("1".equals(properties.getProperty("mode")), Host.WINDOWS && !drive.matches("[D-Z]:") || drive.isBlank() ? Host.defaultDrive() : drive,
            properties.getProperty("channel", "").strip(),
            number(properties, "block", 8, 1, BlockCodec.MAX_MIB),
            number(properties, "level", 3, 0, BlockCompression.MAX_LEVEL),
            number(properties, "cache", 128, 0, MAX_CACHE),
            number(properties, "uploads", 1, 1, MAX_PARALLEL),
            number(properties, "downloads", 2, 1, MAX_PARALLEL),
            number(properties, "retries", 4, 0, MAX_RETRIES), CleanupSettings.from(properties));
    }

    static int number(final Properties properties, final String key, final int fallback, final int minimum, final int maximum) {
        try {
            final int value = Integer.parseInt(properties.getProperty(key, Integer.toString(fallback)));

            return value < minimum || value > maximum ? fallback : value;
        } catch (final NumberFormatException invalid) {
            return fallback;
        }
    }

    public Properties properties() {
        final Properties properties = new Properties();
        properties.setProperty("mode", this.remote ? "1" : "0");
        properties.setProperty("drive", this.drive);
        properties.setProperty("channel", this.channel);
        properties.setProperty("block", Integer.toString(this.block));
        properties.setProperty("level", Integer.toString(this.level));
        properties.setProperty("cache", Integer.toString(this.cache));
        properties.setProperty("uploads", Integer.toString(this.uploads));
        properties.setProperty("downloads", Integer.toString(this.downloads));
        properties.setProperty("retries", Integer.toString(this.retries));

        this.cleanup.store(properties);

        return properties;
    }
}
