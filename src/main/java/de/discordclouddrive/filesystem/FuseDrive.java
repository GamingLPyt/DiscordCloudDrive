package de.discordclouddrive.filesystem;

import de.discordclouddrive.database.entity.Entry;
import de.discordclouddrive.service.Vault;
import jnr.ffi.Pointer;
import lombok.RequiredArgsConstructor;
import ru.serce.jnrfuse.FuseFillDir;
import ru.serce.jnrfuse.FuseStubFS;
import ru.serce.jnrfuse.struct.FileStat;
import ru.serce.jnrfuse.struct.FuseFileInfo;
import ru.serce.jnrfuse.struct.Statvfs;
import ru.serce.jnrfuse.struct.Timespec;

import java.io.File;
import java.io.IOException;
import java.nio.file.*;
import java.util.List;

import static ru.serce.jnrfuse.ErrorCodes.*;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

@RequiredArgsConstructor
public class FuseDrive extends FuseStubFS {

    private static final int MAX_IO_BYTES = 16 << 20;
    private static final int BLOCK_SIZE = 4096;
    private static final int SECTOR_SIZE = 512;
    private static final long UTIME_OMIT = 1073741822L;
    private static final long UTIME_NOW = 1073741823L;

    private final Vault vault;
    private final Path profile;

    @Override
    protected String getFSName() {
        return "DiscordCloudDrive";
    }

    private static final class UnixUser {
        private static final int USER = com.sun.jna.platform.unix.LibC.INSTANCE.getuid();
        private static final int GROUP = com.sun.jna.platform.unix.LibC.INSTANCE.getgid();
    }

    private interface Operation {
        int run() throws IOException;
    }

    private int call(final Operation action) {
        try {
            return action.run();
        } catch (final NoSuchFileException _) {
            return -ENOENT();
        } catch (final NotDirectoryException _) {
            return -ENOTDIR();
        } catch (final FileAlreadyExistsException _) {
            return -EEXIST();
        } catch (final DirectoryNotEmptyException _) {
            return -ENOTEMPTY();
        } catch (final AccessDeniedException _) {
            return -EACCES();
        } catch (final Exception | LinkageError failure) {
            this.vault.getStatus().problem(failure);
            return -EIO();
        }
    }

    private static void set(final Timespec timestamps, final long millis) {
        if (timestamps != null) {
            timestamps.tv_sec.set(millis / 1000);
            timestamps.tv_nsec.set(millis % 1000 * 1000000);
        }
    }

    private int attr(final Entry entry, final FileStat attributes) {
        if (!de.discordclouddrive.configuration.Host.WINDOWS) {
            attributes.st_uid.set(UnixUser.USER);
            attributes.st_gid.set(UnixUser.GROUP);
        }
        attributes.st_ino.set(entry.id());
        attributes.st_mode.set(entry.directory() ? FileStat.S_IFDIR | 0755 : FileStat.S_IFREG | 0644);
        attributes.st_nlink.set(entry.directory() ? 2 : 1);
        attributes.st_size.set(entry.size());
        attributes.st_blocks.set((entry.size() + SECTOR_SIZE - 1) / SECTOR_SIZE);
        attributes.st_blksize.set(BLOCK_SIZE);

        set(attributes.st_mtim, entry.time());
        set(attributes.st_atim, entry.time());
        set(attributes.st_ctim, entry.time());
        set(attributes.st_birthtime, entry.time());

        return 0;
    }

    private long id(final String path, final FuseFileInfo fileInfo) throws IOException {
        return fileInfo != null && fileInfo.fh.get() > 0 ? fileInfo.fh.get() : this.vault.stat(path).id();
    }

    @Override
    public int getattr(final String path, final FileStat attributes) {
        return this.call(() -> this.attr(this.vault.stat(path), attributes));
    }

    @Override
    public int fgetattr(final String path, final FileStat attributes, final FuseFileInfo fileInfo) {
        return this.call(() -> this.attr(this.vault.byId(this.id(path, fileInfo)), attributes));
    }

    @Override
    public int mkdir(final String path, final long mode) {
        return this.call(() -> {
            this.vault.create(path, true);

            return 0;
        });
    }

    @Override
    public int rmdir(final String path) {
        return this.call(() -> {
            this.vault.remove(path, true);

            return 0;
        });
    }

    @Override
    public int unlink(final String path) {
        return this.call(() -> {
            synchronized (this.vault) {
                if (this.vault.stat(path).directory()) return -EISDIR();
                this.vault.remove(path, false);
            }

            return 0;
        });
    }

    @Override
    public int rename(final String path, final String destination) {
        return this.call(() -> {
            this.vault.move(path, destination);

            return 0;
        });
    }

