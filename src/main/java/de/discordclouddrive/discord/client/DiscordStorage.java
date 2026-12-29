package de.discordclouddrive.discord.client;

import de.discordclouddrive.configuration.Language;
import com.google.gson.annotations.SerializedName;
import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import de.discordclouddrive.discord.ratelimit.RateLimiter;
import de.discordclouddrive.encryption.BlockCipher;
import de.discordclouddrive.storage.block.BlockCodec;
import de.discordclouddrive.storage.provider.Storage;
import de.discordclouddrive.transfer.TransferStatus;

import java.io.IOException;
import java.net.http.HttpRequest;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.NoSuchFileException;
import java.time.Duration;
import java.util.concurrent.Semaphore;
import java.util.HexFormat;
import java.util.List;

import static java.net.http.HttpRequest.BodyPublishers.*;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

public final class DiscordStorage implements Storage {

    public static final URI API = URI.create("https://discord.com/api/v10/");
    static final String USER_AGENT = "DiscordBot (https://github.com/GamingLPyt, 0.4.0)";
    private static final Duration TIMEOUT = Duration.ofMinutes(3);
    private static final Gson GSON = new Gson();

    private final DiscordHttp http;
    private final URI endpoint;
    private final URI identity;
    private String bot;
    private final String token;
    private final String channel;
    private final Semaphore downloads;
    private final AttachmentSource source;

    @FunctionalInterface
    interface AttachmentSource {
        byte[] fetch(final HttpRequest request) throws IOException;
    }

    private record Attachment(String id, long size, String url, String filename) {
    }

    private record Author(String id, boolean bot) {
    }

    private record Message(String id, @SerializedName("channel_id") String channelId, @SerializedName("webhook_id") String webhookId, Author author, List<Attachment> attachments) {
    }

    public DiscordStorage(final String token, final String channel, final int retries, final int parallel, final TransferStatus status, final URI base) {
        this(token, channel, retries, parallel, status, base, null);
    }

    DiscordStorage(final String token, final String channel, final int retries, final int parallel, final TransferStatus status,
                   final URI base, final AttachmentSource source) {
        if (!channel.matches("[0-9]{1,20}") || !token.strip().matches("[A-Za-z0-9._-]+"))
            throw new IllegalArgumentException(Language.text("checkBot"));
        if (!API.equals(base) && !"127.0.0.1".equals(base.getHost()))
            throw new IllegalArgumentException(Language.text("invalidApi"));
        if (parallel < 1 || retries < 0) throw new IllegalArgumentException(Language.text("transferSettings"));

        this.token = token.strip();
        this.channel = channel;
        this.identity = base.resolve("users/@me");
        this.endpoint = base.resolve("channels/" + channel);
        this.downloads = new Semaphore(parallel, true);
        this.http = new DiscordHttp(retries, new RateLimiter(status));
        this.source = source == null ? request -> this.http.send(request, RateLimiter.CDN, BlockCodec.MAX_ENCODED_BYTES) : source;
    }

    public void check() throws IOException {
        if (!this.channel.equals(this.message("GET", "", noBody(), null).id()))
            throw new IOException(Language.text("channelFailed"));
    }

    @Override
    public String put(final byte[] data) throws IOException {
        if (data.length > BlockCodec.MAX_ENCODED_BYTES) throw new IOException(Language.text("attachmentSize"));

        final String nonce = HexFormat.of().formatHex(BlockCipher.randomBytes(12));
        final String boundary = "DiscordCloudDrive" + nonce;
        final String header = """
            --%s
            Content-Disposition: form-data; name="payload_json"
            Content-Type: application/json

            {"nonce":"%s","enforce_nonce":true,"allowed_mentions":{"parse":[]}}
            --%s
            Content-Disposition: form-data; name="files[0]"; filename="block.bin"
            Content-Type: application/octet-stream

            """.formatted(boundary, nonce, boundary).replace("\n", "\r\n");

        final HttpRequest.BodyPublisher body = concat(ofString(header), ofByteArray(data), ofString("\r\n--" + boundary + "--\r\n"));
        final Message message = this.message("POST", "/messages", body, boundary);
        final Attachment attachment = message.attachments().getFirst();

        if (attachment.size() != data.length) throw new IOException(Language.text("incompleteUpload"));

        final String reference = message.id() + ":" + attachment.id();
        parts(reference);

        return reference;
    }

    private static String[] parts(final String reference) throws IOException {
        if (!reference.matches("[0-9]{1,20}:[0-9]{1,20}")) throw new IOException(Language.text("invalidReference"));

        return reference.split(":");
    }

    @Override
    public void remove(final String reference) throws IOException {
        throw new IOException(Language.text("verifyRequired"));
    }

