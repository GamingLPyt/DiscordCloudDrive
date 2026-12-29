package de.discordclouddrive.database;

import java.io.IOException;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

final class DeletionSchema {

    private DeletionSchema() {
    }

    static void install(final Database database) throws IOException {
        database.atomic(() -> {
            database.execute("create index temp.upload_hash on uploads(hash)");
            database.execute("create index if not exists by_reference on blocks(ref)");
            database.execute("""
                create table if not exists removed(
                    id integer primary key references nodes(id) on delete cascade,
                    parent integer not null, path text not null, deleted integer not null, trash integer not null)
                """);
            database.execute("""
                create index if not exists removed_parent on removed(parent)
                """);
            database.execute("""
                create table if not exists deletions(
                    ref text primary key, hash text not null, state text not null default 'PENDING',
                    attempts integer not null default 0, due integer not null default 0,
                    error text not null default '', bytes integer not null default 0)
                """);
            database.execute("create table if not exists deletion_totals(id integer primary key,blocks integer,bytes integer)");
            database.execute("""
                insert or ignore into deletion_totals
                select 1,count(*),coalesce(sum(bytes),0) from deletions where state='COMPLETED' and bytes>0
                """);
            database.execute("""
                create trigger if not exists count_completed after update of state on deletions
                when new.state='COMPLETED' and old.state!='COMPLETED' and new.bytes>0
                begin
                    update deletion_totals set blocks=blocks+1,bytes=bytes+new.bytes where id=1;
                end
                """);
            database.execute("create index if not exists ready_deletions on deletions(due) where state in ('PENDING','RETRY_WAITING')");
            database.execute("create index if not exists due_deletions on deletions(state,due)");
            database.execute("""
                create trigger if not exists orphan after delete on parts
                when not exists(select 1 from parts where hash=old.hash)
                begin
                    insert or ignore into deletions(ref,hash) select ref,hash from blocks where hash=old.hash;
                end
                """);
            database.execute("""
                create trigger if not exists referenced after insert on parts
                begin
                    delete from deletions where state='PENDING' and ref=(select ref from blocks where hash=new.hash);
                end
                """);
            database.execute("""
                create trigger if not exists protect_claim before insert on blocks
                when exists(select 1 from deletions where ref=new.ref and state!='PENDING')
                begin
                    select raise(abort,'Block bereits zur Löschung gesperrt');
                end
                """);
            database.execute("update deletions set state='RETRY_WAITING',due=0 where state='PROCESSING'");
            database.execute("delete from nodes where id in (select id from removed where trash=0)");
        });
    }
}
