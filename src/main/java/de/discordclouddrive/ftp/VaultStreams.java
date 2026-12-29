package de.discordclouddrive.ftp;

import de.discordclouddrive.service.Vault;

import java.io.*;
import java.util.Arrays;
import java.util.Objects;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

final class VaultStreams {

    private static final int BUFFER = 256 * 1024;

    private VaultStreams() {
    }

    static InputStream input(final Vault vault, final long id, final long offset) {
        return new BufferedInputStream(new InputStream() {

            private long position = offset;

            @Override
            public int read() throws IOException {
                final byte[] single = new byte[1];
                return this.read(single, 0, 1) < 0 ? -1 : Byte.toUnsignedInt(single[0]);
            }

            @Override
            public int read(final byte[] destination, final int start, final int length) throws IOException {
                Objects.checkFromIndexSize(start, length, destination.length);
                if (length == 0) return 0;

                final byte[] bytes = vault.read(id, this.position, Math.min(BUFFER, length));
                if (bytes.length == 0) return -1;

                System.arraycopy(bytes, 0, destination, start, bytes.length);
                this.position += bytes.length;
                return bytes.length;
            }

            @Override
            public void close() throws IOException {
                vault.release(id);
            }
        }, BUFFER);
    }

    static OutputStream output(final Vault vault, final long id, final long offset) throws IOException {
        try {
            vault.truncate(id, offset);
        } catch (final IOException | RuntimeException failure) {
            vault.release(id);
            throw failure;
        }

        return new BufferedOutputStream(new OutputStream() {

            private long position = offset;

            @Override
            public void write(final int value) throws IOException {
                this.write(new byte[]{(byte) value}, 0, 1);
            }

            @Override
            public void write(final byte[] source, final int start, final int length) throws IOException {
                Objects.checkFromIndexSize(start, length, source.length);
                vault.write(id, this.position, Arrays.copyOfRange(source, start, start + length));
                this.position += length;
            }

            @Override
            public void close() throws IOException {
                try {
                    vault.flush(id);
                } finally {
                    vault.release(id);
                }
            }
        }, BUFFER);
    }
}
