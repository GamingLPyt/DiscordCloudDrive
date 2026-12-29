package de.discordclouddrive;

import com.sun.net.httpserver.HttpServer;
import de.discordclouddrive.discord.client.DiscordStorage;
import de.discordclouddrive.exception.InvalidBlockException;
import de.discordclouddrive.filesystem.WindowsDrive;
import de.discordclouddrive.service.Vault;
import de.discordclouddrive.storage.provider.LocalStorage;
import de.discordclouddrive.storage.provider.Storage;
import de.discordclouddrive.transfer.TransferStatus;
import jnr.ffi.Memory;
import jnr.ffi.Pointer;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import ru.serce.jnrfuse.struct.*;

import java.io.File;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.file.*;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

class VaultTest {

    @TempDir
    Path temp;

    Storage local() {
        return new LocalStorage(this.temp.resolve("blocks"));
    }

    Vault vault(final int width, final Storage storage) throws IOException {
        return new Vault(this.temp, "nur ein Test".toCharArray(), 3, width, 0, 2, storage, new TransferStatus());
    }

    @Test
    void roundTripAndRandomAccess() throws IOException {
        final byte[] raw = new byte[1553];
        new Random(7).nextBytes(raw);
        try (final Vault vault = this.vault(128, this.local())) {
            vault.create("/Ordner", true);
            final long id = vault.create("/Ordner/Foto 1.jpg", false);
            vault.write(id, 0, raw);
            vault.sync(id);
            vault.move("/Ordner", "/Urlaub");
            assertEquals(1, vault.list("/urlaub").size());
            assertEquals(id, vault.stat("/Urlaub/FOTO 1.JPG").id());
            assertArrayEquals(Arrays.copyOfRange(raw, 121, 300), vault.read(id, 121, 179));
            vault.backup(this.temp.resolve("backup.db"));
        }
        try (final Vault vault = this.vault(64, this.local())) {
            final long id = vault.stat("/Urlaub/Foto 1.jpg").id();
            assertArrayEquals(raw, vault.read(id, 0, 4096));
            vault.write(id, 888, new byte[]{1, 2, 3});
            vault.truncate(id, 1111);
            vault.sync(id);
            System.arraycopy(new byte[]{1, 2, 3}, 0, raw, 888, 3);
            assertArrayEquals(Arrays.copyOf(raw, 1111), vault.read(id, 0, 4096));
        }
    }

    @Test
    void badKeyRejected() throws IOException {
        try (final Vault vault = this.vault(256, this.local())) {
            assertEquals(0, vault.pending());
        }
        assertThrows(
                IOException.class,
                () -> new Vault(this.temp, "nicht richtig".toCharArray(), 3, 256, 1, 1, this.local(), new TransferStatus()));
    }

    @Test
    void dedupAndCleanup() throws IOException {
        try (final Vault vault = this.vault(128, this.local())) {
            final byte[] raw = new byte[256];
            for (final String path : List.of("/a", "/b")) {
                final long id = vault.create(path, false);
                vault.write(id, 0, raw);
                vault.sync(id);
            }
            assertEquals(1, this.temp.resolve("blocks").toFile().list().length);
            vault.remove("/a", false);
            assertEquals(0, vault.clean());
            assertArrayEquals(raw, vault.read(vault.stat("/b").id(), 0, 256));
            vault.remove("/b", false);
            assertEquals(1, vault.clean());
        }
    }

    @Test
    void interruptedUploadResumesAfterRestart() throws IOException {
        final AtomicInteger calls = new AtomicInteger();
        final Storage unreliable =
                new Storage() {
                    @Override
                    public String put(final byte[] block) throws IOException {
                        if (calls.incrementAndGet() == 2) throw new IOException("offline");
                        return VaultTest.this.local().put(block);
                    }

                    @Override
                    public byte[] get(final String reference) throws IOException {
                        return VaultTest.this.local().get(reference);
                    }

                    @Override
                    public void remove(final String reference) throws IOException {
                        VaultTest.this.local().remove(reference);
                    }
                };
        final byte[] raw = new byte[48];
        new Random(42).nextBytes(raw);
        try (final Vault vault = this.vault(16, unreliable)) {
            final long id = vault.create("/Test", false);
            vault.write(id, 0, raw);
            assertThrows(IOException.class, () -> vault.sync(id));
            assertEquals(1, vault.pending());
        }
        try (final Vault vault = this.vault(16, unreliable)) {
            final long id = vault.stat("/Test").id();
            assertArrayEquals(raw, vault.read(id, 0, 48));
            vault.sync(id);
            assertEquals(4, calls.get());
            assertEquals(0, vault.pending());
            assertArrayEquals(raw, vault.read(id, 0, 48));
        }
    }

    @Test
    void atomicReplaceAndPathRules() throws IOException {
        try (final Vault vault = this.vault(10, this.local())) {
            vault.create("/A", true);
            vault.create("/A/Sub", true);
            assertThrows(AccessDeniedException.class, () -> vault.move("/A", "/A/Sub/C"));
            assertThrows(DirectoryNotEmptyException.class, () -> vault.remove("/A", true));
            assertThrows(FileAlreadyExistsException.class, () -> vault.create("/a", false));
            assertThrows(AccessDeniedException.class, () -> vault.create("/NUL", false));
            vault.create("/A/X", false);
            final long id = vault.create("/tmp", false);
            vault.move("/tmp", "/A/X");
            assertEquals(id, vault.stat("/A/X").id());
        }
    }

