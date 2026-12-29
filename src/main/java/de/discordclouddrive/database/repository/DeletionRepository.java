package de.discordclouddrive.database.repository;

import de.discordclouddrive.configuration.Language;
import de.discordclouddrive.database.Database;
import de.discordclouddrive.database.entity.DeleteJob;
import de.discordclouddrive.transfer.DeletionStats;
import lombok.RequiredArgsConstructor;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

@RequiredArgsConstructor
public final class DeletionRepository {

    private final Database database;

    public void enqueueUnused() throws IOException {
        this.database.execute("""
            insert or ignore into deletions(ref,hash)
            select ref,hash from blocks where not exists(select 1 from parts where parts.hash=blocks.hash)
            """);
    }

    public DeleteJob claim(final boolean retryOnly) throws IOException {
        final List<DeleteJob> selected = new ArrayList<>(1);
        this.database.atomic(() -> {
            selected.addAll(this.database.query("""
                select ref,hash,attempts from deletions d indexed by ready_deletions
                where state in ('PENDING','RETRY_WAITING') and due<=? and (?=0 or state='RETRY_WAITING')
                and not exists(select 1 from temp.uploads where hash=d.hash)
                and not exists(select 1 from blocks b join parts p using(hash) where b.ref=d.ref)
                order by due,rowid limit 1
                """, row -> new DeleteJob(row.getString(1), row.getString(2), row.getInt(3)), System.currentTimeMillis(), retryOnly));
            if (selected.isEmpty()) return;
            final DeleteJob job = selected.getFirst();

            this.database.execute("delete from blocks where hash=? and ref=?", job.hash(), job.reference());
            this.database.execute("update deletions set state='PROCESSING' where ref=?", job.reference());
        });

        return selected.isEmpty() ? null : selected.getFirst();
    }

    public void verify(final DeleteJob job) throws IOException {
        if (this.database.query("""
            select 1 from deletions d where ref=? and hash=? and state='PROCESSING'
            and not exists(select 1 from blocks where ref=d.ref)
            """, row -> true, job.reference(), job.hash()).isEmpty())
            throw new IOException(Language.text("deleteLocked"));
    }

    public void complete(final DeleteJob job, final long bytes) throws IOException {
        this.database.execute("update deletions set state='COMPLETED',bytes=?,error='' where ref=?", bytes, job.reference());
    }

    public void failed(final DeleteJob job, final String error, final long due) throws IOException {
        this.database.execute("update deletions set state=?,attempts=attempts+1,error=?,due=? where ref=?",
            due == 0 ? "FAILED" : "RETRY_WAITING", error, due, job.reference());
    }

    public void postpone(final DeleteJob job, final long deadline) throws IOException {
        this.database.execute("update deletions set state='RETRY_WAITING',due=? where ref=?", deadline, job.reference());
    }

    public void retry() throws IOException {
        this.database.execute("""
            update deletions set state='RETRY_WAITING',attempts=0,error='',due=0 where state='FAILED'
            """);
    }

    public DeletionStats stats() throws IOException {
        return this.database.query("""
            select sum(state in ('PENDING','RETRY_WAITING')),sum(state='PROCESSING'),sum(state='FAILED'),
                (select blocks from deletion_totals where id=1),(select bytes from deletion_totals where id=1),
                coalesce(max(case when state='FAILED' then error end),'')
            from deletions where state in ('PENDING','RETRY_WAITING','PROCESSING','FAILED')
            """, row -> new DeletionStats(row.getInt(1), row.getInt(2), row.getInt(3), row.getLong(4), row.getLong(5), row.getString(6))).getFirst();
    }
}
