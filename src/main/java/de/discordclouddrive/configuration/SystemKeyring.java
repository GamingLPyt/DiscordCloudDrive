package de.discordclouddrive.configuration;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

public final class SystemKeyring {

    private static final String SERVICE = "DiscordCloudDrive";

    private SystemKeyring() {
    }

    private static String account(final Settings settings, final String reference) throws IOException {
        final String prefix = (settings.remote() ? "discord-" + settings.channel() : "local") + "-";
        if (!reference.startsWith(prefix) || !reference.matches("(local|discord-[0-9]{1,20})-[a-f0-9-]{36}"))
            throw new IOException(Language.text("invalidKey"));

        return reference;
    }

    static String store(final Settings settings, final byte[] data) throws IOException {
        final String key = (settings.remote() ? "discord-" + settings.channel() : "local") + "-" + UUID.randomUUID();
        account(settings, key);
        final String encoded = Base64.getEncoder().encodeToString(data);
        if (Host.MAC)
            run("add-generic-password -s " + SERVICE + " -a " + key + " -w " + encoded + "\n", "/usr/bin/security", "-i");
        else run(encoded, "secret-tool", "store", "--label=" + SERVICE, "application", SERVICE, "profile", key);

        return key;
    }

    static byte[] read(final DrivePreferences preferences) throws IOException {
        final String key = account(preferences.settings(), preferences.protectedLogin());
        final String encoded = Host.MAC ? run("", "/usr/bin/security", "find-generic-password", "-s", SERVICE, "-a", key, "-w") : run("", "secret-tool", "lookup", "application", SERVICE, "profile", key);
        if (encoded.isBlank()) throw new IOException(Language.text("noLogin"));

        return Base64.getDecoder().decode(encoded.strip());
    }

    public static void remove(final DrivePreferences preferences) throws IOException {
        if (Host.WINDOWS || !preferences.automatic()) return;

        final String key = account(preferences.settings(), preferences.protectedLogin());
        if (Host.MAC) run("", "/usr/bin/security", "delete-generic-password", "-s", SERVICE, "-a", key);
        else run("", "secret-tool", "clear", "application", SERVICE, "profile", key);
    }

    private static String run(final String input, final String... command) throws IOException {
        final Process process;

        try {
            process = new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD).start();
        } catch (final IOException failure) {
            throw new IOException(Language.text("noKeyring"), failure);
        }

        try {
            try (final OutputStream output = process.getOutputStream()) {
                output.write(input.getBytes(StandardCharsets.US_ASCII));
            }

            if (!process.waitFor(45, TimeUnit.SECONDS) || process.exitValue() != 0)
                throw new IOException(Language.text("noKeyring"));

            return new String(process.getInputStream().readAllBytes(), StandardCharsets.US_ASCII);
        } catch (final InterruptedException failure) {
            Thread.currentThread().interrupt();
            throw new IOException(Language.text("interrupted"), failure);
        } finally {
            if (process.isAlive()) process.destroyForcibly();
        }
    }
}