    @Override
    public int opendir(final String path, final FuseFileInfo fileInfo) {
        return this.call(() -> {
            fileInfo.fh.set(this.vault.openDirectory(path));
            return 0;
        });
    }

    @Override
    public int releasedir(final String path, final FuseFileInfo fileInfo) {
        return this.release(path, fileInfo);
    }

    @Override
    public int readdir(final String path, final Pointer buffer, final FuseFillDir fill, final long offset, final FuseFileInfo fileInfo) {
        return this.call(() -> {
            final long id = this.id(path, fileInfo);
            final List<Entry> children = this.vault.children(id);
            if (fill.apply(buffer, ".", null, 0) != 0 || fill.apply(buffer, "..", null, 0) != 0) return 0;

            for (final Entry entry : children) if (fill.apply(buffer, entry.name(), null, 0) != 0) break;

            return 0;
        });
    }

    @Override
    public int create(final String path, final long mode, final FuseFileInfo fileInfo) {
        return this.call(() -> {
            synchronized (this.vault) {
                this.vault.create(path, false);
                fileInfo.fh.set(this.vault.open(path));
            }

            return 0;
        });
    }

    @Override
    public int open(final String path, final FuseFileInfo fileInfo) {
        return this.call(() -> {
            fileInfo.fh.set(this.vault.open(path));

            return 0;
        });
    }

    @Override
    public int release(final String path, final FuseFileInfo fileInfo) {
        return this.call(() -> {
            if (fileInfo != null && fileInfo.fh.get() > 0) this.vault.release(fileInfo.fh.get());

            return 0;
        });
    }

    @Override
    public int read(final String path, final Pointer buffer, final long size, final long offset, final FuseFileInfo fileInfo) {
        return this.call(() -> {
            final long id = this.id(path, fileInfo);
            final int length = Math.toIntExact(size);
            int copied = 0;

            while (copied < length) {
                final int count = Math.min(length - copied, MAX_IO_BYTES);
                final byte[] bytes = this.vault.read(id, offset + copied, count);
                buffer.put(copied, bytes, 0, bytes.length);
                copied += bytes.length;
                if (bytes.length < count) break;
            }

            return copied;
        });
    }

    @Override
    public int write(final String path, final Pointer buffer, final long size, final long offset, final FuseFileInfo fileInfo) {
        return this.call(() -> {
            final long id = this.id(path, fileInfo);
            final int length = Math.toIntExact(size);
            int copied = 0;

            while (copied < length) {
                final byte[] data = new byte[Math.min(length - copied, MAX_IO_BYTES)];
                buffer.get(copied, data, 0, data.length);
                this.vault.write(id, offset + copied, data);
                copied += data.length;
            }

            return copied;
        });
    }

    @Override
    public int truncate(final String path, final long size) {
        return this.call(() -> {
            this.vault.truncate(this.vault.stat(path).id(), size);

            return 0;
        });
    }

    @Override
    public int ftruncate(final String path, final long size, final FuseFileInfo fileInfo) {
        return this.call(() -> {
            this.vault.truncate(this.id(path, fileInfo), size);

            return 0;
        });
    }

    @Override
    public int flush(final String path, final FuseFileInfo fileInfo) {
        return this.call(() -> {
            this.vault.flush(this.id(path, fileInfo));

            return 0;
        });
    }

    @Override
    public int fsync(final String path, final int sync, final FuseFileInfo fileInfo) {
        return this.flush(path, fileInfo);
    }

    @Override
    public int utimens(final String path, final Timespec[] timestamps) {
        return this.call(() -> {
            if (timestamps != null && timestamps[1].tv_nsec.longValue() == UTIME_OMIT) return 0;

            final long millis = timestamps == null || timestamps[1].tv_nsec.longValue() == UTIME_NOW ? System.currentTimeMillis() : timestamps[1].tv_sec.get() * 1000L + timestamps[1].tv_nsec.longValue() / 1000000L;
            this.vault.touch(this.vault.stat(path).id(), millis);

            return 0;
        });
    }

    @Override
    public int statfs(final String path, final Statvfs attributes) {
        return this.call(() -> {
            // getFileStore would call statfs again on macOS
            final File disk = this.profile.toFile();
            attributes.f_bsize.set(BLOCK_SIZE);
            attributes.f_frsize.set(BLOCK_SIZE);
            attributes.f_blocks.set(disk.getTotalSpace() / BLOCK_SIZE);
            attributes.f_bfree.set(disk.getFreeSpace() / BLOCK_SIZE);
            attributes.f_bavail.set(disk.getUsableSpace() / BLOCK_SIZE);
            attributes.f_namemax.set(255);
            return 0;
        });
    }
}
