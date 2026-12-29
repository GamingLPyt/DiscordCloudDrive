package de.discordclouddrive.service;

import de.discordclouddrive.configuration.Language;
import de.discordclouddrive.configuration.CleanupSettings;
import de.discordclouddrive.configuration.Settings;
import de.discordclouddrive.database.entity.DeleteJob;
import de.discordclouddrive.database.entity.Entry;
import de.discordclouddrive.database.entity.Part;
import de.discordclouddrive.database.entity.TrashItem;
import de.discordclouddrive.database.Profile;
import de.discordclouddrive.database.repository.BlockRepository;
import de.discordclouddrive.database.repository.DeletionRepository;
import de.discordclouddrive.database.repository.FileRepository;
import de.discordclouddrive.database.repository.TrashRepository;
import de.discordclouddrive.storage.block.BlockCodec;
import de.discordclouddrive.storage.block.BlockReader;
import de.discordclouddrive.storage.block.BlockStore;
import de.discordclouddrive.storage.cache.BlockCache;
import de.discordclouddrive.storage.cache.StagingArea;
import de.discordclouddrive.storage.provider.Storage;
import de.discordclouddrive.transfer.DeleteQueue;
import de.discordclouddrive.transfer.DeletionStats;
import de.discordclouddrive.transfer.TransferStatus;
import de.discordclouddrive.transfer.UploadQueue;
import de.discordclouddrive.transfer.UploadTask;
import lombok.Getter;

import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.NoSuchFileException;
import java.nio.file.NotDirectoryException;
import java.nio.file.Path;
import java.util.*;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

public final class Vault implements AutoCloseable {

    private final Profile profile;
    private final Storage storage;
    private final FileRepository files;
    private final DirectoryService directory;
    private final BlockRepository parts;
    private final BlockStore blocks;
    private final BlockReader reader;
    private final StagingArea staging;
    private final UploadQueue queue;
    private final int width;
    @Getter
    private final TransferStatus status;

    private final Map<Long, UploadTask> running = new HashMap<>();
    private final Set<Long> preparing = new HashSet<>();
    private final CleanupSettings cleanup;
    private final TrashRepository trash;
    private final DeletionRepository deletions;
    private final DeleteQueue deleteQueue;
    private final Map<String, Integer> readers = new HashMap<>();
    private boolean started;
    private boolean cleaning;
    private volatile boolean closed;

    public Vault(final Path folder, final char[] password, final int level, final int width, final int cacheMiB, final int parallelism, final Storage storage, final TransferStatus status) throws IOException {
        this(folder, password, level, width, cacheMiB, parallelism, storage, status, CleanupSettings.DEFAULT);
    }

    public Vault(final Path folder, final char[] password, final int level, final int width, final int cacheMiB, final int parallelism,
                 final Storage storage, final TransferStatus status, final CleanupSettings cleanup) throws IOException {
        if (width < 1 || width > BlockCodec.MAX_BYTES || parallelism < 1 || parallelism > Settings.MAX_PARALLEL || cacheMiB < 0) {
            Arrays.fill(password, '\0');
            throw new IllegalArgumentException(Language.text("invalidStorage"));
        }

        this.width = width;
        this.storage = storage;
        this.status = status;
        this.profile = Profile.open(folder, password, level);
        this.files = new FileRepository(this.profile.database());
        this.directory = new DirectoryService(this.files);
        this.parts = new BlockRepository(this.profile.database());

        final BlockCache cache = new BlockCache((long) cacheMiB * BlockCodec.MIB);

        this.blocks = new BlockStore(this.parts, this.profile.codec(), storage, cache, status);
        this.reader = new BlockReader(this.parts, this.blocks);
        this.staging = new StagingArea(folder.resolve("staging"));
        this.queue = new UploadQueue(parallelism, status);
        this.cleanup = cleanup;
        this.deletions = new DeletionRepository(this.profile.database());
        this.trash = new TrashRepository(this.profile.database(), this.files);
        this.deleteQueue = new DeleteQueue(cleanup, this.deletions, storage, this.profile.codec(), status);
        try {
            this.staging.recover(this.files);
        } catch (final IOException failure) {
            this.profile.close();
            throw failure;
        }
    }

    public synchronized void start() {
        if (this.started || this.closed) return;

        this.started = true;
        this.queue.start(this::pendingFiles, this::sync);
        this.deleteQueue.start(this::claim, this::expire);
    }

    private synchronized List<Long> pendingFiles() throws IOException {
        if (this.closed || this.cleaning) return List.of();

        return this.files.pendingFiles().stream().filter(file -> !this.directory.isOpen(file)).toList();
    }

    public synchronized boolean hasOpenFiles() {
        return this.directory.hasOpenFiles();
    }

    public void retry() throws IOException {
        this.deletions.retry();
        this.queue.retry();
        if (!this.cleanup.automatic()) this.deleteQueue.retry(this::claimRetry);
    }

    public int pending() throws IOException {
        return this.files.pending();
    }