    @Test
    void corruptionDetected() throws IOException {
        try (final Vault vault = this.vault(1024, this.local())) {
            final long id = vault.create("/X", false);
            vault.write(id, 0, new byte[1024]);
            vault.sync(id);
            final File file = this.temp.resolve("blocks").toFile().listFiles()[0];
            final byte[] bytes = Files.readAllBytes(file.toPath());
            assertTrue(bytes.length < 1024);
            bytes[bytes.length - 1] ^= 1;
            Files.write(file.toPath(), bytes);
            assertThrows(InvalidBlockException.class, () -> vault.read(id, 0, 2));
        }
    }

    @Test
    void openFilesStayLocalUntilClosed() throws IOException, InterruptedException {
        try (final Vault vault = this.vault(4, this.local())) {
            final long id = vault.create("/a", false);
            vault.open("/a");
            vault.write(id, 0, new byte[3]);
            vault.sync(id);
            assertEquals(1, vault.pending());
            vault.release(id);
            vault.getStatus().setPaused(true);
            vault.sync(id);
            assertEquals(1, vault.pending());
            vault.getStatus().setPaused(false);
            vault.start();
            for (int attempt = 0; attempt < 100 && vault.pending() > 0; attempt++) Thread.sleep(50);
            assertEquals(0, vault.pending());
        }
    }

    @Test
    void http429DoesNotUseRetryBudget() throws IOException {
        final HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        final AtomicInteger calls = new AtomicInteger();
        server.createContext(
                "/channels/123/messages",
                exchange -> {
                    try (exchange) {
                        final int attempt = calls.incrementAndGet();
                        final byte[] payload = exchange.getRequestBody().readAllBytes();
                        if (!"Bot dummy".equals(exchange.getRequestHeaders().getFirst("Authorization"))
                                || payload.length < 30) {
                            exchange.sendResponseHeaders(401, -1);
                            return;
                        }
                        final String response =
                                attempt == 1
                                        ? "{\"retry_after\":0.15,\"global\":true}"
                                        : "{\"id\":\"55\",\"attachments\":[{\"id\":\"44\",\"size\":3}]}";
                        exchange.sendResponseHeaders(attempt == 1 ? 429 : 200, response.length());
                        exchange.getResponseBody().write(response.getBytes());
                    }
                });
        server.start();
        try (final DiscordStorage discord = new DiscordStorage("dummy", "123", 0, 1, new TransferStatus(),
                URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/"))) {
            final long start = System.nanoTime();
            assertEquals("55:44", discord.put(new byte[3]));
            assertTrue(System.nanoTime() - start >= 150_000_000);
            assertEquals(2, calls.get());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void fuseCallbacks() throws IOException {
        Assumptions.assumeTrue(Boolean.getBoolean("test.fuse"), "Requires WinFsp or libfuse2");
        try (final Vault vault = this.vault(4, this.local())) {
            final WindowsDrive drive = new WindowsDrive(vault, this.temp);
            final jnr.ffi.Runtime runtime = jnr.ffi.Runtime.getSystemRuntime();
            final FuseFileInfo fileInfo = FuseFileInfo.of(Memory.allocateDirect(runtime, 128, true));
            final FileStat stat = new FileStat(runtime);
            final Pointer buffer = Memory.allocateDirect(runtime, 12);
            assertEquals(0, drive.mkdir("/Fotos", 0755));
            assertEquals(0, drive.create("/Fotos/März", 0644, fileInfo));
            buffer.putLongLong(0, 909090L);
            assertEquals(8, drive.write("/Fotos/März", buffer, 8, 0, fileInfo));
            assertEquals(0, drive.flush("/Fotos/März", fileInfo));
            assertEquals(0, drive.release("/Fotos/März", fileInfo));
            vault.sync(fileInfo.fh.get());
            assertEquals(0, drive.getattr("/Fotos/März", stat));
            assertEquals(8, stat.st_size.longValue());
            buffer.putLongLong(0, 0);
            assertEquals(8, drive.read("/Fotos/März", buffer, 8, 0, fileInfo));
            assertEquals(909090L, buffer.getLongLong(0));
            assertEquals(0, drive.unlink("/Fotos/März"));
            assertEquals(0, drive.rmdir("/Fotos"));
            assertEquals(0, drive.mkdir("/Tests", 0755));
            final FuseFileInfo directory = FuseFileInfo.of(Memory.allocateDirect(runtime, 128, true));
            assertEquals(0, drive.opendir("/Tests", directory));
            assertEquals(0, drive.create("/Tests/file", 0644, fileInfo));
            assertEquals(-ru.serce.jnrfuse.ErrorCodes.ENOTEMPTY(), drive.rmdir("/Tests"));
            assertEquals(0, drive.unlink("/Tests/file"));
            assertEquals(-ru.serce.jnrfuse.ErrorCodes.ENOENT(), drive.getattr("/Tests/file", stat));
            assertEquals(0, drive.flush("/Tests/file", fileInfo));
            assertEquals(0, drive.fgetattr("/Tests/file", stat, fileInfo));
            assertEquals(0, drive.rmdir("/Tests"));
            assertEquals(0, drive.fgetattr("/Tests", stat, directory));
            assertEquals(0, drive.release("/Tests/file", fileInfo));
            assertEquals(0, drive.releasedir("/Tests", directory));
            assertFalse(vault.hasOpenFiles());
        }
    }
}
