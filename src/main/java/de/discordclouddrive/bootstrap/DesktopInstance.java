package de.discordclouddrive.bootstrap;

import de.discordclouddrive.configuration.Language;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;

import static java.nio.file.StandardOpenOption.*;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

@Slf4j
public final class DesktopInstance implements AutoCloseable {

    private final FileChannel lock;
    private final Path signal;
    private Thread listener;

    public DesktopInstance(final Path home) throws IOException {
        Files.createDirectories(home);
        this.lock = FileChannel.open(home.resolve("desktop.lock"), CREATE, WRITE);
        this.signal = home.resolve("show-window");
    }

    public boolean acquire(final boolean background) throws IOException {
        try {
            if (this.lock.tryLock() != null) return true;
        } catch (final OverlappingFileLockException _) {
            log.debug(Language.text("alreadyRunning"));
        }

        if (!background) Files.write(this.signal, new byte[0], CREATE, WRITE);

        return false;
    }

    public void listen(final Runnable show) {
        this.listener = Thread.startVirtualThread(() -> {
            try {
                while (!Thread.currentThread().isInterrupted()) {
                    if (Files.deleteIfExists(this.signal)) show.run();
                    Thread.sleep(800);
                }
            } catch (final InterruptedException _) {
                Thread.currentThread().interrupt();
            } catch (final IOException failure) {
                log.warn(Language.text("activationFailed"), failure);
            }
        });
    }

    @Override
    public void close() throws IOException {
        if (this.listener != null) this.listener.interrupt();
        this.lock.close();
    }
}
