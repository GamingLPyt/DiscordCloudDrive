package de.discordclouddrive;

import de.discordclouddrive.compression.BlockCompression;
import de.discordclouddrive.encryption.BlockCipher;
import de.discordclouddrive.exception.InvalidBlockException;
import de.discordclouddrive.storage.block.BlockCodec;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

class BlockCodecTest {

    @Test
    void rejectsCorruptedHeadersTagsAndUnexpectedHashes() throws InvalidBlockException {
        final BlockCipher cipher = new BlockCipher("Testpasswort".toCharArray(), new byte[BlockCipher.SALT_BYTES]);
        final BlockCodec codec = new BlockCodec(cipher, new BlockCompression(3));
        final byte[] bytes = new byte[4096];
        final String hash = BlockCodec.hash(bytes);
        final byte[] encoded = codec.encode(bytes);
        assertFalse(Arrays.equals(encoded, codec.encode(bytes)));
        assertArrayEquals(bytes, codec.decode(encoded, hash));
        assertThrows(InvalidBlockException.class, () -> codec.decode(encoded, BlockCodec.hash(new byte[0])));
        assertThrows(InvalidBlockException.class, () -> codec.decode(new byte[4], hash));
        for (final int index : new int[]{0, 4, 5, encoded.length - 1}) {
            final byte[] corrupt = encoded.clone();
            corrupt[index] ^= 1;
            assertThrows(InvalidBlockException.class, () -> codec.decode(corrupt, hash));
        }
    }
}
