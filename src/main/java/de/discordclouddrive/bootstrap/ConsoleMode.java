package de.discordclouddrive.bootstrap;

import de.discordclouddrive.configuration.Language;
import de.discordclouddrive.configuration.Settings;
import de.discordclouddrive.configuration.SettingsStore;
import de.discordclouddrive.database.entity.TrashItem;
import de.discordclouddrive.discord.client.DiscordDirectory;
import de.discordclouddrive.discord.client.DiscordStorage;
import de.discordclouddrive.ftp.DriveServer;
import de.discordclouddrive.service.Vault;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.CountDownLatch;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

public final class ConsoleMode {

    private ConsoleMode() {
    }

    public static void run(final SettingsStore store, final String[] arguments) throws IOException {
        final String command = arguments.length == 0 ? "--ftp" : arguments[0];
        final Map<String, String> environment = System.getenv();
        final String token = environment.getOrDefault("DCD_BOT_TOKEN", "");

        if (command.equals("--help")) {
            System.out.println("""
                DiscordCloudDrive 0.4.0
                --ftp | --mount | --guilds | --channels GUILD | --trash | --restore ID | --retry
                DCD_MODE=local|discord  DCD_PASSWORD  DCD_BOT_TOKEN  DCD_CHANNEL  DCD_MOUNT
                DCD_FTP_USER=drive  DCD_FTP_PASSWORD  DCD_FTP_BIND=127.0.0.1  DCD_FTP_PORT=2121
                DCD_FTP_KEYSTORE  DCD_FTP_KEYSTORE_PASSWORD  DCD_FTP_PORTS=42000-42031
                DCD_HOME  DCD_LANGUAGE=en|de  DCD_TRASH=true|false  DCD_FTP_EXTERNAL
                """);
            System.out.println(Language.text("cliHelp"));

            return;
        }

        if (command.equals("--guilds") || command.equals("--channels")) {
            try (final DiscordDirectory directory = new DiscordDirectory(DiscordStorage.API)) {
                final java.util.List<DiscordDirectory.Choice> choices = command.equals("--guilds") ? directory.guilds(token) : directory.channels(token, parameter(arguments));

                for (final DiscordDirectory.Choice choice : choices)
                    System.out.println(choice.id() + "  " + choice.name());
            }
            return;
        }

        if (!java.util.Set.of("--ftp", "--mount", "--trash", "--restore", "--retry").contains(command))
            throw new IOException(Language.text("badCommand"));

        final Settings settings = settings(store, environment);

        if (settings.remote() && token.isBlank()) throw new IOException(Language.text("cliToken"));

        final String password = environment.getOrDefault("DCD_PASSWORD", "");
        if (password.isBlank() || password.length() < 10) throw new IOException(Language.text("cliPassword"));

        if (command.equals("--ftp")) {
            final String access = environment.getOrDefault("DCD_FTP_PASSWORD", "");
            if (access.isBlank() || access.length() < 12 || access.equals(password) || access.equals(token))
                throw new IOException(Language.text("cliAccess"));
        }

        final Path profile = store.profile(settings);
        final char[] secret = password.toCharArray();
        final char[] bot = token.toCharArray();

        try {
            if (command.equals("--mount")) {
                final DriveSession session = DriveSession.mount(settings, profile, secret, bot);
                serve(session, session.root().toString());

                return;
            }

            final Vault vault = DriveSession.open(settings, profile, secret, bot);

            if (command.equals("--ftp")) {
                final DriveServer server;

                try {
                    server = new DriveServer(vault, environment);
                    vault.start();
                } catch (final IOException | RuntimeException | Error failure) {
                    vault.close();
                    throw failure;
                }

                final String protocol = environment.containsKey("DCD_FTP_KEYSTORE") ? "ftps" : "ftp";
                serve(() -> {
                    try (vault) {
                        server.close();
                    }
                }, protocol + "://" + environment.getOrDefault("DCD_FTP_BIND", "127.0.0.1") + ":" + environment.getOrDefault("DCD_FTP_PORT", "2121"));
                return;
            }

            try (vault) {
                switch (command) {
                    case "--trash" -> {
                        for (final TrashItem item : vault.trash()) System.out.println(item.id() + "  " + item);
                    }

                    case "--restore" -> vault.restore(Long.parseLong(parameter(arguments)));
                    case "--retry" -> vault.retry();
                    default -> throw new IOException(Language.text("badCommand"));
                }
            }
        } finally {
            Arrays.fill(secret, '\0');
            Arrays.fill(bot, '\0');
        }
    }

    static Settings settings(final SettingsStore store, final Map<String, String> environment) throws IOException {
        final Properties properties = store.load().properties();
        final String mode = environment.get("DCD_MODE");

        if (mode != null) properties.setProperty("mode", switch (mode) {
            case "local" -> "0";
            case "discord" -> "1";
            default -> throw new IOException("DCD_MODE=discord|local");
        });

        if (environment.containsKey("DCD_MOUNT")) properties.setProperty("drive", environment.get("DCD_MOUNT"));
        if (environment.containsKey("DCD_CHANNEL")) properties.setProperty("channel", environment.get("DCD_CHANNEL"));
        if (environment.containsKey("DCD_TRASH")) properties.setProperty("trash", environment.get("DCD_TRASH"));

        return Settings.from(properties);
    }

    private static String parameter(final String[] arguments) throws IOException {
        if (arguments.length != 2 || !arguments[1].matches("[0-9]{1,20}"))
            throw new IOException(Language.text("cliParameter"));

        return arguments[1];
    }

    private static void serve(final AutoCloseable resource, final String endpoint) throws IOException {
        final CountDownLatch stop = new CountDownLatch(1);
        final CountDownLatch closed = new CountDownLatch(1);

        final Thread hook = Thread.ofPlatform().unstarted(() -> {
            stop.countDown();
            try {
                closed.await();
            } catch (final InterruptedException failure) {
                Thread.currentThread().interrupt();
            }
        });

        try (resource) {
            Runtime.getRuntime().addShutdownHook(hook);
            System.out.println("DiscordCloudDrive · " + endpoint);
            stop.await();
        } catch (final InterruptedException failure) {
            Thread.currentThread().interrupt();
        } catch (final Exception failure) {
            throw new IOException(Language.text("cliShutdown"), failure);
        } finally {
            closed.countDown();
        }
    }
}
