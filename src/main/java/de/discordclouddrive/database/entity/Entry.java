package de.discordclouddrive.database.entity;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

public record Entry(long id, long parent, String name, boolean directory, long size, long time, boolean dirty, int width) {

    public static final long ROOT = 1;

    public Entry staged(final long length) {
        return new Entry(this.id, this.parent, this.name, false, length, this.time, true, 0);
    }
}
