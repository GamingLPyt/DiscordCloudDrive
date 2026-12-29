package de.discordclouddrive.ftp;

import de.discordclouddrive.configuration.Language;
import org.apache.ftpserver.ftplet.*;
import org.apache.ftpserver.usermanager.UsernamePasswordAuthentication;
import org.apache.ftpserver.usermanager.impl.AbstractUserManager;
import org.apache.ftpserver.usermanager.impl.BaseUser;
import org.apache.ftpserver.usermanager.impl.ConcurrentLoginPermission;
import org.apache.ftpserver.usermanager.impl.TransferRatePermission;
import org.apache.ftpserver.usermanager.impl.WritePermission;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.List;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

final class DriveUsers extends AbstractUserManager implements AutoCloseable {

    private final BaseUser account = new BaseUser();
    private final byte[] password;

    DriveUsers(final String name, final String password) {
        if (!name.matches("[A-Za-z0-9._-]{1,48}") || "anonymous".equalsIgnoreCase(name) || "admin".equalsIgnoreCase(name))
            throw new IllegalArgumentException(Language.text("ftpUser"));
        if (password.isBlank() || password.length() < 12) throw new IllegalArgumentException(Language.text("ftpLength"));

        this.password = password.getBytes(StandardCharsets.UTF_8);
        this.account.setName(name);
        this.account.setHomeDirectory("/");
        this.account.setAuthorities(List.of(new WritePermission(), new ConcurrentLoginPermission(8, 8), new TransferRatePermission(0, 0)));
        this.account.setEnabled(true);
    }

    @Override
    public User authenticate(final Authentication authentication) throws AuthenticationFailedException {
        if (!(authentication instanceof final UsernamePasswordAuthentication login)
            || !this.doesExist(login.getUsername()) || login.getPassword() == null) throw new AuthenticationFailedException();

        final byte[] provided = login.getPassword().getBytes(StandardCharsets.UTF_8);
        try {
            if (!MessageDigest.isEqual(this.password, provided)) throw new AuthenticationFailedException();

            return this.account;
        } finally {
            Arrays.fill(provided, (byte) 0);
        }
    }

    @Override
    public boolean doesExist(final String name) {
        return this.account.getName().equals(name);
    }

    @Override
    public User getUserByName(final String name) {
        return this.doesExist(name) ? this.account : null;
    }

    @Override
    public String[] getAllUserNames() {
        return new String[]{this.account.getName()};
    }

    @Override
    public void delete(final String name) throws FtpException {
        throw new FtpException("Read-only account configuration");
    }

    @Override
    public void save(final User user) throws FtpException {
        throw new FtpException("Read-only account configuration");
    }

    @Override
    public void close() {
        Arrays.fill(this.password, (byte) 0);
    }
}
