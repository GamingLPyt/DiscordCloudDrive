package de.discordclouddrive.storage.cache;

import lombok.RequiredArgsConstructor;

import java.util.LinkedHashMap;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

@RequiredArgsConstructor
public final class BlockCache {

    private final long capacity;
    private final LinkedHashMap<String, byte[]> blocks = new LinkedHashMap<>(16, 0.75f, true);
    private long size;

    public synchronized byte[] get(final String hash) {
        return this.blocks.get(hash);
    }

    public synchronized void remove(final String hash) {
        final byte[] removed = this.blocks.remove(hash);
        if (removed != null) this.size -= removed.length;
    }

    public synchronized void put(final String hash, final byte[] block) {
        if (block.length == 0 || block.length > this.capacity || this.blocks.containsKey(hash)) return;

        this.blocks.put(hash, block);
        this.size += block.length;

        while (this.size > this.capacity) this.size -= this.blocks.pollFirstEntry().getValue().length;
    }
}
