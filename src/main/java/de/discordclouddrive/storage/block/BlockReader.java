package de.discordclouddrive.storage.block;

import de.discordclouddrive.configuration.Language;
import de.discordclouddrive.database.entity.Entry;
import de.discordclouddrive.database.entity.Part;
import de.discordclouddrive.database.repository.BlockRepository;
import lombok.RequiredArgsConstructor;

import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

@RequiredArgsConstructor
public final class BlockReader {

    private final BlockRepository repository;
    private final BlockStore blocks;

    private static void validate(final Entry entry) throws IOException {
        if (entry.width() <= 0 || entry.width() > BlockCodec.MAX_BYTES || entry.size() < 0)
            throw new IOException(Language.text("invalidWidth"));
    }

    public List<Part> snapshot(final Entry entry, final long offset, final int length) throws IOException {
        validate(entry);
        final List<Part> parts = new ArrayList<>();
        final long last = (offset + length - 1) / entry.width();

        for (long index = offset / entry.width(); index <= last; index++)
            parts.add(this.repository.part(entry.id(), index));

        return parts;
    }

    public byte[] read(final Entry entry, final List<Part> parts, final long offset, final int length) throws IOException {
        final byte[] result = new byte[length];
        int copied = 0;

        for (final Part part : parts) {
            final int start = (int) ((offset + copied) % entry.width());
            final byte[] block = this.load(part, entry, offset + copied - start);
            final int count = Math.min(block.length - start, length - copied);
            System.arraycopy(block, start, result, copied, count);
            copied += count;
        }

        return result;
    }

    public void copy(final Entry entry, final OutputStream output) throws IOException {
        validate(entry);

        for (long offset = 0; offset < entry.size(); ) {
            final Part part = this.repository.part(entry.id(), offset / entry.width());
            final byte[] data = this.load(part, entry, offset);
            output.write(data);
            offset += data.length;
        }
    }

    private byte[] load(final Part part, final Entry entry, final long offset) throws IOException {
        final byte[] block = this.blocks.load(part);

        if (block.length != Math.min(entry.size() - offset, entry.width()))
            throw new IOException(Language.text("incompleteBlock"));
        return block;
    }
}
