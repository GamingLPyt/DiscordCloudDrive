package de.discordclouddrive.database.repository;

import de.discordclouddrive.configuration.Language;
import de.discordclouddrive.database.Database;
import de.discordclouddrive.database.entity.Part;
import lombok.RequiredArgsConstructor;

import java.io.IOException;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

@RequiredArgsConstructor
public final class BlockRepository {

    private final Database database;

    public String reference(final String hash) throws IOException {
        return this.database.query("select ref from blocks where hash=?", row -> row.getString(1), hash).stream().findFirst().orElse(null);
    }

    public void track(final String hash, final String reference) throws IOException {
        this.database.execute("insert into deletions(hash,ref) values(?,?)", hash, reference);
    }

    public void add(final String hash, final String reference) throws IOException {
        this.database.execute("insert into blocks values(?,?)", hash, reference);
    }

    public Part part(final long file, final long sequence) throws IOException {
        return this.database.query("select hash,ref from parts join blocks using(hash) where file=? and seq=?", row -> new Part(row.getString(1), row.getString(2)), file, sequence).stream().findFirst().orElseThrow(() -> new IOException(Language.text("missingBlock")));
    }

    public void recordPart(final long file, final long sequence, final String hash) throws IOException {
        this.database.execute("insert into temp.uploads values(?,?,?)", file, sequence, hash);
    }

    public void discardUpload(final long file) throws IOException {
        this.database.execute("delete from temp.uploads where file=?", file);
    }

    public void finish(final long file, final long size, final int width) throws IOException {
        this.database.atomic(() -> {
            this.database.execute("delete from parts where file=?", file);
            this.database.execute("insert into parts select file,seq,hash from temp.uploads where file=?", file);
            this.database.execute("update nodes set dirty=0,size=?,width=? where id=?", size, width, file);
        });
    }

}
