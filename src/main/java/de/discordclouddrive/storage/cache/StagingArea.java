package de.discordclouddrive.storage.cache;

import de.discordclouddrive.database.entity.Entry;
import de.discordclouddrive.database.repository.FileRepository;

import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.channels.FileChannel;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import static java.nio.file.StandardOpenOption.WRITE;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

public record StagingArea(Path folder) {

    private Path file(final long id) {
        return this.folder.resolve(id + ".part");
    }

    public Entry current(final Entry entry) throws IOException {
        return entry.dirty() ? entry.staged(Files.size(this.file(entry.id()))) : entry;
    }

    public void recover(final FileRepository files) throws IOException {
        try (final DirectoryStream<Path> paths = Files.newDirectoryStream(this.folder)) {
            for (final Path path : paths) {
                final String name = path.getFileName().toString();
                if (name.matches("copy-\\d+\\.tmp")) Files.deleteIfExists(path);
                if (!name.matches("[1-9]\\d{0,17}\\.part")) continue;
                try {
                    if (files.id(Long.parseLong(name.substring(0, name.indexOf('.')))).dirty()) continue;
                } catch (final NoSuchFileException removed) {
                    Files.deleteIfExists(path);
                    continue;
                }
                Files.deleteIfExists(path);
            }
        }
    }

    public void discard(final long id) throws IOException {
        Files.deleteIfExists(this.file(id));
    }

    public void flush(final long id) throws IOException {
        try (final FileChannel channel = FileChannel.open(this.file(id), WRITE)) {
            channel.force(true);
        }
    }

    public byte[] read(final long id, final long offset, final int length) throws IOException {
        final byte[] bytes = new byte[length];

        try (final RandomAccessFile file = new RandomAccessFile(this.file(id).toFile(), "r")) {
            file.seek(offset);
            file.readFully(bytes);
        }

        return bytes;
    }

    public void mutate(final long id, final long position, final byte[] data) throws IOException {
        try (final RandomAccessFile file = new RandomAccessFile(this.file(id).toFile(), "rw")) {
            if (data == null) file.setLength(position);
            else {
                file.seek(position);
                file.write(data);
            }
        }
    }

    @FunctionalInterface
    public interface Source {
        void copy(final OutputStream output) throws IOException;
    }

    public void materialize(final long id, final Source source) throws IOException {
        final Path temporary = Files.createTempFile(this.folder, "copy-", ".tmp");

        try {
            try (final OutputStream output = Files.newOutputStream(temporary)) {
                source.copy(output);
            }

            Files.move(temporary, this.file(id), StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
