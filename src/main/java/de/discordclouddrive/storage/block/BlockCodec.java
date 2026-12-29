package de.discordclouddrive.storage.block;

import de.discordclouddrive.configuration.Language;
import de.discordclouddrive.compression.BlockCompression;
import de.discordclouddrive.encryption.BlockCipher;
import de.discordclouddrive.exception.InvalidBlockException;
import lombok.RequiredArgsConstructor;

import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

@RequiredArgsConstructor
public final class BlockCodec {

    public static final int MIB = 1 << 20;
    public static final int MAX_MIB = 19;
    public static final int MAX_BYTES = MAX_MIB * MIB;
    private static final int HEADER_BYTES = 1 + Integer.BYTES + BlockCipher.NONCE_BYTES;
    private static final int OVERHEAD = HEADER_BYTES + BlockCipher.TAG_BYTES;
    public static final int MAX_ENCODED_BYTES = MAX_BYTES + OVERHEAD;

    private final BlockCipher cipher;
    private final BlockCompression compression;

    public static String hash(final byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (final NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    public byte[] encode(final byte[] plain) throws InvalidBlockException {
        if (plain.length > MAX_BYTES) throw new InvalidBlockException(Language.text("tooLarge"));

        final byte[] data = this.compression.compress(plain);
        final byte[] block = ByteBuffer.allocate(data.length + OVERHEAD).put((byte) (data.length < plain.length ? 1 : 0)).putInt(plain.length).put(BlockCipher.randomBytes(BlockCipher.NONCE_BYTES)).array();

        this.cipher.encrypt(data, block, HEADER_BYTES);
        return block;
    }

    public byte[] decode(final byte[] block, final String expectedHash) throws InvalidBlockException {
        if (block == null || block.length < OVERHEAD || block.length > MAX_ENCODED_BYTES)
            throw new InvalidBlockException(Language.text("invalidBlockSize"));

        final byte[] data = this.cipher.decrypt(block, HEADER_BYTES);
        final int length = ByteBuffer.wrap(block).getInt(1);

        if (length < 0 || length > MAX_BYTES) throw new InvalidBlockException(Language.text("lengthInvalid"));

        final byte[] plain = switch (block[0]) {
            case 0 -> data;
            case 1 -> this.compression.decompress(data, length);
            default -> throw new InvalidBlockException(Language.text("blockFormat"));
        };

        if (plain.length != length || !hash(plain).equals(expectedHash))
            throw new InvalidBlockException(Language.text("checksumFailed"));
        return plain;
    }
}
