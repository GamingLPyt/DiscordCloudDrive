package de.discordclouddrive.encryption;

import de.discordclouddrive.configuration.Language;
import de.discordclouddrive.exception.InvalidBlockException;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

public final class BlockCipher {

    public static final int NONCE_BYTES = 12;
    public static final int TAG_BYTES = 16;
    public static final int SALT_BYTES = 16;
    private static final int ITERATIONS = 600_000;
    private static final int KEY_BITS = 256;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final SecretKeySpec key;

    public BlockCipher(final char[] password, final byte[] salt) {
        final PBEKeySpec specification = new PBEKeySpec(password, salt, ITERATIONS, KEY_BITS);

        try {
            final SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            final byte[] encoded = factory.generateSecret(specification).getEncoded();

            try {
                this.key = new SecretKeySpec(encoded, "AES");
            } finally {
                Arrays.fill(encoded, (byte) 0);
            }
        } catch (final GeneralSecurityException exception) {
            throw new IllegalStateException(Language.text("derivationFailed"), exception);
        } finally {
            specification.clearPassword();
        }
    }

    public static byte[] randomBytes(final int length) {
        final byte[] bytes = new byte[length];
        RANDOM.nextBytes(bytes);

        return bytes;
    }

    private Cipher cipher(final int mode, final byte[] block, final int headerSize) throws GeneralSecurityException {
        final Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, this.key, new GCMParameterSpec(TAG_BYTES * Byte.SIZE, block, headerSize - NONCE_BYTES, NONCE_BYTES));
        cipher.updateAAD(block, 0, headerSize);

        return cipher;
    }

    public void encrypt(final byte[] data, final byte[] block, final int headerSize) throws InvalidBlockException {
        try {
            this.cipher(Cipher.ENCRYPT_MODE, block, headerSize).doFinal(data, 0, data.length, block, headerSize);
        } catch (final GeneralSecurityException exception) {
            throw new InvalidBlockException(Language.text("encryptFailed"), exception);
        }
    }

    public byte[] decrypt(final byte[] block, final int headerSize) throws InvalidBlockException {
        try {
            return this.cipher(Cipher.DECRYPT_MODE, block, headerSize).doFinal(block, headerSize, block.length - headerSize);
        } catch (final GeneralSecurityException exception) {
            throw new InvalidBlockException(Language.text("authenticationFailed"), exception);
        }
    }
}
