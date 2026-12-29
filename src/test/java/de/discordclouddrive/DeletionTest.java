package de.discordclouddrive;

import de.discordclouddrive.configuration.CleanupSettings;
import de.discordclouddrive.configuration.Settings;
import de.discordclouddrive.database.Database;
import de.discordclouddrive.exception.TemporaryNetworkException;
import de.discordclouddrive.service.Vault;
import de.discordclouddrive.storage.provider.LocalStorage;
import de.discordclouddrive.storage.provider.Storage;
import de.discordclouddrive.transfer.TransferStatus;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.io.IOException;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.concurrent.*;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

@Timeout(20)
class DeletionTest {

    private static final CleanupSettings TRASH = new CleanupSettings(true, 7, true, true, 2, 4, 1, false);
    private static final byte[] CONTENT = {1, 2, 3, 4};
    @TempDir
    Path folder;

    private Vault open(final Storage storage, final CleanupSettings settings) throws IOException {
        return new Vault(this.folder, "Testpasswort".toCharArray(), 3, 4, 0, 2, storage, new TransferStatus(), settings);
    }

    private Vault open() throws IOException {
        return this.open(new LocalStorage(this.folder.resolve("blocks")), CleanupSettings.DEFAULT);
    }

    private static long write(final Vault vault, final String path) throws IOException {
        final long id = vault.create(path, false);
        vault.write(id, 0, CONTENT);
        vault.sync(id);

        return id;
    }

    private static void waitForDeletion(final Vault vault) throws Exception {
        for (int attempt = 0; attempt < 150 && vault.deletions().completed() == 0; attempt++) Thread.sleep(40);
        assertEquals(1, vault.deletions().completed());
        assertTrue(vault.deletions().bytes() > CONTENT.length);
    }

    @Test
    void cleanupBeforeReleasePreservesOldHandleOnly() throws IOException {
        try (final Vault vault = this.open()) {
            vault.create("/Fotos", true);
            final long folderId = vault.openDirectory("/fotos");
            final long id = write(vault, "/Fotos/bild");
            vault.open("/fotos/bild");
            vault.open("/fotos/bild");
            assertThrows(DirectoryNotEmptyException.class, () -> vault.remove("/fotos", true));
            vault.remove("\\Fotos\\BILD", false);
            assertThrows(NoSuchFileException.class, () -> vault.stat("/fotos/bild"));
            vault.remove("//Fotos/", true);
            assertTrue(vault.children(folderId).isEmpty());
            assertTrue(vault.list("/").isEmpty());
            vault.release(folderId);
            vault.create("/Fotos", true);
            final long replacement = vault.create("/Fotos/bild", false);
            vault.flush(id);
            vault.release(id);
            assertArrayEquals(CONTENT, vault.read(id, 0, CONTENT.length));
            assertEquals(0, vault.deletions().pending());
            vault.release(id);
            assertEquals(1, vault.deletions().pending());
            assertEquals(replacement, vault.stat("/Fotos/bild").id());
            assertThrows(AccessDeniedException.class, () -> vault.remove("/", true));
            assertThrows(AccessDeniedException.class, () -> vault.remove("/Fotos/../", true));
        }
    }

    @Test
    void overwriteAndMoveDoNotRemoveNewVersion() throws IOException {
        try (final Vault vault = this.open()) {
            final long old = write(vault, "/existing");
            vault.open("/existing");
            final long next = vault.create("/temp", false);
            vault.write(next, 0, new byte[]{9});
            vault.sync(next);
            vault.move("/temp", "/existing");
            vault.move("/existing", "/renamed");
            assertArrayEquals(CONTENT, vault.read(old, 0, 4));
            vault.release(old);
            assertEquals(1, vault.clean());
            assertArrayEquals(new byte[]{9}, vault.read(next, 0, 1));
            vault.truncate(next, 0);
            vault.sync(next);
            assertEquals(1, vault.clean());
        }
    }

