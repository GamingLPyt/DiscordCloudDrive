package de.discordclouddrive.database;

import de.discordclouddrive.configuration.Language;
import de.discordclouddrive.compression.BlockCompression;
import de.discordclouddrive.encryption.BlockCipher;
import de.discordclouddrive.exception.InvalidBlockException;
import de.discordclouddrive.storage.block.BlockCodec;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.OverlappingFileLockException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import static java.nio.file.StandardOpenOption.CREATE;
import static java.nio.file.StandardOpenOption.WRITE;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

public record Profile(Database database, BlockCodec codec, FileChannel lock) implements AutoCloseable {

    public static final int MIN_PASSWORD_LENGTH = 10;
    private static final String VERIFIER = "CloudDrive v1";

    private record Credentials(byte[] salt, byte[] verifier) {
    }

    public static Profile open(final Path folder, final char[] password, final int level) throws IOException {
        try {
            if (password.length < MIN_PASSWORD_LENGTH) throw new IOException(Language.text("passwordLength"));
            final BlockCompression compression = new BlockCompression(level);
            Files.createDirectories(folder);
            final FileChannel lock = FileChannel.open(folder.resolve("session.lock"), CREATE, WRITE);

            try {
                if (lock.tryLock() == null) throw new IOException(Language.text("profileBusy"));
                return unlock(folder, password, compression, lock);
            } catch (final OverlappingFileLockException exception) {
                lock.close();
                throw new IOException(Language.text("profileBusy"), exception);
            } catch (final IOException | RuntimeException | Error failure) {
                lock.close();
                throw failure;
            }
        } finally {
            Arrays.fill(password, '\0');
        }
    }

    public static boolean exists(final Path folder) throws IOException {
        final Path index = folder.resolve("index.db");
        if (Files.exists(index)) return true;
        if (!Files.notExists(index)) throw new IOException(Language.text("indexDenied"));
        if (Files.exists(folder.resolve("staging")) || Files.exists(folder.resolve("blocks")))
            throw new IOException(Language.text("restoreFirst"));

        return false;
    }

    private static Profile unlock(final Path folder, final char[] password, final BlockCompression compression, final FileChannel lock) throws IOException {
        final boolean existing = exists(folder);
        final Database database = new Database(folder);

        try {
            database.configure();
            final BlockCodec codec = existing ? verify(database, password, compression) : create(database, password, compression);
            DeletionSchema.install(database);
            Files.createDirectories(folder.resolve("staging"));

            return new Profile(database, codec, lock);
        } catch (final IOException | RuntimeException | Error failure) {
            database.close();
            throw failure;
        }
    }

    private static BlockCodec create(final Database database, final char[] password, final BlockCompression compression) throws IOException {
        final byte[] salt = BlockCipher.randomBytes(BlockCipher.SALT_BYTES);
        final BlockCodec codec = new BlockCodec(new BlockCipher(password, salt), compression);
        final byte[] verifier = codec.encode(VERIFIER.getBytes(StandardCharsets.UTF_8));

        database.atomic(() -> {
            database.createSchema();
            database.execute("insert into config values(?,?)", salt, verifier);
        });

        return codec;
    }

    private static BlockCodec verify(final Database database, final char[] password, final BlockCompression compression) throws IOException {
        final List<Credentials> rows = database.query("select salt,verifier from config limit 2", row -> new Credentials(row.getBytes(1), row.getBytes(2)));
        if (rows.size() != 1 || rows.getFirst().salt() == null || rows.getFirst().salt().length != BlockCipher.SALT_BYTES)
            throw new IOException(Language.text("damagedIndex"));

        final Credentials credentials = rows.getFirst();
        final BlockCodec codec = new BlockCodec(new BlockCipher(password, credentials.salt()), compression);

        try {
            codec.decode(credentials.verifier(), BlockCodec.hash(VERIFIER.getBytes(StandardCharsets.UTF_8)));

            return codec;
        } catch (final InvalidBlockException exception) {
            throw new IOException(Language.text("wrongPassword"), exception);
        }
    }

    @Override
    public void close() throws IOException {
        try (this.lock) {
            this.database.close();
        }
    }
}
