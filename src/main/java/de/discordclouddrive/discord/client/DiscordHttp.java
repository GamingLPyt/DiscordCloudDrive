package de.discordclouddrive.discord.client;

import de.discordclouddrive.configuration.Language;
import com.google.gson.JsonParser;
import de.discordclouddrive.discord.ratelimit.RateLimiter;
import de.discordclouddrive.exception.RetryAfterException;
import de.discordclouddrive.exception.TemporaryNetworkException;
import lombok.RequiredArgsConstructor;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.NoSuchFileException;
import java.time.Duration;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

@RequiredArgsConstructor
final class DiscordHttp implements AutoCloseable {

    private static final int MAX_BACKOFF_EXPONENT = 5;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
    private final int retries;
    private final RateLimiter limiter;
    private volatile int denied;
    private final ThreadLocal<Boolean> deleting = ThreadLocal.withInitial(() -> false);

    void deleting(final boolean active) {
        if (active) this.deleting.set(true);
        else this.deleting.remove();
    }

    byte[] send(final HttpRequest request, final String route, final int maximum) throws IOException {
        try {
            final byte[] response = this.exchange(request, route, maximum);
            this.limiter.offline(false);

            return response;
        } catch (final TemporaryNetworkException failure) {
            this.limiter.offline(true);
            throw failure;
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IOException(Language.text("transferCancelled"), exception);
        }
    }

    private byte[] exchange(final HttpRequest request, final String route, final int maximum) throws IOException, InterruptedException {
        final int budget = this.deleting.get() ? 0 : this.retries;
        int errors = 0;
        while (true) {
            this.limiter.await(route);
            if (this.denied != 0) throw failure(this.denied, route);

            final HttpResponse<byte[]> response;

            try {
                response = this.client.send(request, HttpResponse.BodyHandlers.limiting(HttpResponse.BodyHandlers.ofByteArray(), maximum));
            } catch (final IOException failure) {
                if (errors >= budget) throw new TemporaryNetworkException(Language.text("unreachable"), failure);
                backoff(errors++);
                continue;
            }

            final int code = response.statusCode();
            this.limiter.update(route, code, response.headers(), response.body());
            if (code == 429 && this.deleting.get()) throw new RetryAfterException(this.limiter.deadline(route));
            if (code == 429) continue;
            if (code >= 200 && code < 300) return response.body();
            if (code == 404 && (route.equals("DELETEMessage") || route.equals("GETMessage")) && unknownMessage(response.body()))
                throw new NoSuchFileException(Language.text("alreadyDeleted"));
            if (code >= 500 && errors < budget) {
                backoff(errors++);
                continue;
            }

            if (code >= 500) throw new TemporaryNetworkException(Language.text("unavailable"), failure(code, route));
            if (code == 401 || code == 403 && !RateLimiter.CDN.equals(route) && !route.equals("GETChannels")) this.denied = code;
            throw failure(code, route);
        }
    }

    private static boolean unknownMessage(final byte[] body) {
        try {
            return JsonParser.parseString(new String(body, StandardCharsets.UTF_8)).getAsJsonObject().get("code").getAsInt() == 10008;
        } catch (final RuntimeException invalid) {
            return false;
        }
    }

    private static void backoff(final int attempt) throws InterruptedException {
        Thread.sleep(1000L << Math.min(attempt, MAX_BACKOFF_EXPONENT));
    }

    private static IOException failure(final int code, final String route) {
        return new IOException("Discord HTTP " + code + " (" + route + ")" + switch (code) {
            case 401 -> Language.text("tokenError");
            case 403 -> Language.text("permissionError");
            case 404 -> Language.text("missingMessage");
            case 413 -> Language.text("reduceSize");
            default -> "";
        });
    }

    @Override
    public void close() {
        this.client.close();
    }
}
