package de.discordclouddrive.exception;

import java.io.IOException;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

public final class TemporaryNetworkException extends IOException {

    public TemporaryNetworkException(final String message, final IOException cause) {
        super(message, cause);
    }
}
