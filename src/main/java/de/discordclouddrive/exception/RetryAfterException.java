package de.discordclouddrive.exception;

import de.discordclouddrive.configuration.Language;
import lombok.Getter;

import java.io.IOException;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

@Getter
public final class RetryAfterException extends IOException {

    private final long deadline;

    public RetryAfterException(final long deadline) {
        super(Language.text("rateLimited"));
        this.deadline = deadline;
    }
}