    public int failures() {
        return this.queue.failures();
    }

    public synchronized void backup(final Path destination) throws IOException {
        if (this.files.hasStagedData()) throw new IOException(Language.text("stagedData"));
        if (this.cleaning || !this.preparing.isEmpty())
            throw new IOException(Language.text("finishTransfers"));

        this.files.backup(destination);
    }

    public synchronized Entry stat(final String path) throws IOException {
        return this.staging.current(this.files.lookup(path));
    }

    public synchronized Entry byId(final long id) throws IOException {
        return this.staging.current(this.files.id(id));
    }

    public synchronized List<Entry> list(final String path) throws IOException {
        return this.children(this.files.lookup(path).id());
    }

    public synchronized List<Entry> children(final long id) throws IOException {
        final Entry parent = this.files.id(id);
        if (!parent.directory()) throw new NotDirectoryException(parent.name());

        final List<Entry> children = this.files.children(parent.id());
        for (int index = 0; index < children.size(); index++)
            children.set(index, this.staging.current(children.get(index)));

        return children;
    }

    public synchronized long create(final String path, final boolean directory) throws IOException {
        return this.directory.create(path, directory, this.width);
    }

    public synchronized long open(final String path) throws IOException {
        final long id = this.directory.open(path, false);
        this.cancel(id);

        return id;
    }

    public synchronized long openDirectory(final String path) throws IOException {
        return this.directory.open(path, true);
    }

    public synchronized void release(final long id) throws IOException {
        this.directory.release(id);
        this.finalizeRemoval(id);
    }

    private void finalizeRemoval(final long id) throws IOException {
        if (this.directory.isOpen(id) || this.preparing.contains(id) || !this.trash.pending(id)) return;
        this.files.remove(id);
        this.discard(id);
    }

    private void discard(final long id) {
        try {
            this.staging.discard(id);
        } catch (final IOException failure) {
            this.status.problem(failure);
        }
    }

    public synchronized void touch(final long id, final long time) throws IOException {
        this.files.touch(id, time);
    }

    public synchronized void remove(final String path, final boolean directory) throws IOException {
        this.forget(this.directory.remove(path, directory, this.cleanup.trash(), this.preparing), this.cleanup.trash());
    }

    public synchronized void move(final String path, final String destination) throws IOException {
        final Entry replaced = this.directory.move(path, destination, this.preparing);
        if (replaced != null) this.forget(replaced.id(), false);
    }

    private void cancel(final long id) {
        final UploadTask task = this.running.get(id);
        if (task != null) task.cancel();
    }

    private void forget(final long id, final boolean kept) {
        this.cancel(id);
        this.queue.reset(id);
        if (!kept && !this.directory.isOpen(id) && !this.preparing.contains(id)) this.discard(id);
    }

    public byte[] read(final long id, final long offset, final int count) throws IOException {
        if (offset < 0 || count < 0) throw new IOException(Language.text("invalidRange"));

        final Entry entry;
        final List<Part> snapshot;
        final int length;

        synchronized (this) {
            this.checkOpen();
            entry = this.byId(id);
            if (entry.directory()) throw new AccessDeniedException(entry.name());
            if (offset >= entry.size() || count == 0) return new byte[0];
            length = (int) Math.min(count, entry.size() - offset);
            if (entry.dirty()) return this.staging.read(id, offset, length);
            snapshot = this.reader.snapshot(entry, offset, length);
            for (final Part part : snapshot) this.readers.merge(part.reference(), 1, Integer::sum);
        }

        try {
            return this.reader.read(entry, snapshot, offset, length);
        } finally {
            synchronized (this) {
                for (final Part part : snapshot) this.readers.computeIfPresent(part.reference(), (_, references) -> references == 1 ? null : references - 1);
                this.notifyAll();
            }
        }
    }

    public void write(final long id, final long offset, final byte[] data) throws IOException {
        if (offset < 0 || offset > Long.MAX_VALUE - data.length) throw new IOException(Language.text("invalidPosition"));
        this.mutate(id, offset, data);
    }

    public void truncate(final long id, final long size) throws IOException {
        if (size < 0) throw new IOException(Language.text("invalidSize"));
        this.mutate(id, size, null);
    }

    private void mutate(final long id, final long position, final byte[] data) throws IOException {
        final Entry entry;

        synchronized (this) {
            while (this.preparing.contains(id)) this.awaitChange();
            this.checkOpen();
            entry = this.byId(id);
            if (entry.directory()) throw new AccessDeniedException(entry.name());
            this.cancel(id);
            this.queue.reset(id);

            if (entry.dirty()) {
                this.update(id, position, data);
                return;
            }

            this.preparing.add(id);
        }

        try {
            this.staging.materialize(id, output -> {
                if (data != null || position > 0) this.reader.copy(entry, output);
            });

            synchronized (this) {
                this.checkOpen();
                this.files.id(id);
                this.staging.mutate(id, position, data);
                this.files.stage(id);
                this.files.touch(id, System.currentTimeMillis());
            }

        } finally {
            synchronized (this) {
                this.preparing.remove(id);
                this.notifyAll();
                this.finalizeRemoval(id);
            }
        }
    }

