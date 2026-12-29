package de.discordclouddrive.database.entity;

import de.discordclouddrive.configuration.Language;
import java.time.format.DateTimeFormatter;
import java.time.Instant;
import java.time.ZoneId;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

public record TrashItem(long id, long parent, String path, long deleted, boolean directory) {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZoneId.systemDefault());

    @Override
    public String toString() {
        return DATE.format(Instant.ofEpochMilli(this.deleted)) + "   ·   " + (this.directory ? Language.text("folder") : "") + this.path;
    }
}
