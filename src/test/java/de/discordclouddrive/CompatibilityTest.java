package de.discordclouddrive;

import de.discordclouddrive.configuration.Settings;
import de.discordclouddrive.configuration.SettingsStore;
import de.discordclouddrive.service.Vault;
import de.discordclouddrive.storage.provider.LocalStorage;
import de.discordclouddrive.transfer.TransferStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

class CompatibilityTest {

    @TempDir
    Path folder;

    private Vault open(final Path directory) throws IOException {
        return new Vault(directory, "Kompatibilitaet".toCharArray(), 0, 256, 1, 1,
                new LocalStorage(this.folder.resolve("blocks")), new TransferStatus());
    }

    private void copy(final String name) throws IOException {
        try (final InputStream input = this.getClass().getResourceAsStream("/v1/" + name)) {
            Files.copy(Objects.requireNonNull(input), this.folder.resolve(name));
        }
    }

    @Test
    void readsOriginalDatabaseAndEncryptedBlocksThenRestoresBackup() throws IOException {
        Files.createDirectory(this.folder.resolve("blocks"));
        this.copy("index.db");
        this.copy("blocks/47ca38d2-9ae8-492d-98e3-8e19400b385d.bin");
        this.copy("blocks/60ff2b1c-780e-4897-810b-5de112ff7bff.bin");
        final byte[] expected = new byte[515];
        expected[514] = 77;
        final Path restored = Files.createDirectory(this.folder.resolve("restored"));
        try (final Vault vault = this.open(this.folder)) {
            final long id = vault.stat("/alt.bin").id();
            assertArrayEquals(expected, vault.read(id, 0, expected.length));
            vault.write(id, 512, new byte[]{12});
            assertThrows(IOException.class, () -> vault.backup(restored.resolve("index.db")));
            vault.sync(id);
            vault.backup(restored.resolve("index.db"));
            assertThrows(IOException.class, () -> vault.backup(restored.resolve("index.db")));
        }
        try (final Vault vault = this.open(restored)) {
            expected[512] = 12;
            assertArrayEquals(expected, vault.read(vault.stat("/Alt.bin").id(), 0, expected.length));
        }
    }

    @Test
    void rejectsMissingOrDamagedIndexWithoutCreatingReplacement() throws IOException {
        Files.createDirectory(this.folder.resolve("staging"));
        assertThrows(IOException.class, () -> this.open(this.folder));
        final Path index = this.folder.resolve("index.db");
        assertFalse(Files.exists(index));
        final byte[] corrupt = new byte[8192];
        corrupt[0] = 45;
        Files.write(index, corrupt);
        assertThrows(IOException.class, () -> this.open(this.folder));
        assertArrayEquals(corrupt, Files.readAllBytes(index));
    }

    @Test
    void exclusiveProfileLockIsReleasedEvenAfterLoginFailure() throws IOException {
        try (final Vault first = this.open(this.folder)) {
            assertThrows(IOException.class, () -> this.open(this.folder));
            assertEquals(0, first.pending());
        }
        final char[] password = "Falsches Passwort".toCharArray();
        assertThrows(IOException.class, () -> new Vault(this.folder, password, 1, 128, 0, 1,
                new LocalStorage(this.folder.resolve("blocks")), new TransferStatus()));
        assertArrayEquals(new char[password.length], password);
        try (final Vault reopened = this.open(this.folder)) {
            assertEquals(0, reopened.pending());
        }
    }

    @Test
    void settingsKeepLegacyProfileAndIgnoreInvalidNumbers() throws IOException {
        final Path legacy = Files.createDirectories(this.folder.resolve("CloudDrive/discord-123"));
        Files.writeString(legacy.getParent().resolve("settings.properties"),
                "mode=1\nchannel=123\ndrive=Z:\nlevel=abc\ncache=900\nblock=19\nretries=8\ntoken=ignored\n");
        final SettingsStore store = new SettingsStore(this.folder);
        final Settings settings = store.load();
        assertEquals(new Settings(true, "Z:", "123", 19, 3, 128, 1, 2, 8), settings);
        assertEquals(legacy, store.profile(settings));
        store.save(settings);
        assertEquals(settings, store.load());
        assertFalse(Files.readString(this.folder.resolve("DiscordCloudDrive/settings.properties")).contains("token"));
        assertEquals(legacy, store.profile(settings));
    }
}
