package de.discordclouddrive.ftp;

import de.discordclouddrive.bootstrap.DriveSession;
import de.discordclouddrive.configuration.Settings;
import de.discordclouddrive.service.Vault;
import org.apache.ftpserver.ftplet.FtpException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.io.*;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Map;
import java.util.Properties;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

@Timeout(25)
class DriveServerTest {

    @TempDir
    Path folder;

    private static int freePort() throws IOException {
        try (final ServerSocket socket = new ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1"))) {
            return socket.getLocalPort();
        }
    }

    @Test
    void rejectsPublicPlaintextAndWeakLogins() {
        assertThrows(IOException.class, () -> new DriveServer(null, Map.of("DCD_FTP_BIND", "0.0.0.0")));
        assertThrows(IllegalArgumentException.class, () -> new DriveUsers("anonymous", "test-only-login"));
        assertThrows(IllegalArgumentException.class, () -> new DriveUsers("drive", "short"));
    }

    @Test
    void confinesPathsToTheVirtualRoot() throws FtpException {
        final VaultView view = new VaultView(null);
        assertEquals("/a", view.getFile("../../outside/../a").getAbsolutePath());
        assertThrows(FtpException.class, () -> view.getFile("..\\host"));
        assertThrows(FtpException.class, () -> view.getFile("/a\nb"));
    }

    @Test
    void transfersThroughPassiveFtpAndRestoresFromTrash() throws Exception {
        final Properties options = new Properties();
        options.setProperty("trash", "true");
        final int port = freePort();
        final Map<String, String> environment = Map.of("DCD_FTP_PASSWORD", "test-only-login", "DCD_FTP_PORT", Integer.toString(port),
            "DCD_FTP_PORTS", Integer.toString(freePort()));
        final byte[] bytes = new byte[300_000];
        new Random(42).nextBytes(bytes);

        try (final Vault vault = DriveSession.open(Settings.from(options), this.folder, "local-test-vault".toCharArray(), new char[0]);
             final DriveServer server = new DriveServer(vault, environment);
             final Socket client = new Socket("127.0.0.1", port)) {
            vault.start();
            client.setSoTimeout(5000);
            final BufferedReader reader = new BufferedReader(new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8));
            final PrintWriter writer = new PrintWriter(client.getOutputStream(), true, StandardCharsets.UTF_8);
            final Control control = new Control(reader, writer);
            control.reply("220");
            control.send("SITE TRASH", "530");
            control.send("USER drive", "331");
            control.send("PASS test-only-login", "230");
            control.send("TYPE I", "200");
            control.send("MKD demo", "257");
            try (final Socket data = control.passive()) {
                control.send("STOR demo/a.bin", "150");
                data.getOutputStream().write(bytes);
            }
            control.reply("226");
            control.send("RNFR demo/a.bin", "350");
            control.send("RNTO demo/b.bin", "250");
            try (final Socket data = control.passive()) {
                control.send("RETR demo/b.bin", "150");
                assertArrayEquals(bytes, data.getInputStream().readAllBytes());
            }
            control.reply("226");
            control.send("DELE demo/b.bin", "250");
            assertEquals(1, vault.trash().size());
            control.send("SITE TRASH", "211-");
            final String entry = control.reader().readLine().strip();
            assertTrue(entry.endsWith("/demo/b.bin"), entry);
            control.reply("211 ");
            control.send("SITE RESTORE " + entry.split(" ")[0], "200");
            control.send("SIZE demo/b.bin", "213 300000");
            control.send("QUIT", "221");
        }
    }

    private record Control(BufferedReader reader, PrintWriter writer) {

        private String reply(final String code) throws IOException {
            final String result = this.reader.readLine();
            assertNotNull(result);
            assertTrue(result.startsWith(code), result);

            return result;
        }

        private String send(final String command, final String code) throws IOException {
            this.writer.print(command + "\r\n");
            this.writer.flush();

            return this.reply(code);
        }

        private Socket passive() throws IOException {
            final String response = this.send("PASV", "227");
            final String[] address = response.substring(response.indexOf('(') + 1, response.indexOf(')')).split(",");
            final Socket socket = new Socket("127.0.0.1", Integer.parseInt(address[4]) * 256 + Integer.parseInt(address[5]));
            socket.setSoTimeout(5000);

            return socket;
        }
    }
}