    @Test
    void simultaneousDeletesRetainSharedDataUntilLastReference() throws Exception {
        try (final Vault vault = this.open();
             final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            final long keep = write(vault, "/keep");
            final List<Future<?>> operations = new ArrayList<>();
            for (int index = 0; index < 12; index++) {
                final String path = "/data" + index;
                write(vault, path);
                operations.add(executor.submit(() -> {
                    vault.remove(path, false);
                    return null;
                }));
            }
            for (final Future<?> operation : operations) operation.get();

            assertEquals(0, vault.deletions().pending());
            assertArrayEquals(CONTENT, vault.read(keep, 0, 4));
            vault.remove("/keep", false);
            assertEquals(1, vault.deletions().pending());
            write(vault, "/reused");
            assertEquals(0, vault.deletions().pending());
            vault.remove("/reused", false);
            vault.start();
            waitForDeletion(vault);
        }
    }

    @Test
    void recycleTreeAndRestoreWithoutOverwriting() throws IOException {
        final LocalStorage storage = new LocalStorage(this.folder.resolve("blocks"));
        final long top;
        try (final Vault vault = this.open(storage, TRASH)) {
            top = vault.create("/A", true);
            vault.create("/A/B", true);
            write(vault, "/A/B/file");
            vault.remove("/A/B/file", false);
            vault.remove("/A/B", true);
            vault.remove("/A", true);
            assertEquals(3, vault.trash().size());
            assertEquals(0, vault.clean());
        }
        try (final Vault vault = this.open(storage, TRASH)) {
            vault.restore(top);
            assertTrue(vault.trash().isEmpty());
            final long file = vault.stat("/A/B/file").id();
            assertArrayEquals(CONTENT, vault.read(file, 0, 4));
            vault.remove("/A/B/file", false);
            final long replacement = vault.create("/A/B/file", false);
            assertThrows(FileAlreadyExistsException.class, () -> vault.restore(file));
            vault.emptyTrash();
            assertEquals(1, vault.clean());
            assertEquals(replacement, vault.stat("/A/B/file").id());
        }
    }

    @Test
    void unsentStagingAndInterruptedCleanupSurviveRestartCorrectly() throws IOException {
        try (final Vault vault = this.open()) {
            final long file = vault.create("/new", false);
            vault.write(file, 0, CONTENT);
            vault.remove("/new", false);
            assertTrue(Files.notExists(this.folder.resolve("staging/" + file + ".part")));
            write(vault, "/old");
            vault.open("/old");
            vault.remove("/old", false);
        }
        try (final Vault vault = this.open()) {
            assertEquals(1, vault.deletions().pending());
        }
        try (final Database database = new Database(this.folder)) {
            database.execute("delete from blocks");
            database.execute("update deletions set state='PROCESSING'");
        }
        try (final Vault vault = this.open()) {
            assertEquals(1, vault.clean());
        }
    }

    private final class Delayed implements Storage {

        private final LocalStorage local = new LocalStorage(DeletionTest.this.folder.resolve("blocks"));
        private final CountDownLatch started = new CountDownLatch(1);
        private final CountDownLatch resume = new CountDownLatch(1);
        private volatile String blocked = "";

        private void await(final String operation) throws IOException {
            if (!operation.equals(this.blocked)) return;
            this.started.countDown();
            try {
                if (!this.resume.await(5, TimeUnit.SECONDS)) throw new IOException("Zeitüberschreitung");
            } catch (final InterruptedException failure) {
                Thread.currentThread().interrupt();
                throw new IOException(failure);
            }
        }

        @Override
        public String put(final byte[] block) throws IOException {
            this.await("put");
            return this.local.put(block);
        }

        @Override
        public byte[] get(final String reference) throws IOException {
            this.await("get");
            return this.local.get(reference);
        }

        @Override
        public void remove(final String reference) throws IOException {
            this.await("remove");
            if (this.blocked.equals("offline")) throw new TemporaryNetworkException("Offline", new IOException());
            if (this.blocked.equals("denied")) throw new AccessDeniedException("Keine Rechte");
            this.local.remove(reference);
        }
    }

