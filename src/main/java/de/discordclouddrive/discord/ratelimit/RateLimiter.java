package de.discordclouddrive.discord.ratelimit;

import de.discordclouddrive.configuration.Language;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import de.discordclouddrive.transfer.TransferStatus;
import lombok.extern.slf4j.Slf4j;
import lombok.RequiredArgsConstructor;

import java.net.http.HttpHeaders;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

@Slf4j
@RequiredArgsConstructor
public final class RateLimiter {

    public static final String CDN = "cdn";
    private static final String GLOBAL = "*";
    private static final long DEFAULT_DELAY = 1100;
    private static final long SAFETY_MARGIN = 80;
    private static final long REQUEST_INTERVAL = 1000 / 50 + 1;

    private final TransferStatus status;
    private final Map<String, Long> deadlines = new HashMap<>();
    private final Map<String, String> buckets = new HashMap<>();
    private long nextRequest;

    public void offline(final boolean offline) {
        this.status.setOffline(offline);
    }

    public void await(final String route) throws InterruptedException {
        long delay;
        while ((delay = this.reserve(route)) > 0) {
            if (delay > REQUEST_INTERVAL)
                this.status.getUntil().accumulateAndGet(System.currentTimeMillis() + delay, Math::max);
            Thread.sleep(delay);
        }
    }

    private synchronized long reserve(final String route) {
        final long now = System.currentTimeMillis();
        final long global = CDN.equals(route) ? 0 : Math.max(this.nextRequest, this.deadlines.getOrDefault(GLOBAL, 0L));
        final long bucket = this.deadlines.getOrDefault(this.buckets.getOrDefault(route, route), 0L);
        final long delay = Math.max(global, bucket) - now;

        if (delay <= 0 && !CDN.equals(route)) this.nextRequest = now + REQUEST_INTERVAL;
        return delay;
    }

    public synchronized long deadline(final String route) {
        final long deadline = Math.max(this.deadlines.getOrDefault(GLOBAL, 0L), this.deadlines.getOrDefault(this.buckets.getOrDefault(route, route), 0L));
        this.status.getUntil().accumulateAndGet(deadline, Math::max);

        return deadline;
    }

    private static long millis(final String value) {
        try {
            final double seconds = Double.parseDouble(value);
            if (!Double.isFinite(seconds) || seconds < 0 || seconds > Integer.MAX_VALUE) return DEFAULT_DELAY;

            return (long) Math.ceil(seconds * 1000) + SAFETY_MARGIN;
        } catch (final NumberFormatException invalid) {
            return DEFAULT_DELAY;
        }
    }

    public synchronized void update(final String route, final int code, final HttpHeaders headers, final byte[] body) {
        final String bucket = headers.firstValue("X-RateLimit-Bucket").orElse(this.buckets.getOrDefault(route, route));
        this.buckets.put(route, bucket);
        final long now = System.currentTimeMillis();

        if (headers.firstValue("X-RateLimit-Remaining").orElse("").equals("0")) {
            final long reset = headers.firstValue("X-RateLimit-Reset-After").map(RateLimiter::millis).orElse(DEFAULT_DELAY);
            this.deadlines.merge(bucket, now + reset, Math::max);
        }

        if (code != 429) return;

        long delay = headers.firstValue("Retry-After").map(RateLimiter::millis).orElse(0L);
        boolean global = headers.firstValue("X-RateLimit-Global").isPresent() || headers.firstValue("X-RateLimit-Scope").orElse("").equals("global");

        try {
            final JsonObject response = JsonParser.parseString(new String(body, StandardCharsets.UTF_8)).getAsJsonObject();
            if (response.has("retry_after")) delay = Math.max(delay, millis(response.get("retry_after").getAsString()));
            global |= response.has("global") && response.get("global").getAsBoolean();
        } catch (final RuntimeException invalid) {
            log.debug(Language.text("rateResponse"));
        }

        this.deadlines.merge(global && !CDN.equals(route) ? GLOBAL : bucket,
            now + (delay == 0 ? DEFAULT_DELAY : delay), Math::max);
    }
}
