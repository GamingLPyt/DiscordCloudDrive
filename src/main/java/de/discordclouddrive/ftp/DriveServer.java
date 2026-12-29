package de.discordclouddrive.ftp;

import de.discordclouddrive.configuration.Language;
import de.discordclouddrive.database.entity.TrashItem;
import de.discordclouddrive.service.Vault;
import org.apache.ftpserver.ConnectionConfigFactory;
import org.apache.ftpserver.DataConnectionConfigurationFactory;
import org.apache.ftpserver.FtpServer;
import org.apache.ftpserver.FtpServerFactory;
import org.apache.ftpserver.ftplet.*;
import org.apache.ftpserver.listener.ListenerFactory;
import org.apache.ftpserver.ssl.SslConfiguration;
import org.apache.ftpserver.ssl.SslConfigurationFactory;

import java.io.IOException;
import java.net.InetAddress;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Locale;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

public final class DriveServer implements AutoCloseable {

    private final DriveUsers users;
    private final FtpServer server;

    public DriveServer(final Vault vault, final Map<String, String> environment) throws IOException {
        final ListenerFactory listener = listener(environment);
        this.users = new DriveUsers(environment.getOrDefault("DCD_FTP_USER", "drive"), environment.getOrDefault("DCD_FTP_PASSWORD", ""));
        final ConnectionConfigFactory connections = new ConnectionConfigFactory();
        connections.setAnonymousLoginEnabled(false);
        connections.setMaxLogins(8);
        connections.setMaxLoginFailures(3);
        connections.setLoginFailureDelay(1000);

        final FtpServerFactory factory = new FtpServerFactory();
        factory.setConnectionConfig(connections.createConnectionConfig());
        factory.addListener("default", listener.createListener());
        factory.setUserManager(this.users);
        factory.setFileSystem(_ -> new VaultView(vault));
        factory.setFtplets(new HashMap<>(Map.of("policy", new Policy(vault, listener.isImplicitSsl()))));
        this.server = factory.createServer();

        try {
            this.server.start();
        } catch (final FtpException | RuntimeException failure) {
            this.close();
            throw new IOException(Language.text("ftpStart"), failure);
        }
    }

    private static ListenerFactory listener(final Map<String, String> environment) throws IOException {
        final InetAddress address = InetAddress.getByName(environment.getOrDefault("DCD_FTP_BIND", "127.0.0.1"));
        final int port = Integer.parseInt(environment.getOrDefault("DCD_FTP_PORT", "2121"));
        if (port < 1 || port > 65535) throw new IOException(Language.text("ftpPort"));

        final ListenerFactory listener = new ListenerFactory();
        listener.setServerAddress(address.getHostAddress());
        listener.setPort(port);
        final DataConnectionConfigurationFactory data = new DataConnectionConfigurationFactory();
        data.setActiveEnabled(false);
        data.setPassiveIpCheck(true);
        data.setPassiveAddress(address.getHostAddress());
        data.setPassivePorts(environment.getOrDefault("DCD_FTP_PORTS", "42000-42031"));
        if (environment.containsKey("DCD_FTP_EXTERNAL")) data.setPassiveExternalAddress(environment.get("DCD_FTP_EXTERNAL"));

        if (environment.containsKey("DCD_FTP_KEYSTORE")) {
            if (environment.getOrDefault("DCD_FTP_KEYSTORE_PASSWORD", "").isBlank())
                throw new IOException(Language.text("ftpCertificate"));

            final SslConfigurationFactory tls = new SslConfigurationFactory();
            tls.setKeystoreFile(Path.of(environment.get("DCD_FTP_KEYSTORE")).toFile());
            tls.setKeystoreType("PKCS12");
            tls.setKeystorePassword(environment.get("DCD_FTP_KEYSTORE_PASSWORD"));
            tls.setKeyPassword(environment.get("DCD_FTP_KEYSTORE_PASSWORD"));
            tls.setSslProtocol("TLSv1.3", "TLSv1.2");
            final SslConfiguration configuration = tls.createSslConfiguration();
            listener.setSslConfiguration(configuration);
            listener.setImplicitSsl(true);
            data.setSslConfiguration(configuration);
            data.setImplicitSsl(true);
        } else if (!address.isLoopbackAddress()) {
            throw new IOException(Language.text("ftpRemote"));
        }

        listener.setDataConnectionConfiguration(data.createDataConnectionConfiguration());
        return listener;
    }

    private static final class Policy extends DefaultFtplet {

        private final Vault vault;
        private final boolean secure;

        private Policy(final Vault vault, final boolean secure) {
            this.vault = vault;
            this.secure = secure;
        }

        private DefaultFtpReply site(final String argument) {
            final String command = argument == null ? "" : argument.strip().toUpperCase(Locale.ROOT);
            try {
                if (command.matches("TRASH( [0-9]{1,9})?")) {
                    final int offset = command.length() > 5 ? Integer.parseInt(command.substring(6)) : 0;
                    final List<TrashItem> items = this.vault.trash();
                    final List<String> lines = new ArrayList<>();
                    lines.add("Trash: " + items.size());
                    final int end = Math.min(offset + 50, items.size());
                    for (int index = offset; index < end; index++) {
                        final TrashItem item = items.get(index);
                        lines.add(" " + item.id() + "  " + item.path().replaceAll("\\p{Cntrl}", "?"));
                    }
                    lines.add(end < items.size() ? "Next: SITE TRASH " + end : "End of trash");

                    return new DefaultFtpReply(211, lines.toArray(String[]::new));
                }
                if (command.matches("RESTORE [0-9]{1,19}")) {
                    this.vault.restore(Long.parseLong(command.substring(8)));
                    return new DefaultFtpReply(200, "Restored");
                }
                if (command.equals("RETRY")) {
                    this.vault.retry();
                    return new DefaultFtpReply(200, "Retry scheduled");
                }
                return new DefaultFtpReply(501, "SITE TRASH [offset] | SITE RESTORE id | SITE RETRY");
            } catch (final IOException | NumberFormatException failure) {
                return new DefaultFtpReply(550, "Operation failed");
            }
        }

        @Override
        public FtpletResult beforeCommand(final FtpSession session, final FtpRequest request) throws FtpException {
            if (request.getCommand().equalsIgnoreCase("SITE")) {
                session.write(session.isLoggedIn() ? this.site(request.getArgument()) : new DefaultFtpReply(530, "Login required"));
                return FtpletResult.SKIP;
            }

            final boolean rejected = switch (request.getCommand().toUpperCase(Locale.ROOT)) {
                case "CCC", "PORT", "EPRT" -> true;
                case "PROT" -> this.secure && !"P".equalsIgnoreCase(request.getArgument());
                default -> false;
            };
            if (!rejected) return FtpletResult.DEFAULT;

            session.write(new DefaultFtpReply(550, "Command disabled"));
            return FtpletResult.SKIP;
        }
    }

    @Override
    public void close() {
        try {
            this.server.stop();
        } finally {
            this.users.close();
        }
    }
}
