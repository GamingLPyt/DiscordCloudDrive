package de.discordclouddrive.storage.block;

import de.discordclouddrive.configuration.Language;
import de.discordclouddrive.database.entity.Part;
import de.discordclouddrive.database.repository.BlockRepository;
import de.discordclouddrive.storage.cache.BlockCache;
import de.discordclouddrive.storage.provider.Storage;
import de.discordclouddrive.transfer.TransferStatus;
import lombok.RequiredArgsConstructor;

import java.io.IOException;
import java.util.concurrent.*;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

@RequiredArgsConstructor
public final class BlockStore {

    private final BlockRepository repository;
    private final BlockCodec codec;
    private final Storage storage;
    private final BlockCache cache;
    private final TransferStatus status;
    private final ConcurrentMap<String, FutureTask<String>> uploads = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, FutureTask<byte[]>> downloads = new ConcurrentHashMap<>();

    public byte[] load(final Part part) throws IOException {
        final byte[] cached = this.cache.get(part.hash());

        if (cached != null) return cached;

        return once(this.downloads, part.hash(), () -> {
            final byte[] encrypted;
            this.status.getDownloads().incrementAndGet();
            try {
                encrypted = this.storage.get(part.reference());
            } finally {
                this.status.getDownloads().decrementAndGet();
            }
            final byte[] block = this.codec.decode(encrypted, part.hash());

            this.status.getDownloaded().addAndGet(encrypted.length);
            this.cache.put(part.hash(), block);

            return block;
        });
    }

    public void save(final long file, final long sequence, final byte[] block) throws IOException {
        final String hash = BlockCodec.hash(block);

        this.repository.recordPart(file, sequence, hash);
        once(this.uploads, hash, () -> {
            if (this.repository.reference(hash) != null) return hash;

            final byte[] encoded = this.codec.encode(block);
            final String reference = this.storage.put(encoded);

            this.repository.track(hash, reference);
            this.codec.decode(this.storage.get(reference), hash);
            this.repository.add(hash, reference);
            this.status.getUploaded().addAndGet(encoded.length);

            return hash;
        });
    }

    private static <T> T once(final ConcurrentMap<String, FutureTask<T>> tasks, final String hash, final Callable<T> operation) throws IOException {
        final FutureTask<T> task = new FutureTask<>(operation);
        final FutureTask<T> existing = tasks.putIfAbsent(hash, task);

        try {
            if (existing == null) task.run();

            return (existing == null ? task : existing).get();
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();

            throw new IOException(Language.text("transferCancelled"), exception);
        } catch (final ExecutionException exception) {
            if (exception.getCause() instanceof final IOException failure) throw failure;
            if (exception.getCause() instanceof final Error error) throw error;

            throw new IOException(Language.text("blockFailed"), exception.getCause());
        } finally {
            if (existing == null) tasks.remove(hash, task);
        }
    }

    public void invalidate(final String hash) {
        this.cache.remove(hash);
    }
}
