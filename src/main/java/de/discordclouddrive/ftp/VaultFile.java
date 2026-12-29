package de.discordclouddrive.ftp;

import de.discordclouddrive.database.entity.Entry;
import de.discordclouddrive.service.Vault;
import lombok.RequiredArgsConstructor;
import org.apache.ftpserver.ftplet.FtpFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.NoSuchFileException;
import java.util.List;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

@RequiredArgsConstructor
final class VaultFile implements FtpFile {

    private final Vault vault;
    private final String path;

    @Override
    public String getAbsolutePath() {
        return this.path;
    }

    @Override
    public String getName() {
        return this.path.equals("/") ? "/" : this.path.substring(this.path.lastIndexOf('/') + 1);
    }

    private Entry entry() {
        try {
            return this.vault.stat(this.path);
        } catch (final NoSuchFileException missing) {
            return null;
        } catch (final IOException failure) {
            this.vault.getStatus().problem(failure);
            return null;
        }
    }

    @Override
    public boolean isHidden() {
        return this.getName().startsWith(".");
    }

    @Override
    public boolean isDirectory() {
        final Entry entry = this.entry();
        return entry != null && entry.directory();
    }

    @Override
    public boolean isFile() {
        final Entry entry = this.entry();
        return entry != null && !entry.directory();
    }

    @Override
    public boolean doesExist() {
        return this.entry() != null;
    }

    @Override
    public boolean isReadable() {
        return this.doesExist();
    }

    @Override
    public boolean isWritable() {
        return true;
    }

    @Override
    public boolean isRemovable() {
        return !this.path.equals("/") && this.doesExist();
    }

    @Override
    public String getOwnerName() {
        return "drive";
    }

    @Override
    public String getGroupName() {
        return "drive";
    }

    @Override
    public int getLinkCount() {
        return this.isDirectory() ? 2 : 1;
    }

    @Override
    public long getLastModified() {
        final Entry entry = this.entry();
        return entry == null ? 0 : entry.time();
    }

    @Override
    public long getSize() {
        final Entry entry = this.entry();
        return entry == null ? 0 : entry.size();
    }

    @Override
    public Object getPhysicalFile() {
        return this.path;
    }

    @FunctionalInterface
    private interface Change {
        void run() throws IOException;
    }

    private boolean change(final Change change) {
        try {
            synchronized (this.vault) {
                change.run();
            }

            return true;
        } catch (final IOException failure) {
            this.vault.getStatus().problem(failure);
            return false;
        }
    }

    @Override
    public boolean setLastModified(final long time) {
        return this.change(() -> this.vault.touch(this.vault.stat(this.path).id(), time));
    }

    @Override
    public boolean mkdir() {
        return this.change(() -> this.vault.create(this.path, true));
    }

    @Override
    public boolean delete() {
        return this.change(() -> this.vault.remove(this.path, this.vault.stat(this.path).directory()));
    }

    @Override
    public boolean move(final FtpFile destination) {
        return destination instanceof final VaultFile other && other.vault == this.vault
            && this.change(() -> this.vault.move(this.path, other.path));
    }

    @Override
    public List<VaultFile> listFiles() {
        final String prefix = this.path.equals("/") ? "/" : this.path + "/";
        try {
            return this.vault.list(this.path).stream().map(child -> new VaultFile(this.vault, prefix + child.name())).toList();
        } catch (final IOException failure) {
            this.vault.getStatus().problem(failure);
            return null;
        }
    }

    @Override
    public OutputStream createOutputStream(final long offset) throws IOException {
        final long id;
        synchronized (this.vault) {
            final Entry entry = this.entry();
            if (offset < 0 || offset > (entry == null ? 0 : entry.size())) throw new IOException("Invalid offset");
            if (entry == null) this.vault.create(this.path, false);
            id = this.vault.open(this.path);
        }

        return VaultStreams.output(this.vault, id, offset);
    }

    @Override
    public InputStream createInputStream(final long offset) throws IOException {
        synchronized (this.vault) {
            if (offset < 0 || offset > this.getSize()) throw new IOException("Invalid offset");
            return VaultStreams.input(this.vault, this.vault.open(this.path), offset);
        }
    }
}
