package de.discordclouddrive;

import com.sun.net.httpserver.HttpServer;
import de.discordclouddrive.discord.client.DiscordDirectory.Choice;
import de.discordclouddrive.discord.client.DiscordDirectory;
import org.junit.jupiter.api.*;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

@Timeout(10)
class DiscordDirectoryTest {

    private HttpServer server;
    private DiscordDirectory directory;

    @BeforeEach
    void start() throws IOException {
        this.server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        this.server.start();
        this.directory = new DiscordDirectory(URI.create("http://127.0.0.1:" + this.server.getAddress().getPort() + "/"));
    }

    @AfterEach
    void stop() {
        this.directory.close();
        this.server.stop(0);
    }

    @Test
    void readsAllPagesWithBotAuthentication() throws IOException {
        final AtomicInteger pages = new AtomicInteger();

        this.server.createContext("/users/@me/guilds", exchange -> {
            try (exchange) {
                if (!"Bot demo".equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
                    exchange.sendResponseHeaders(401, -1);
                    return;
                }

                pages.incrementAndGet();
                final String result = exchange.getRequestURI().getQuery().contains("after=200") ? "[{\"id\":\"201\",\"name\":\"Alpha\"}]"
                    : IntStream.rangeClosed(1, 200).mapToObj(index -> "{\"id\":\"" + index + "\",\"name\":\"Server " + index + "\"}")
                        .collect(Collectors.joining(",", "[", "]"));
                final byte[] response = result.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, response.length);
                exchange.getResponseBody().write(response);
            }
        });

        final List<Choice> guilds = this.directory.guilds("demo");
        assertEquals(201, guilds.size());
        assertEquals("Alpha", guilds.getFirst().name());
        assertEquals(2, pages.get());
    }

    @Test
    void filtersChannelsAndShowsCategory() throws IOException {
        this.server.createContext("/guilds/5/channels", exchange -> {
            try (exchange) {
                final byte[] response = """
                    [{"id":"11","name":"Dateien","type":4},
                     {"id":"12","name":"sprache","type":2},
                     {"id":"13","name":"archiv","type":0,"parent_id":"11","position":3},
                     {"id":"14","name":"archiv","type":0,"position":1},
                     {"id":"15","name":"fremd","type":0,"guild_id":"8"}]
                    """.getBytes(StandardCharsets.UTF_8);

                exchange.sendResponseHeaders(200, response.length);
                exchange.getResponseBody().write(response);
            }
        });

        assertEquals(List.of(new Choice("14", "#archiv"), new Choice("13", "Dateien  /  #archiv")), this.directory.channels("demo", "5"));
        assertThrows(IOException.class, () -> this.directory.channels("demo", "../"));
        assertThrows(IllegalArgumentException.class, () -> new DiscordDirectory(URI.create("https://example.org")));
    }
}
