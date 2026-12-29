package de.discordclouddrive.discord.client;

import de.discordclouddrive.configuration.Language;
import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.annotations.SerializedName;
import de.discordclouddrive.discord.ratelimit.RateLimiter;
import de.discordclouddrive.transfer.TransferStatus;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

public final class DiscordDirectory implements AutoCloseable {

    private static final int PAGE_SIZE = 200;
    private static final int MAX_RESPONSE = 8 << 20;
    private static final int TEXT_CHANNEL = 0;
    private static final int CATEGORY = 4;
    private static final Gson GSON = new Gson();

    private final DiscordHttp http;
    private final URI base;

    public record Choice(String id, String name) {

        @Override
        public String toString() {
            return this.name;
        }
    }

    private record Channel(String id, String name, int type, int position, @SerializedName("parent_id") String parent,
                           @SerializedName("guild_id") String guild) {
    }

    public DiscordDirectory(final URI base) {
        this(base, new RateLimiter(new TransferStatus()));
    }

    public DiscordDirectory(final URI base, final RateLimiter limiter) {
        if (!DiscordStorage.API.equals(base) && !"127.0.0.1".equals(base.getHost()))
            throw new IllegalArgumentException(Language.text("invalidApi"));

        this.base = base;
        this.http = new DiscordHttp(1, limiter);
    }

    public List<Choice> guilds(final String token) throws IOException {
        final Map<String, Choice> guilds = new LinkedHashMap<>();
        String cursor = "";

        while (true) {
            final String path = "users/@me/guilds?limit=" + PAGE_SIZE + cursor;
            final Choice[] page = this.get(token, path, "GETGuilds", Choice[].class);

            for (final Choice guild : page) {
                if (guild == null || !valid(guild.id(), guild.name()) || guilds.putIfAbsent(guild.id(), guild) != null)
                    throw new IOException(Language.text("guildListInvalid"));
            }

            if (page.length < PAGE_SIZE) break;
            cursor = "&after=" + page[page.length - 1].id();
        }

        return guilds.values().stream().sorted(Comparator.comparing(Choice::name, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    public String guildForChannel(final String token, final String channel) throws IOException {
        if (!channel.matches("[0-9]{1,20}")) throw new IOException(Language.text("textChannelInvalid"));

        return this.get(token, "channels/" + channel, "GETChannel", Channel.class).guild();
    }

    public List<Choice> channels(final String token, final String guild) throws IOException {
        if (!guild.matches("[0-9]{1,20}")) throw new IOException(Language.text("guildInvalid"));

        final Channel[] channels = this.get(token, "guilds/" + guild + "/channels", "GETChannels", Channel[].class);
        final Map<String, String> categories = new HashMap<>();

        for (final Channel channel : channels) {
            if (channel == null || !valid(channel.id(), channel.name())) throw new IOException(Language.text("channelsInvalid"));
            if (channel.type() == CATEGORY) categories.put(channel.id(), channel.name() + "  /  ");
        }

        return Arrays.stream(channels)
            .filter(channel -> channel.type() == TEXT_CHANNEL)
            .filter(channel -> channel.guild() == null || channel.guild().equals(guild))
            .sorted(Comparator.comparingInt(Channel::position))
            .map(channel -> new Choice(channel.id(), categories.getOrDefault(channel.parent(), "") + "#" + channel.name()))
            .toList();
    }

    private static boolean valid(final String id, final String name) {
        return id != null && id.matches("[0-9]{1,20}") && name != null && !name.isBlank();
    }

    private <T> T get(final String token, final String path, final String route, final Class<T> type) throws IOException {
        if (!token.matches("[A-Za-z0-9._-]+")) throw new IOException(Language.text("rawToken"));

        final HttpRequest request = HttpRequest.newBuilder(this.base.resolve(path))
            .timeout(Duration.ofSeconds(20))
            .header("Authorization", "Bot " + token)
            .header("User-Agent", DiscordStorage.USER_AGENT)
            .GET().build();
        final byte[] response = this.http.send(request, route, MAX_RESPONSE);

        try {
            final T result = GSON.fromJson(new String(response, StandardCharsets.UTF_8), type);
            if (result == null) throw new IOException(Language.text("emptyResponse"));

            return result;
        } catch (final JsonParseException invalid) {
            throw new IOException(Language.text("invalidResponse"), invalid);
        }
    }

    @Override
    public void close() {
        this.http.close();
    }
}
