package de.discordclouddrive.database.repository;

import de.discordclouddrive.configuration.Language;
import de.discordclouddrive.database.Database;
import de.discordclouddrive.database.entity.Entry;
import de.discordclouddrive.database.entity.TrashItem;
import lombok.RequiredArgsConstructor;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.NoSuchFileException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

@RequiredArgsConstructor
public final class TrashRepository {

    private final Database database;
    private final FileRepository files;

    public List<TrashItem> items() throws IOException {
        return this.database.query("""
            select id,removed.parent,path,deleted,dir from removed join nodes using(id)
            where trash=1 order by deleted desc,id
            """, row -> new TrashItem(row.getLong(1), row.getLong(2), row.getString(3), row.getLong(4), row.getBoolean(5)));
    }

    public boolean pending(final long id) throws IOException {
        return !this.database.query("select id from removed where id=? and trash=0", row -> row.getLong(1), id).isEmpty();
    }

    public void restore(final long id) throws IOException {
        this.database.atomic(() -> {
            final Set<Long> visited = new HashSet<>();
            this.restore(id, visited);
            if (this.files.id(id).directory()) {
                visited.clear();
                visited.add(id);
                final List<TrashItem> items = this.items();
                boolean changed;
                do {
                    changed = false;
                    for (final TrashItem item : items) {
                        if (visited.contains(item.id()) || !visited.contains(item.parent())) continue;
                        this.restore(item.id(), visited);
                        changed = true;
                    }
                } while (changed);
            }
        });
    }

    private void restore(final long id, final Set<Long> visited) throws IOException {
        if (!visited.add(id)) throw new IOException(Language.text("trashCycle"));
        final long parent = this.database.query("select parent from removed where id=? and trash=1",
            row -> row.getLong(1), id).stream().findFirst().orElseThrow(() -> new NoSuchFileException(Language.text("missingTrashItem")));
        final Entry entry = this.files.id(id);
        if (this.files.id(parent).parent() < 0) this.restore(parent, visited);
        if (this.files.child(parent, entry.name()) != null) throw new FileAlreadyExistsException(entry.name());

        this.database.execute("update nodes set parent=? where id=?", parent, id);
        this.database.execute("delete from removed where id=?", id);
    }

    public List<Long> expired(final long before) throws IOException {
        return this.database.query("select id from removed where trash=1 and deleted<=? order by length(path) desc", row -> row.getLong(1), before);
    }

    public boolean purge(final long id, final long before) throws IOException {
        synchronized (this.database) {
            this.database.execute("""
                delete from nodes where id=? and id in (select id from removed where trash=1 and deleted<=?)
                and not exists(select 1 from removed where parent=nodes.id and trash=1)
                """, id, before);
            return this.database.query("select changes()", row -> row.getInt(1)).getFirst() == 1;
        }
    }
}
