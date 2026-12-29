package de.discordclouddrive.storage.provider;

import de.discordclouddrive.configuration.Language;
import de.discordclouddrive.exception.InvalidBlockException;
import de.discordclouddrive.storage.block.BlockCodec;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

public record LocalStorage(Path folder) implements Storage {

    private Path path(final String reference) throws InvalidBlockException {
        try {
            return this.folder.resolve(UUID.fromString(reference) + ".bin");
        } catch (final IllegalArgumentException exception) {
            throw new InvalidBlockException(Language.text("blockReference"), exception);
        }
    }

    @Override
    public String put(final byte[] block) throws IOException {
        Files.createDirectories(this.folder);

        final String reference = UUID.randomUUID().toString();

        Files.write(this.path(reference), block, StandardOpenOption.CREATE_NEW, StandardOpenOption.SYNC);
        return reference;
    }

    @Override
    public byte[] get(final String reference) throws IOException {
        try (final InputStream input = Files.newInputStream(this.path(reference))) {
            final byte[] block = input.readNBytes(BlockCodec.MAX_ENCODED_BYTES + 1);

            if (block.length > BlockCodec.MAX_ENCODED_BYTES) throw new InvalidBlockException(Language.text("tooLarge"));
            return block;
        }
    }

    @Override
    public void remove(final String reference) throws IOException {
        Files.deleteIfExists(this.path(reference));
    }
}
