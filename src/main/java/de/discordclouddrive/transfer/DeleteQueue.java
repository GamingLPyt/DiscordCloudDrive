package de.discordclouddrive.transfer;

import de.discordclouddrive.configuration.CleanupSettings;
import de.discordclouddrive.database.entity.DeleteJob;
import de.discordclouddrive.database.repository.DeletionRepository;
import de.discordclouddrive.exception.RetryAfterException;
import de.discordclouddrive.exception.TemporaryNetworkException;
import de.discordclouddrive.storage.block.BlockCodec;
import de.discordclouddrive.storage.provider.Storage;
import lombok.RequiredArgsConstructor;

import java.io.IOException;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

@RequiredArgsConstructor
public final class DeleteQueue implements AutoCloseable {

    private final CleanupSettings settings;
    private final DeletionRepository repository;
    private final Storage storage;
    private final BlockCodec codec;
    private final TransferStatus status;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(
        Thread.ofPlatform().name("delete-scheduler").daemon().factory());
    private final ExecutorService workers = Executors.newVirtualThreadPerTaskExecutor();
    private final AtomicInteger active = new AtomicInteger();

    @FunctionalInterface
    public interface Claim {
        DeleteJob next() throws IOException;
    }

    @FunctionalInterface
    public interface Maintenance {
        void run() throws IOException;
    }

    public void start(final Claim claim, final Maintenance maintenance) {
        this.scheduler.scheduleWithFixedDelay(() -> {
            try {
                if (this.status.isPaused()) return;
                maintenance.run();
                if (!this.settings.automatic()) return;
                this.retry(claim);
            } catch (final IOException | RuntimeException failure) {
                if (!this.scheduler.isShutdown()) this.status.problem(failure);
            }
        }, 0, this.settings.intervalSeconds(), TimeUnit.SECONDS);
    }

    public synchronized void retry(final Claim claim) {
        final int free = this.settings.parallelism() - this.active.get();
        for (int index = 0; index < free; index++) {
            this.active.incrementAndGet();
            this.workers.execute(() -> this.drain(claim));
        }
    }

    private void drain(final Claim claim) {
        try {
            while (!this.status.isPaused() && !this.scheduler.isShutdown()) {
                final DeleteJob job = claim.next();
                if (job == null) return;
                this.process(job);
            }
        } catch (final IOException | RuntimeException failure) {
            if (!this.scheduler.isShutdown()) this.status.problem(failure);
        } finally {
            this.active.decrementAndGet();
        }
    }

    public boolean process(final DeleteJob job) throws IOException {
        try {
            this.repository.verify(job);
            final long bytes = this.storage.removeVerified(job.reference(), job.hash(), this.codec, () -> this.repository.verify(job));
            this.repository.complete(job, bytes);

            return bytes > 0;
        } catch (final RetryAfterException limit) {
            this.repository.postpone(job, limit.getDeadline());
        } catch (final IOException | RuntimeException failure) {
            if (Thread.currentThread().isInterrupted() || this.scheduler.isShutdown()) {
                this.repository.postpone(job, 0);
                return false;
            }

            final boolean retry = failure instanceof TemporaryNetworkException && job.attempts() < this.settings.retries();
            final long delay = Math.min(3_600_000L, 2000L << Math.min(job.attempts(), 11));
            this.repository.failed(job, TransferStatus.describe(failure), retry ? System.currentTimeMillis() + delay : 0);
            if (!retry) this.status.problem(failure);
        }

        return false;
    }

    @Override
    public void close() {
        this.scheduler.shutdownNow();
        this.scheduler.close();
        this.workers.shutdownNow();
        this.workers.close();
    }
}
