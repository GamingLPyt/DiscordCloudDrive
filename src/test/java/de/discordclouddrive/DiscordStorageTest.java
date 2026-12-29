package de.discordclouddrive;

import com.sun.net.httpserver.HttpServer;
import de.discordclouddrive.discord.client.DiscordStorage;
import de.discordclouddrive.discord.ratelimit.RateLimiter;
import de.discordclouddrive.transfer.TransferStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpHeaders;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

@Timeout(10)
class DiscordStorageTest {

    private HttpServer server;

    @BeforeEach
    void start() throws IOException {
        this.server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        this.server.start();
    }

    @AfterEach
    void stop() {
        this.server.stop(0);
    }

    private DiscordStorage client(final int retries) {
        final URI base = URI.create("http://127.0.0.1:" + this.server.getAddress().getPort() + "/");
        return new DiscordStorage("dummy", "123", retries, 2, new TransferStatus(), base);
    }

    @Test
    void retriesTruncatedResponse() throws IOException {
        final AtomicInteger calls = new AtomicInteger();
        this.server.createContext("/channels/123", exchange -> {
            try (exchange) {
                final byte[] payload = "{\"id\":\"123\"}".getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, payload.length);
                if (calls.incrementAndGet() == 1) {
                    exchange.getResponseBody().write(payload, 0, 3);
                    return;
                }
                exchange.getResponseBody().write(payload);
            }
        });
        try (final DiscordStorage discord = this.client(1)) {
            discord.check();
            assertEquals(2, calls.get());
        }
    }

    @Test
    void invalidTokenStopsFurtherRequests() throws IOException {
        final AtomicInteger calls = new AtomicInteger();
        this.server.createContext("/", exchange -> {
            try (exchange) {
                calls.incrementAndGet();
                exchange.sendResponseHeaders(401, -1);
            }
        });
        try (final DiscordStorage discord = this.client(2)) {
            assertThrows(IOException.class, discord::check);
            assertThrows(IOException.class, discord::check);
            assertEquals(1, calls.get());
        }
    }

    @Test
    void rejectsUntrustedAttachmentAndMalformedResponse() throws IOException {
        final AtomicInteger calls = new AtomicInteger();
        this.server.createContext("/channels/123/messages/55", exchange -> {
            try (exchange) {
                final String message = calls.incrementAndGet() == 1 ? """
                        {"id":"55","attachments":[{"id":"44","url":"https://cdn.discordapp.com.example.org/test"}]}
                        """ : "{";
                final byte[] body = message.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        try (final DiscordStorage discord = this.client(0)) {
            assertThrows(IOException.class, () -> discord.get("../55:44"));
            assertThrows(IOException.class, () -> discord.get("55:44"));
            assertThrows(IOException.class, () -> discord.get("55:44"));
            assertEquals(2, calls.get());
        }
    }

    @Test
    void longestGlobalRetryDelayWinsAcrossRoutes() throws InterruptedException {
        final RateLimiter limiter = new RateLimiter(new TransferStatus());
        final HttpHeaders headers = HttpHeaders.of(Map.of("Retry-After", List.of("0.2")), (name, value) -> true);
        final long start = System.nanoTime();
        limiter.update("POSTMessage", 429, headers,
                "{\"retry_after\":0.01,\"global\":true}".getBytes(StandardCharsets.UTF_8));
        limiter.await("GETChannel");
        assertTrue(System.nanoTime() - start >= 200_000_000L);
    }
}
