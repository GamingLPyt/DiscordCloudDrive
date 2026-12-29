package de.discordclouddrive.bootstrap;

import de.discordclouddrive.service.Vault;
import de.discordclouddrive.storage.provider.LocalStorage;
import de.discordclouddrive.transfer.TransferStatus;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Random;
import java.util.stream.Stream;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

public final class SelfTest {

    private SelfTest() {
    }

    public static void run() throws IOException {
        final Path directory = Files.createTempDirectory("discordclouddrive-test");

        try (final Vault vault = new Vault(directory, "DiscordCloudDrive-test".toCharArray(), 4, 8192, 0, 1, new LocalStorage(directory.resolve("blocks")), new TransferStatus())) {
            final byte[] data = new byte[33001];
            new Random(211).nextBytes(data);
            Arrays.fill(data, 0, 12000, (byte) 88);
            vault.create("/Prüfung", true);
            final long id = vault.create("/Prüfung/Test", false);
            vault.write(id, 0, data);
            vault.sync(id);
            vault.move("/Prüfung", "/OK");

            if (vault.pending() != 0 || vault.stat("/OK/Test").id() != id || !Arrays.equals(data, vault.read(id, 0, data.length)))
                throw new AssertionError();

            System.out.println("OK: SQLite / Zstandard / AES-GCM / SHA-256 / 5 blocks / rename");
        } finally {
            try (final Stream<Path> paths = Files.walk(directory)) {
                for (final Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
    }
}