    private synchronized String bot() throws IOException {
        if (this.bot != null) return this.bot;
        final HttpRequest request = HttpRequest.newBuilder(this.identity).timeout(TIMEOUT)
            .header("Authorization", "Bot " + this.token).header("User-Agent", USER_AGENT).GET().build();

        try {
            final Author author = GSON.fromJson(new String(this.http.send(request, "GETSelf", BlockCodec.MIB), StandardCharsets.UTF_8), Author.class);
            if (author == null || !author.bot() || author.id() == null || !author.id().matches("[0-9]{1,20}"))
                throw new IOException(Language.text("botUnconfirmed"));

            this.bot = author.id();
            return this.bot;
        } catch (final JsonParseException invalid) {
            throw new IOException(Language.text("botInvalid"), invalid);
        }
    }

    @Override
    public long removeVerified(final String reference, final String hash, final BlockCodec codec, final Guard guard) throws IOException {
        final String[] ids = parts(reference);
        final String path = "/messages/" + ids[0];
        this.http.deleting(true);
        try {
            final Message message = this.message("GET", path, noBody(), null);
            if (!ids[0].equals(message.id()) || !this.channel.equals(message.channelId()) || message.webhookId() != null
                || message.author() == null || !message.author().bot() || !this.bot().equals(message.author().id())
                || message.attachments().size() != 1) throw new IOException(Language.text("ownerMismatch"));

            final Attachment attachment = message.attachments().getFirst();
            if (!ids[1].equals(attachment.id()) || !"block.bin".equals(attachment.filename())
                || attachment.url() == null || !attachment.url().startsWith("https://cdn.discordapp.com/attachments/" + this.channel + "/" + ids[1] + "/"))
                throw new IOException(Language.text("unknownBlock"));

            final byte[] data = this.download(attachment);
            codec.decode(data, hash);
            guard.verify();
            this.request("DELETE", path, noBody(), null);

            return data.length;
        } catch (final NoSuchFileException missing) {
            return 0;
        } finally {
            this.http.deleting(false);
        }
    }

    @Override
    public byte[] get(final String reference) throws IOException {
        try {
            this.downloads.acquire();
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IOException(Language.text("interruptedDownload"), exception);
        }

        try {
            final String[] ids = parts(reference);
            final Message message = this.message("GET", "/messages/" + ids[0], noBody(), null);

            for (final Attachment attachment : message.attachments()) {
                if (ids[1].equals(attachment.id())) return this.download(attachment);
            }

            throw new IOException(Language.text("attachmentMissing"));
        } finally {
            this.downloads.release();
        }
    }

    private byte[] download(final Attachment attachment) throws IOException {
        if (attachment.url() == null) throw new IOException(Language.text("urlMissing"));
        final URI uri;

        try {
            uri = URI.create(attachment.url());
        } catch (final IllegalArgumentException invalid) {
            throw new IOException(Language.text("invalidCdn"));
        }

        if (!"https".equals(uri.getScheme()) || !"cdn.discordapp.com".equals(uri.getHost()) || uri.getPort() != -1 || uri.getUserInfo() != null)
            throw new IOException(Language.text("invalidHost"));
        final HttpRequest request = HttpRequest.newBuilder(uri).timeout(TIMEOUT).GET().build();
        final byte[] data = this.source.fetch(request);

        if (data.length != attachment.size()) throw new IOException(Language.text("incompleteDownload"));
        return data;
    }

    private Message message(final String method, final String path, final HttpRequest.BodyPublisher body, final String boundary) throws IOException {
        final byte[] response = this.request(method, path, body, boundary);

        try {
            final Message message = GSON.fromJson(new String(response, StandardCharsets.UTF_8), Message.class);
            if (message == null || message.id() == null) throw new IOException(Language.text("badDiscord"));
            if (!path.isEmpty() && (message.attachments() == null || message.attachments().isEmpty() || message.attachments().contains(null)))
                throw new IOException(Language.text("attachmentMissing"));

            return message;
        } catch (final JsonParseException invalid) {
            throw new IOException(Language.text("badDiscord"), invalid);
        }
    }

    private byte[] request(final String method, final String path, final HttpRequest.BodyPublisher body, final String boundary) throws IOException {
        final HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(this.endpoint + path))
            .timeout(TIMEOUT)
            .header("Authorization", "Bot " + this.token)
            .header("User-Agent", USER_AGENT)
            .method(method, body);

        if (boundary != null) request.header("Content-Type", "multipart/form-data; boundary=" + boundary);
        return this.http.send(request.build(), method + (path.isEmpty() ? "Channel" : "Message"), BlockCodec.MIB);
    }

    @Override
    public void close() {
        this.http.close();
    }
}
