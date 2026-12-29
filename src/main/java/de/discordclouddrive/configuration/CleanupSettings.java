package de.discordclouddrive.configuration;

import java.util.Properties;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

public record CleanupSettings(boolean trash, int retentionDays, boolean expire, boolean automatic, int parallelism,
                              int retries, int intervalSeconds, boolean tray) {

    public static final CleanupSettings DEFAULT = new CleanupSettings(false, 30, true, true, 1, 6, 5, true);

    public CleanupSettings {
        if (retentionDays < 1 || retentionDays > 3650 || parallelism < 1 || parallelism > Settings.MAX_PARALLEL || retries < 0 || retries > 20 || intervalSeconds < 1 || intervalSeconds > 3600)
            throw new IllegalArgumentException(Language.text("cleanupInvalid"));
    }

    static CleanupSettings from(final Properties properties) {
        return new CleanupSettings(Boolean.parseBoolean(properties.getProperty("trash")),
            Settings.number(properties, "retentionDays", DEFAULT.retentionDays, 1, 3650),
            Boolean.parseBoolean(properties.getProperty("expire", "true")),
            Boolean.parseBoolean(properties.getProperty("automaticDelete", "true")),
            Settings.number(properties, "deleteParallelism", DEFAULT.parallelism, 1, Settings.MAX_PARALLEL),
            Settings.number(properties, "deleteRetries", DEFAULT.retries, 0, 20),
            Settings.number(properties, "cleanupSeconds", DEFAULT.intervalSeconds, 1, 3600),
            Boolean.parseBoolean(properties.getProperty("tray", "true")));
    }

    void store(final Properties properties) {
        properties.setProperty("trash", Boolean.toString(this.trash));
        properties.setProperty("retentionDays", Integer.toString(this.retentionDays));
        properties.setProperty("expire", Boolean.toString(this.expire));
        properties.setProperty("automaticDelete", Boolean.toString(this.automatic));
        properties.setProperty("deleteParallelism", Integer.toString(this.parallelism));
        properties.setProperty("deleteRetries", Integer.toString(this.retries));
        properties.setProperty("cleanupSeconds", Integer.toString(this.intervalSeconds));
        properties.setProperty("tray", Boolean.toString(this.tray));
    }
}