    private void update(final long id, final long position, final byte[] data) throws IOException {
        this.staging.mutate(id, position, data);
        this.files.touch(id, System.currentTimeMillis());
    }

    public synchronized void flush(final long id) throws IOException {
        if (this.files.id(id).dirty()) this.staging.flush(id);
    }

    private synchronized UploadTask prepareUpload(final long id) throws IOException {
        if (this.closed || this.cleaning || this.status.isPaused() || this.running.containsKey(id) || this.directory.isOpen(id) || this.preparing.contains(id))
            return null;
        final Entry entry;

        try {
            entry = this.files.id(id);
        } catch (final NoSuchFileException _) {
            return null;
        }

        if (!entry.dirty() || entry.parent() < 0) return null;

        try {
            this.staging.flush(id);
            final UploadTask task = new UploadTask(this.staging.current(entry), this.width, this.staging, this.blocks, this.status, this.parts);
            this.running.put(id, task);

            return task;
        } catch (final IOException failure) {
            this.queue.failed(id, failure);
            throw failure;
        }
    }

    public void sync(final long id) throws IOException {
        final UploadTask task = this.prepareUpload(id);
        if (task == null) return;

        this.status.getUploads().incrementAndGet();
        try (task) {
            task.upload();

            synchronized (this) {
                task.commit();
                this.queue.reset(id);
            }

        } catch (final IOException | RuntimeException failure) {

            synchronized (this) {
                if (!task.stopped()) this.queue.failed(id, failure);
            }

            throw failure;
        } finally {
            synchronized (this) {
                this.status.getUploads().decrementAndGet();
                this.running.remove(id);
                this.notifyAll();
            }
        }
    }

    public DeletionStats deletions() throws IOException {
        return this.deletions.stats();
    }

    public List<TrashItem> trash() throws IOException {
        return this.trash.items();
    }

    public synchronized void restore(final long id) throws IOException {
        this.checkOpen();
        this.trash.restore(id);
    }

    private void expire() throws IOException {
        if (!this.cleanup.trash() || !this.cleanup.expire()) return;

        this.purge(System.currentTimeMillis() - this.cleanup.retentionDays() * 86_400_000L);
    }

    public void emptyTrash() throws IOException {
        this.purge(Long.MAX_VALUE);
    }

    private void purge(final long before) throws IOException {
        for (final long id : this.trash.expired(before)) {
            synchronized (this) {
                if (this.closed) return;
                if (this.directory.isOpen(id) || this.preparing.contains(id)) continue;
                if (this.trash.purge(id, before)) this.discard(id);
            }
        }
    }

    private synchronized DeleteJob claimRetry() throws IOException {
        if (this.closed || this.cleaning) return null;
        return this.reserve(true);
    }

    private synchronized DeleteJob claim() throws IOException {
        if (this.closed || this.cleaning) return null;
        return this.reserve(false);
    }

    private DeleteJob reserve(final boolean retryOnly) throws IOException {
        final DeleteJob job = this.deletions.claim(retryOnly);
        if (job == null) return null;
        if (this.readers.containsKey(job.reference())) {
            this.deletions.postpone(job, System.currentTimeMillis() + 500);
            return null;
        }

        this.blocks.invalidate(job.hash());
        return job;
    }

    public int clean() throws IOException {
        synchronized (this) {
            this.checkOpen();
            if (this.cleaning || !this.running.isEmpty() || this.pending() != 0 || this.hasOpenFiles()
                || !this.readers.isEmpty() || !this.preparing.isEmpty() || this.deletions().active() > 0)
                throw new IOException(Language.text("activeTransfers"));

            this.deletions.enqueueUnused();
            this.cleaning = true;
        }

        try {
            int removed = 0;
            while (!this.closed) {
                final DeleteJob job;
                synchronized (this) {
                    job = this.reserve(false);
                }
                if (job == null) break;
                if (this.deleteQueue.process(job)) removed++;
            }

            return removed;
        } finally {
            synchronized (this) {
                this.cleaning = false;
                this.notifyAll();
            }
        }
    }

    private void checkOpen() throws IOException {
        if (this.closed) throw new IOException(Language.text("profileClosed"));
    }

    private void awaitChange() throws IOException {
        try {
            this.wait();
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IOException(Language.text("interrupted"), exception);
        }
    }

    @Override
    public void close() throws IOException {
        synchronized (this) {
            this.closed = true;
            this.running.values().forEach(UploadTask::cancel);
        }

        this.queue.close();
        this.deleteQueue.close();

        synchronized (this) {
            while (this.cleaning || !this.readers.isEmpty() || !this.preparing.isEmpty() || !this.running.isEmpty())
                this.awaitChange();
        }

        try (this.profile) {
            this.storage.close();
        }
    }
}
