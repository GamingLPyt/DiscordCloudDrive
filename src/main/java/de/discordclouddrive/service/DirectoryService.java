package de.discordclouddrive.service;

import de.discordclouddrive.database.entity.Entry;
import de.discordclouddrive.database.repository.FileRepository;
import lombok.RequiredArgsConstructor;

import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.NotDirectoryException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

@RequiredArgsConstructor
final class DirectoryService {

    private final FileRepository files;
    private final Map<Long, Integer> handles = new HashMap<>();

    private static String name(final String path) throws IOException {
        final int separator = path.lastIndexOf('/');
        final String leaf = path.substring(separator + 1);
        if (separator < 0 || leaf.isBlank() || leaf.length() > 255 || leaf.endsWith(".") || leaf.endsWith(" ") || leaf.matches(".*[\\\\:*?\"<>|\\p{Cntrl}].*") || leaf.matches("(?i)(con|prn|aux|nul|com[1-9]|lpt[1-9])(\\..*)?"))
            throw new AccessDeniedException(path);

        return leaf;
    }

    private Entry parent(final String path) throws IOException {
        final Entry parent = this.files.lookup(path.substring(0, Math.max(1, path.lastIndexOf('/'))));
        if (!parent.directory()) throw new NotDirectoryException(path);

        return parent;
    }

    long create(final String input, final boolean directory, final int width) throws IOException {
        final String path = FileRepository.normalize(input);
        final String name = name(path);
        final long parent = this.parent(path).id();
        if (this.files.child(parent, name) != null) throw new FileAlreadyExistsException(path);

        return this.files.create(parent, name, directory, width);
    }

    long open(final String path, final boolean directory) throws IOException {
        final Entry entry = this.files.lookup(path);
        if (directory && !entry.directory()) throw new NotDirectoryException(path);
        if (!directory && entry.directory()) throw new AccessDeniedException(path);

        this.handles.merge(entry.id(), 1, Integer::sum);

        return entry.id();
    }

    boolean hasOpenFiles() {
        return !this.handles.isEmpty();
    }

    boolean isOpen(final long id) {
        return this.handles.containsKey(id);
    }

    void release(final long id) {
        this.handles.computeIfPresent(id, (file, count) -> count == 1 ? null : count - 1);
    }

    private void checkRemovable(final Entry entry) throws IOException {
        if (entry.id() == Entry.ROOT) throw new AccessDeniedException(entry.name());
        if (entry.directory() && this.files.hasChildren(entry.id())) throw new DirectoryNotEmptyException(entry.name());
    }

    long remove(final String input, final boolean directory, final boolean trash, final Set<Long> preparing) throws IOException {
        final String path = FileRepository.normalize(input);
        final Entry entry = this.files.lookup(path);
        if (directory && !entry.directory()) throw new NotDirectoryException(path);
        if (!directory && entry.directory()) throw new AccessDeniedException(path);

        this.checkRemovable(entry);
        this.files.remove(entry, path, trash, this.isOpen(entry.id()) || preparing.contains(entry.id()));

        return entry.id();
    }

    Entry move(final String path, final String input, final Set<Long> preparing) throws IOException {
        final String destination = FileRepository.normalize(input);
        final String name = name(destination);
        final Entry entry = this.files.lookup(path);
        final Entry parent = this.parent(destination);
        final Set<Long> visited = new HashSet<>();

        for (Entry ancestor = parent; ; ancestor = this.files.id(ancestor.parent())) {
            if (ancestor.id() == entry.id() || !visited.add(ancestor.id()))
                throw new AccessDeniedException(destination);
            if (ancestor.id() == Entry.ROOT) break;
        }

        final Entry other = this.files.child(parent.id(), name);
        final Entry replaced = other != null && other.id() != entry.id() ? other : null;

        if (replaced != null) {
            if (replaced.directory() || entry.directory()) throw new FileAlreadyExistsException(destination);
            this.checkRemovable(replaced);
        }

        this.files.move(entry.id(), parent.id(), name, replaced, replaced != null && (this.isOpen(replaced.id()) || preparing.contains(replaced.id())));
        return replaced;
    }
}
