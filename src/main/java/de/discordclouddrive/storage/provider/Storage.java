package de.discordclouddrive.storage.provider;

import de.discordclouddrive.storage.block.BlockCodec;

import java.io.IOException;
import java.nio.file.NoSuchFileException;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

public interface Storage extends AutoCloseable {

    String put(final byte[] block) throws IOException;

    byte[] get(final String reference) throws IOException;

    void remove(final String reference) throws IOException;

    @FunctionalInterface
    interface Guard {
        void verify() throws IOException;
    }

    default long removeVerified(final String reference, final String hash, final BlockCodec codec, final Guard guard) throws IOException {
        try {
            final byte[] data = this.get(reference);
            codec.decode(data, hash);
            guard.verify();
            this.remove(reference);
            return data.length;
        } catch (final NoSuchFileException missing) {
            return 0;
        }
    }

    @Override
    default void close() throws IOException {
    }
}
