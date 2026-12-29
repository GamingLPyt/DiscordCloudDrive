package de.discordclouddrive.transfer;

import de.discordclouddrive.configuration.Language;
import de.discordclouddrive.exception.TemporaryNetworkException;
import lombok.RequiredArgsConstructor;

import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.concurrent.*;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

@RequiredArgsConstructor
public final class UploadQueue implements AutoCloseable {

    private static final long INTERVAL_MILLIS = 500;
    private static final long NETWORK_RETRY_SECONDS = 60;
    private final int parallelism;
    private final TransferStatus status;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().name("upload-scheduler").daemon().factory());
    private final ExecutorService workers = Executors.newVirtualThreadPerTaskExecutor();
    private final Set<Long> scheduled = ConcurrentHashMap.newKeySet();
    private final ConcurrentMap<Long, Long> failed = new ConcurrentHashMap<>();

    @FunctionalInterface
    public interface Pending {
        List<Long> files() throws IOException;
    }

    @FunctionalInterface
    public interface Upload {
        void run(final long file) throws IOException;
    }

    public void start(final Pending pending, final Upload upload) {
        this.scheduler.scheduleWithFixedDelay(() -> this.dispatch(pending, upload), 0, INTERVAL_MILLIS, TimeUnit.MILLISECONDS);
    }

    private void dispatch(final Pending pending, final Upload upload) {
        if (this.status.isPaused() || this.scheduled.size() >= this.parallelism) return;

        try {
            for (final long file : pending.files()) {
                if (this.scheduled.size() >= this.parallelism) return;
                if (this.waiting(file) || !this.scheduled.add(file)) continue;

                this.workers.execute(() -> this.process(file, upload));
            }
        } catch (final IOException | RuntimeException exception) {
            if (!this.scheduler.isShutdown()) this.status.problem(exception);
        }
    }

    private void process(final long file, final Upload upload) {
        try {
            upload.run(file);
        } catch (final IOException | RuntimeException exception) {
            if (!this.workers.isShutdown()) this.status.problem(exception);
        } finally {
            this.scheduled.remove(file);

            if (this.scheduled.isEmpty()) this.status.setActivity(Language.text("ready"));
        }
    }

    public int failures() {
        return this.failed.size();
    }

    private boolean waiting(final long file) {
        final Long deadline = this.failed.get(file);
        if (deadline == null) return false;
        if (deadline == Long.MAX_VALUE || System.nanoTime() - deadline < 0) return true;

        if (!this.failed.remove(file, deadline)) return true;

        if (this.failed.isEmpty()) this.status.clearError();
        return false;
    }

    public void failed(final long file, final Throwable failure) {
        final long deadline = failure instanceof TemporaryNetworkException
            ? System.nanoTime() + TimeUnit.SECONDS.toNanos(NETWORK_RETRY_SECONDS) : Long.MAX_VALUE;

        this.failed.put(file, deadline);
    }

    public void reset(final long file) {
        this.failed.remove(file);
    }

    public void retry() {
        this.failed.clear();
        this.status.clearError();
    }

    @Override
    public void close() {
        this.scheduler.shutdownNow();
        this.workers.shutdownNow();
        this.scheduler.close();
        this.workers.close();
    }
}
