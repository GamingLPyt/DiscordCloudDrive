package de.discordclouddrive.discord.client;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import de.discordclouddrive.compression.BlockCompression;
import de.discordclouddrive.encryption.BlockCipher;
import de.discordclouddrive.exception.RetryAfterException;
import de.discordclouddrive.storage.block.BlockCodec;
import de.discordclouddrive.transfer.TransferStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

@Timeout(10)
class DiscordDeletionTest {

    private static final String MESSAGE = """
        {"id":"11","channel_id":"12","author":{"id":"13","bot":true},
        "attachments":[{"id":"14","size":%d,"filename":"block.bin","url":"https://cdn.discordapp.com/attachments/12/14/block.bin"}]}
        """;
    private final AtomicInteger deletes = new AtomicInteger();
    private final byte[] plain = {2, 4, 8};
    private final BlockCodec codec = new BlockCodec(new BlockCipher("Testpasswort".toCharArray(), new byte[16]), new BlockCompression(0));
    private HttpServer server;
    private DiscordStorage client;
    private volatile String message;
    private volatile int response = 200;

    @BeforeEach
    void start() throws IOException {
        final byte[] encrypted = this.codec.encode(this.plain);
        this.message = MESSAGE.formatted(encrypted.length);
        this.server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        this.server.createContext("/users/@me", exchange -> send(exchange, 200, "{\"id\":\"13\",\"bot\":true}"));
        this.server.createContext("/channels/12/messages/11", exchange -> {
            if (exchange.getRequestMethod().equals("DELETE")) {
                this.deletes.incrementAndGet();
                send(exchange, 204, "");
                return;
            }
            if (this.response == 429) exchange.getResponseHeaders().add("Retry-After", "1.5");
            send(exchange, this.response, this.message);
        });
        this.server.start();
        this.client = new DiscordStorage("dummy", "12", 0, 1, new TransferStatus(),
            URI.create("http://127.0.0.1:" + this.server.getAddress().getPort() + "/"), request -> {
                assertTrue(request.headers().firstValue("Authorization").isEmpty());
                return encrypted;
            });
    }

    private static void send(final HttpExchange exchange, final int code, final String payload) throws IOException {
        try (exchange) {
            final byte[] data = payload.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(code, data.length == 0 ? -1 : data.length);
            if (data.length > 0) exchange.getResponseBody().write(data);
        }
    }

    @AfterEach
    void stop() {
        this.client.close();
        this.server.stop(0);
    }

    private long delete() throws IOException {
        return this.client.removeVerified("11:14", BlockCodec.hash(this.plain), this.codec, this.deletes::get);
    }

    @Test
    void verifiesIdentityAttachmentProfileAndLastReference() throws IOException {
        final String valid = this.message;
        for (final String field : new String[]{"11", "12", "13", "14", "block.bin"}) {
            this.message = valid.replace("\"" + field + "\"", "\"123\"");
            assertThrows(IOException.class, this::delete);
        }
        this.message = valid;
        assertThrows(IOException.class, () -> this.client.removeVerified("11:14", BlockCodec.hash(new byte[4]), this.codec, this.deletes::get));
        assertThrows(IOException.class, () -> this.client.removeVerified("11:14", BlockCodec.hash(this.plain), this.codec, () -> {
            throw new IOException("Neue Referenz");
        }));
        assertEquals(0, this.deletes.get());
        assertTrue(this.delete() > 0);
        assertEquals(1, this.deletes.get());
    }

    @Test
    void onlyUnknownMessageCountsAsAlreadyDeleted() throws IOException {
        this.response = 404;
        this.message = "{\"code\":10003}";
        assertThrows(IOException.class, this::delete);
        this.message = "{\"code\":10008}";
        assertEquals(0, this.delete());
        assertEquals(0, this.deletes.get());
    }

    @Test
    void retryAfterIsReportedToPersistentQueue() {
        this.response = 429;
        this.message = "{\"retry_after\":0.1}";
        final long before = System.currentTimeMillis();
        final RetryAfterException failure = assertThrows(RetryAfterException.class, this::delete);
        assertTrue(failure.getDeadline() >= before + 1500);
        assertEquals(0, this.deletes.get());
    }

    @Test
    void deniedChannelNeverTriggersDelete() {
        this.response = 403;
        assertThrows(IOException.class, this::delete);
        assertEquals(0, this.deletes.get());
    }
}