    @Test
    void deletingDuringUploadTracksLateResponse() throws Exception {
        final Delayed storage = new Delayed();
        try (final Vault vault = this.open(storage, CleanupSettings.DEFAULT);
             final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            storage.blocked = "put";
            final Future<Long> result = executor.submit(() -> write(vault, "/upload"));
            assertTrue(storage.started.await(3, TimeUnit.SECONDS));
            vault.remove("/upload", false);
            storage.resume.countDown();
            result.get();
            assertEquals(1, vault.clean());
            assertEquals(0, vault.pending());
        }
    }

    @Test
    void deletionWaitsForActiveDownload() throws Exception {
        final Delayed storage = new Delayed();
        try (final Vault vault = this.open(storage, CleanupSettings.DEFAULT);
             final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            final long file = write(vault, "/download");
            storage.blocked = "get";
            final Future<byte[]> result = executor.submit(() -> vault.read(file, 0, 4));
            assertTrue(storage.started.await(3, TimeUnit.SECONDS));
            vault.remove("/download", false);
            vault.start();
            Thread.sleep(250);
            assertEquals(0, vault.deletions().completed());
            storage.resume.countDown();
            assertArrayEquals(CONTENT, result.get());
            waitForDeletion(vault);
        }
    }

    @Test
    void claimedBlockCannotBeReused() throws Exception {
        final Delayed storage = new Delayed();
        try (final Vault vault = this.open(storage, CleanupSettings.DEFAULT)) {
            write(vault, "/old");
            vault.remove("/old", false);
            storage.blocked = "remove";
            vault.start();
            assertTrue(storage.started.await(3, TimeUnit.SECONDS));
            final long file = write(vault, "/new");
            storage.resume.countDown();
            waitForDeletion(vault);
            assertArrayEquals(CONTENT, vault.read(file, 0, 4));
        }
    }

    @Test
    void networkBackoffSurvivesRestartAndPermissionFailuresRequireRetry() throws Exception {
        final Delayed storage = new Delayed();
        try (final Vault vault = this.open(storage, TRASH)) {
            write(vault, "/file");
            vault.remove("/file", false);
            vault.emptyTrash();
            storage.blocked = "offline";
            assertEquals(0, vault.clean());
            assertEquals(1, vault.deletions().pending());
        }
        try (final Vault vault = this.open(storage, TRASH)) {
            storage.blocked = "denied";
            vault.start();
            for (int attempt = 0; attempt < 100 && vault.deletions().failed() == 0; attempt++) Thread.sleep(50);
            assertEquals(1, vault.deletions().failed());
            storage.blocked = "";
            vault.retry();
            waitForDeletion(vault);
        }
    }

    @Test
    void failedQueueInsertRollsBackRemoval() throws IOException {
        try (final Vault vault = this.open()) {
            write(vault, "/kept");
            try (final Database database = new Database(this.folder)) {
                database.execute("""
                    create trigger refuse before insert on deletions begin
                        select raise(abort,'Test');
                    end
                    """);
            }
            assertThrows(IOException.class, () -> vault.remove("/kept", false));
            assertArrayEquals(CONTENT, vault.read(vault.stat("/kept").id(), 0, 4));
        }
    }

    @Test
    void trashExpiryRespectsManualBlockCleanup() throws Exception {
        final CleanupSettings settings = new CleanupSettings(true, 5, true, false, 1, 2, 1, true);
        final LocalStorage storage = new LocalStorage(this.folder.resolve("blocks"));
        try (final Vault vault = this.open(storage, settings)) {
            write(vault, "/expired");
            vault.remove("/expired", false);
        }
        try (final Database database = new Database(this.folder)) {
            database.execute("update removed set deleted=1");
        }
        try (final Vault vault = this.open(storage, settings)) {
            vault.start();
            for (int attempt = 0; attempt < 60 && !vault.trash().isEmpty(); attempt++) Thread.sleep(50);
            assertTrue(vault.trash().isEmpty());
            assertEquals(1, vault.deletions().pending());
            assertEquals(1, vault.clean());
        }
    }

    @Test
    void cleanupSettingsRoundTrip() {
        final Settings settings = new Settings(false, "X:", "", 8, 3, 128, 1, 2, 4, TRASH);
        assertEquals(settings, Settings.from(settings.properties()));
        assertTrue(CleanupSettings.DEFAULT.automatic());
    }
}
