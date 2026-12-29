package de.discordclouddrive.filesystem;

import de.discordclouddrive.service.Vault;

import java.nio.file.Path;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

public final class WindowsDrive extends FuseDrive {

    public WindowsDrive(final Vault vault, final Path profile) {
        super(vault, profile);
    }
}
