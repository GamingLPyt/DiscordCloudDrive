package de.discordclouddrive.exception;

import java.io.IOException;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

public final class InvalidBlockException extends IOException {

    public InvalidBlockException(final String message) {
        super(message);
    }

    public InvalidBlockException(final String message, final Throwable cause) {
        super(message, cause);
    }
}
