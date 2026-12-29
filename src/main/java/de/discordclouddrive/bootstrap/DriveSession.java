package de.discordclouddrive.bootstrap;

import de.discordclouddrive.configuration.Language;
import de.discordclouddrive.configuration.Host;
import de.discordclouddrive.configuration.Settings;
import de.discordclouddrive.filesystem.FuseDrive;
import de.discordclouddrive.discord.client.DiscordStorage;
import de.discordclouddrive.filesystem.DriveIcon;
import de.discordclouddrive.filesystem.WindowsDrive;
import de.discordclouddrive.service.Vault;
import de.discordclouddrive.storage.block.BlockCodec;
import de.discordclouddrive.storage.provider.LocalStorage;
import de.discordclouddrive.storage.provider.Storage;
import de.discordclouddrive.transfer.TransferStatus;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

public record DriveSession(Path root, Path profile, Vault vault, FuseDrive drive) implements AutoCloseable {

    public static DriveSession mount(final Settings settings, final Path profile, final char[] password, final char[] token) throws IOException {
        try {
            final Path root = Host.mountPoint(settings.drive(), profile);

            return attach(root, profile, open(settings, profile, password, token));
        } finally {
            Arrays.fill(password, '\0');
            Arrays.fill(token, '\0');
        }
    }

    public static Vault open(final Settings settings, final Path profile, final char[] password, final char[] token) throws IOException {
        final TransferStatus status = new TransferStatus();
        final Storage storage = settings.remote() ? new DiscordStorage(new String(token), settings.channel(), settings.retries(), settings.downloads(), status, DiscordStorage.API) : new LocalStorage(profile.resolve("blocks"));

        try {
            if (storage instanceof final DiscordStorage discord) discord.check();

            return new Vault(profile, password, settings.level(), settings.block() * BlockCodec.MIB, settings.cache(), settings.uploads(), storage, status, settings.cleanup());
        } catch (final IOException | RuntimeException | Error failure) {
            try (storage) {
                throw failure;
            }
        }
    }

    static DriveSession attach(final Settings settings, final Path profile, final Vault vault) throws IOException {
        final Path root;
        try {
            root = Host.mountPoint(settings.drive(), profile);
        } catch (final IOException | RuntimeException failure) {
            try (vault) {
                throw failure;
            }
        }

        return attach(root, profile, vault);
    }

    private static DriveSession attach(final Path root, final Path profile, final Vault vault) throws IOException {
        try {
            final FuseDrive drive = Host.WINDOWS ? new WindowsDrive(vault, profile) : new FuseDrive(vault, profile);

            try {
                drive.mount(root, false, false, Host.options());
                if (!Files.isDirectory(root) || !Host.WINDOWS && Files.getFileStore(root).equals(Files.getFileStore(root.getParent())))
                    throw new IOException(Language.text("mountFailed"));
                vault.start();
                DriveIcon.apply(root);
                return new DriveSession(root, profile, vault, drive);
            } catch (final IOException | RuntimeException | Error failure) {
                try {
                    drive.umount();
                } catch (final RuntimeException | LinkageError cleanup) {
                    failure.addSuppressed(cleanup);
                }
                throw failure;
            }
        } catch (final IOException | RuntimeException | Error failure) {
            try (vault) {
                throw failure;
            }
        }
    }

    public void backup(final Path destination) throws IOException {
        if (destination.toAbsolutePath().normalize().startsWith(this.root))
            throw new IOException(Language.text("backupOutside"));

        this.vault.backup(destination);
    }

    @Override
    public void close() throws IOException {
        if (this.vault.hasOpenFiles()) throw new IOException(Language.text("closeFiles"));

        this.drive.umount();
        DriveIcon.apply(null);
        this.vault.close();
    }
}
