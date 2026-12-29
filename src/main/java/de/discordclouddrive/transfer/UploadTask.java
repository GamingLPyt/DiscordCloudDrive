package de.discordclouddrive.transfer;

import de.discordclouddrive.configuration.Language;
import de.discordclouddrive.database.entity.Entry;
import de.discordclouddrive.database.repository.BlockRepository;
import de.discordclouddrive.storage.block.BlockStore;
import de.discordclouddrive.storage.cache.StagingArea;
import lombok.RequiredArgsConstructor;

import java.io.IOException;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

@RequiredArgsConstructor
public final class UploadTask implements AutoCloseable {

    private final Entry entry;
    private final int width;
    private final StagingArea staging;
    private final BlockStore blocks;
    private final TransferStatus status;
    private final BlockRepository repository;
    private volatile boolean cancelled;

    public synchronized void cancel() {
        this.cancelled = true;
    }

    public boolean stopped() {
        return this.cancelled || this.status.isPaused() || Thread.currentThread().isInterrupted();
    }

    public void upload() throws IOException {
        final long count = this.entry.size() == 0 ? 0 : (this.entry.size() - 1) / this.width + 1;

        for (long sequence = 0; sequence < count; sequence++) {
            final long offset = sequence * this.width;
            final byte[] block;

            synchronized (this) {
                if (this.stopped()) {
                    this.cancel();
                    return;
                }

                final int length = (int) Math.min(this.entry.size() - offset, this.width);
                block = this.staging.read(this.entry.id(), offset, length);
            }
            this.status.setActivity(this.entry.name() + " · Block " + (sequence + 1) + " / " + count);
            this.blocks.save(this.entry.id(), sequence, block);
        }
    }

    public void commit() throws IOException {
        if (this.stopped()) return;
        final long id = this.entry.id();

        if (this.staging.current(this.entry).size() != this.entry.size())
            throw new IOException(Language.text("stagingChanged"));

        this.repository.finish(id, this.entry.size(), this.width);
        this.staging.discard(id);
    }

    @Override
    public void close() throws IOException {
        this.repository.discardUpload(this.entry.id());
    }
}
