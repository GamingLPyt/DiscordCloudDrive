package de.discordclouddrive.configuration;

import com.sun.jna.platform.win32.Crypt32Util;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;

import static com.sun.jna.platform.win32.WinCrypt.CRYPTPROTECT_UI_FORBIDDEN;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

public record Login(char[] password, char[] token) implements AutoCloseable {

    private static byte[] context(final Settings settings) {
        final String profile = settings.remote() ? "discord-" + settings.channel() : "local";

        return ("DiscordCloudDrive/1/" + profile).getBytes(StandardCharsets.UTF_8);
    }

    public String protect(final Settings settings) throws IOException {
        final int length = this.password.length + this.token.length;
        final ByteBuffer buffer = ByteBuffer.allocate(Integer.BYTES + Character.BYTES * length);
        buffer.putInt(this.password.length);
        buffer.asCharBuffer().put(this.password).put(this.token);

        try {
            if (!Host.WINDOWS) return SystemKeyring.store(settings, buffer.array());
            final byte[] encrypted = Crypt32Util.cryptProtectData(buffer.array(), context(settings), CRYPTPROTECT_UI_FORBIDDEN, "DiscordCloudDrive", null);

            return Base64.getEncoder().encodeToString(encrypted);
        } catch (final RuntimeException | LinkageError failure) {
            throw new IOException(Language.text("protectFailed"), failure);
        } finally {
            Arrays.fill(buffer.array(), (byte) 0);
        }
    }

    public static Login unlock(final DrivePreferences preferences) throws IOException {
        if (!preferences.automatic()) throw new IOException(Language.text("noLogin"));

        try {
            final byte[] bytes = Host.WINDOWS ? Crypt32Util.cryptUnprotectData(Base64.getDecoder().decode(preferences.protectedLogin()), context(preferences.settings()), CRYPTPROTECT_UI_FORBIDDEN, null) : SystemKeyring.read(preferences);

            try {
                final ByteBuffer buffer = ByteBuffer.wrap(bytes);
                final int length = buffer.getInt();
                final int count = buffer.remaining() / Character.BYTES;
                if (length < 0 || length > count || buffer.remaining() % Character.BYTES != 0)
                    throw new IOException(Language.text("invalidLogin"));

                final char[] password = new char[length];
                final char[] token = new char[count - length];
                buffer.asCharBuffer().get(password).get(token);

                return new Login(password, token);
            } finally {
                Arrays.fill(bytes, (byte) 0);
            }
        } catch (final RuntimeException | LinkageError failure) {
            throw new IOException(Language.text("unreadableLogin"), failure);
        }
    }

    @Override
    public void close() {
        Arrays.fill(this.password, '\0');
        Arrays.fill(this.token, '\0');
    }
}
