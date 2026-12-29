package de.discordclouddrive.database.repository;

import de.discordclouddrive.database.Database;
import de.discordclouddrive.database.entity.Entry;
import lombok.RequiredArgsConstructor;

import java.io.IOException;
import java.nio.file.*;
import java.util.List;
import java.util.Locale;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

@RequiredArgsConstructor
public final class FileRepository {

    private final Database database;

    private List<Entry> entries(final String condition, final Object... arguments) throws IOException {
        return this.database.query("select id,parent,name,dir,size,time,dirty,width from nodes where " + condition, row -> new Entry(row.getLong(1), row.getLong(2), row.getString(3), row.getBoolean(4), row.getLong(5), row.getLong(6), row.getBoolean(7), row.getInt(8)), arguments);
    }

    public Entry id(final long id) throws IOException {
        return this.entries("id=?", id).stream().findFirst().orElseThrow(() -> new NoSuchFileException("#" + id));
    }

    public Entry child(final long parent, final String name) throws IOException {
        return this.entries("parent=? and k=?", parent, name.toLowerCase(Locale.ROOT)).stream().findFirst().orElse(null);
    }

    public static String normalize(final String input) throws AccessDeniedException {
        final String path = input.replace('\\', '/').replaceAll("/+", "/");
        if (!path.startsWith("/") || path.matches("(?s).*/\\.{1,2}(/.*)?")) throw new AccessDeniedException(input);

        return path.length() > 1 && path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
    }

    public Entry lookup(final String input) throws IOException {
        final String path = normalize(input);
        Entry entry = this.id(Entry.ROOT);

        for (final String component : path.split("/")) {
            if (component.isEmpty()) continue;
            if (!entry.directory()) throw new NotDirectoryException(path);
            entry = this.child(entry.id(), component);

            if (entry == null) throw new NoSuchFileException(path);
        }
        return entry;
    }

    public List<Entry> children(final long parent) throws IOException {
        return this.entries("parent=? order by dir desc,k", parent);
    }

    public boolean hasChildren(final long parent) throws IOException {
        return !this.entries("parent=? limit 1", parent).isEmpty();
    }

    public boolean hasStagedData() throws IOException {
        return !this.database.query("select 1 from nodes where dirty=1 limit 1", row -> true).isEmpty();
    }

    public int pending() throws IOException {
        return this.database.query("select count(*) from nodes where dirty=1 and parent>0", row -> row.getInt(1)).getFirst();
    }

    public List<Long> pendingFiles() throws IOException {
        return this.database.query("select id from nodes where dirty=1 and parent>0 order by time", row -> row.getLong(1));
    }

    public long create(final long parent, final String name, final boolean directory, final int width) throws IOException {
        this.database.execute("insert into nodes(parent,name,k,dir,size,time,dirty,width) values(?,?,?,?,0,?,0,?)", parent, name, name.toLowerCase(Locale.ROOT), directory, System.currentTimeMillis(), width);

        return this.child(parent, name).id();
    }

    public void move(final long id, final long parent, final String name, final Entry replaced, final boolean defer) throws IOException {
        this.database.atomic(() -> {
            if (replaced != null) this.detach(replaced, name, false, defer);

            this.database.execute("update nodes set name=?,k=?,parent=? where id=?", name, name.toLowerCase(Locale.ROOT), parent, id);
        });
    }

    public void remove(final Entry entry, final String path, final boolean trash, final boolean defer) throws IOException {
        this.database.atomic(() -> this.detach(entry, path, trash, defer));
    }

    private void detach(final Entry entry, final String path, final boolean trash, final boolean defer) throws IOException {
        if (!trash && !defer) {
            this.remove(entry.id());
            return;
        }

        this.database.execute("insert into removed values(?,?,?,?,?)", entry.id(), entry.parent(), path, System.currentTimeMillis(), trash);
        this.database.execute("update nodes set parent=-id where id=?", entry.id());
    }

    public void remove(final long id) throws IOException {
        this.database.execute("delete from nodes where id=?", id);
    }

    public void touch(final long id, final long time) throws IOException {
        this.database.execute("update nodes set time=? where id=?", time, id);
    }

    public void stage(final long id) throws IOException {
        this.database.execute("update nodes set dirty=1 where id=?", id);
    }

    public void backup(final Path destination) throws IOException {
        if (Files.exists(destination)) throw new FileAlreadyExistsException(destination.toString());

        this.database.execute("vacuum into ?", destination.toAbsolutePath().toString());
    }
}
