package de.discordclouddrive.database;

import de.discordclouddrive.configuration.Language;
import java.io.IOException;
import java.nio.file.Path;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

public final class Database implements AutoCloseable {

    private final Connection connection;

    public Database(final Path directory) throws IOException {
        try {
            this.connection = DriverManager.getConnection("jdbc:sqlite:" + directory.resolve("index.db").toAbsolutePath());
        } catch (final SQLException exception) {
            throw new IOException(Language.text("openIndex"), exception);
        }
    }

    public synchronized void configure() throws IOException {
        this.execute("PRAGMA foreign_keys=ON");
        this.execute("PRAGMA synchronous=FULL");
        this.execute("PRAGMA temp_store=FILE");
        this.execute("""
            create temp table uploads(file integer,seq integer,hash text,primary key(file,seq)) without rowid
            """);
    }

    public synchronized void createSchema() throws IOException {
        this.execute("create table if not exists config(salt blob, verifier blob)");
        this.execute("""
            create table if not exists nodes(id integer primary key autoincrement,parent integer,
            name text,k text,dir integer,size integer,time integer,dirty integer,width integer,unique(parent,k))
            """);
        this.execute("create table if not exists blocks(hash text primary key,ref text not null)");
        this.execute("""
            create table if not exists parts(file integer references nodes(id) on delete cascade,
            seq integer,hash text references blocks(hash),primary key(file,seq))
            """);
        this.execute("create index if not exists by_hash on parts(hash)");
        this.execute("insert or ignore into nodes values(1,0,'','',1,0,?,0,0)", System.currentTimeMillis());
    }

    @FunctionalInterface
    public interface RowMapper<T> {
        T map(final ResultSet row) throws SQLException;
    }

    @FunctionalInterface
    public interface Transaction {
        void run() throws IOException, SQLException;
    }

    private static void bind(final PreparedStatement statement, final Object[] parameters) throws SQLException {
        for (int index = 0; index < parameters.length; index++) statement.setObject(index + 1, parameters[index]);
    }

    public synchronized void execute(final String sql, final Object... parameters) throws IOException {
        try (final PreparedStatement statement = this.connection.prepareStatement(sql)) {
            bind(statement, parameters);
            statement.execute();
        } catch (final SQLException exception) {
            throw new IOException(Language.text("updateIndex"), exception);
        }
    }

    public synchronized <T> List<T> query(final String sql, final RowMapper<T> mapper, final Object... parameters) throws IOException {
        try (final PreparedStatement statement = this.connection.prepareStatement(sql)) {
            bind(statement, parameters);

            try (final ResultSet rows = statement.executeQuery()) {
                final List<T> result = new ArrayList<>();
                while (rows.next()) result.add(mapper.map(rows));
                return result;
            }
        } catch (final SQLException exception) {
            throw new IOException(Language.text("queryIndex"), exception);
        }
    }

    public synchronized void atomic(final Transaction transaction) throws IOException {
        try {
            this.connection.setAutoCommit(false);

            try {
                transaction.run();
                this.connection.commit();
            } catch (final SQLException | IOException | RuntimeException | Error failure) {
                this.connection.rollback();
                throw failure;
            } finally {
                this.connection.setAutoCommit(true);
            }
        } catch (final SQLException exception) {
            throw new IOException(Language.text("indexTransaction"), exception);
        }
    }

    @Override
    public synchronized void close() throws IOException {
        try {
            this.connection.close();
        } catch (final SQLException exception) {
            throw new IOException(Language.text("closeIndex"), exception);
        }
    }
}
