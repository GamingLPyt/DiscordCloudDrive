package de.discordclouddrive;

import de.discordclouddrive.service.Vault;
import de.discordclouddrive.storage.block.BlockCodec;
import de.discordclouddrive.storage.cache.BlockCache;
import de.discordclouddrive.storage.provider.LocalStorage;
import de.discordclouddrive.storage.provider.Storage;
import de.discordclouddrive.transfer.TransferStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

@Timeout(20)
class TransferTest {

    @TempDir
    Path folder;

    private static final class DelayedStorage implements Storage {

        private final CountDownLatch started = new CountDownLatch(1);
        private final CountDownLatch proceed = new CountDownLatch(1);
        private final AtomicInteger uploads = new AtomicInteger();
        private final LocalStorage local;

        private DelayedStorage(final Path folder) {
            this.local = new LocalStorage(folder.resolve("blocks"));
        }

        @Override
        public String put(final byte[] block) throws IOException {
            this.uploads.incrementAndGet();
            this.started.countDown();
            try {
                if (!this.proceed.await(5, TimeUnit.SECONDS)) throw new IOException("Upload blockiert");
            } catch (final InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new IOException(exception);
            }
            return this.local.put(block);
        }

        @Override
        public byte[] get(final String reference) throws IOException {
            return this.local.get(reference);
        }

        @Override
        public void remove(final String reference) throws IOException {
            this.local.remove(reference);
        }
    }

    private Vault open(final Storage storage) throws IOException {
        return new Vault(this.folder, "Paralleltest".toCharArray(), 0, 4, 0, 2, storage, new TransferStatus());
    }

    private static Future<Void> sync(final ExecutorService executor, final Vault vault, final long file) {
        return executor.submit(() -> {
            vault.sync(file);
            return null;
        });
    }

    @Test
    void editingDuringUploadCannotCommitOldManifest() throws IOException, ExecutionException, InterruptedException {
        final DelayedStorage storage = new DelayedStorage(this.folder);
        try (final Vault vault = this.open(storage);
             final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            final long file = vault.create("/edit", false);
            vault.write(file, 0, new byte[6]);
            final Future<Void> upload = sync(executor, vault, file);
            assertTrue(storage.started.await(3, TimeUnit.SECONDS));
            try {
                assertThrows(IOException.class, vault::clean);
                vault.write(file, 3, new byte[]{1, 2});
            } finally {
                storage.proceed.countDown();
            }
            upload.get();
            assertEquals(1, vault.pending());
            vault.sync(file);
            assertEquals(0, vault.pending());
            assertArrayEquals(new byte[]{0, 0, 0, 1, 2, 0}, vault.read(file, 0, 6));
        }
    }

    @Test
    void parallelFilesShareVerifiedBlocks() throws IOException, ExecutionException, InterruptedException {
        final DelayedStorage storage = new DelayedStorage(this.folder);
        try (final Vault vault = this.open(storage);
             final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            final long first = vault.create("/first", false);
            final long second = vault.create("/second", false);
            vault.write(first, 0, new byte[8]);
            vault.write(second, 0, new byte[8]);
            final Future<Void> firstUpload = sync(executor, vault, first);
            assertTrue(storage.started.await(3, TimeUnit.SECONDS));
            final Future<Void> secondUpload = sync(executor, vault, second);
            storage.proceed.countDown();
            firstUpload.get();
            secondUpload.get();
            assertEquals(1, storage.uploads.get());
            assertEquals(0, vault.pending());
            assertArrayEquals(new byte[8], vault.read(second, 0, 8));
        }
    }

    @Test
    void streamsLargeFileWithBoundedMemory() throws IOException {
        final int width = BlockCodec.MIB;
        final int count = 128;
        final LocalStorage storage = new LocalStorage(this.folder.resolve("blocks"));
        try (final Vault vault = new Vault(this.folder, "Streamingtest".toCharArray(), 1, width, 2, 1, storage,
                new TransferStatus())) {
            final long file = vault.create("/large", false);
            final byte[] block = new byte[width];
            for (int index = 0; index < count; index++) {
                block[0] = (byte) (index % 4);
                vault.write(file, (long) index * width, block);
            }
            vault.sync(file);
            assertEquals((long) count * width, vault.byId(file).size());
            assertEquals(0, vault.pending());
            for (int index = 0; index < count; index++) {
                block[0] = (byte) (index % 4);
                assertArrayEquals(block, vault.read(file, (long) index * width, width));
            }
        }
    }

    @Test
    void readCacheEvictsLeastRecentlyUsedBlock() {
        final BlockCache cache = new BlockCache(6);
        cache.put("first", new byte[3]);
        cache.put("second", new byte[3]);
        assertNotNull(cache.get("first"));
        cache.put("third", new byte[3]);
        assertNull(cache.get("second"));
        assertNotNull(cache.get("first"));
        cache.put("large", new byte[7]);
        assertNull(cache.get("large"));
    }
}
