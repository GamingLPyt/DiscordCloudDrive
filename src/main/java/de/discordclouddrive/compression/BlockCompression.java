package de.discordclouddrive.compression;

import de.discordclouddrive.configuration.Language;
import com.github.luben.zstd.Zstd;
import com.github.luben.zstd.ZstdException;
import de.discordclouddrive.exception.InvalidBlockException;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

public record BlockCompression(int level) {

    public static final int MAX_LEVEL = 19;

    public BlockCompression {
        if (level < 0 || level > MAX_LEVEL) throw new IllegalArgumentException(Language.text("compressionLevel"));
    }

    public byte[] compress(final byte[] input) {
        if (this.level == 0) return input;

        final byte[] compressed = Zstd.compress(input, this.level);
        return compressed.length < input.length ? compressed : input;
    }

    public byte[] decompress(final byte[] compressed, final int size) throws InvalidBlockException {
        try {
            return Zstd.decompress(compressed, size);
        } catch (final ZstdException exception) {
            throw new InvalidBlockException(Language.text("zstdInvalid"), exception);
        }
    }
}
