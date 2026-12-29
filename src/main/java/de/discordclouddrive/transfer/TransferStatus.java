package de.discordclouddrive.transfer;

import de.discordclouddrive.configuration.Language;
import lombok.extern.slf4j.Slf4j;
import lombok.Getter;
import lombok.Setter;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

@Getter
@Slf4j
public final class TransferStatus {

    @Setter
    private volatile String activity = Language.text("ready");
    @Setter
    private volatile boolean paused;
    @Setter
    private volatile boolean offline;
    private volatile String error = "";
    private final AtomicInteger uploads = new AtomicInteger();
    private final AtomicInteger downloads = new AtomicInteger();
    private final AtomicLong until = new AtomicLong();
    private final AtomicLong uploaded = new AtomicLong();
    private final AtomicLong downloaded = new AtomicLong();

    public void clearError() {
        this.error = "";
    }

    public static String describe(final Throwable failure) {
        final String message = failure.getMessage();

        return failure.getClass().getSimpleName() + " · " + (message == null ? Language.text("errors") : message.replaceAll("https?://\\S+", "[URL]"));
    }

    public void problem(final Throwable failure) {
        this.error = describe(failure);
        log.warn("{}", this.error);
    }

    public String display() {
        final long remaining = this.until.get() - System.currentTimeMillis();
        if (remaining > 0) return Language.text("apiLimit") + (remaining + 999) / 1000 + " s";

        if (this.paused) return Language.text("paused");
        if (this.offline) return Language.text("offline");
        if (!this.error.isBlank()) return Language.text("failed");
        if (this.downloads.get() > 0) return Language.text("loading");

        return this.activity;
    }
}
