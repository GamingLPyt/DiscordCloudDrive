package de.discordclouddrive.database.entity;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

public record DeleteJob(String reference, String hash, int attempts) {
}
