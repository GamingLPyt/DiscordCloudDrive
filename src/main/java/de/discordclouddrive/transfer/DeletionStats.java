package de.discordclouddrive.transfer;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

public record DeletionStats(int pending, int active, int failed, long completed, long bytes, String error) {

    public static final DeletionStats EMPTY = new DeletionStats(0, 0, 0, 0, 0, "");
}
