package de.discordclouddrive.ftp;

import de.discordclouddrive.service.Vault;
import lombok.RequiredArgsConstructor;
import org.apache.ftpserver.ftplet.FileSystemView;
import org.apache.ftpserver.ftplet.FtpException;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

@RequiredArgsConstructor
final class VaultView implements FileSystemView {

    private final Vault vault;
    private String directory = "/";

    @Override
    public VaultFile getHomeDirectory() {
        return new VaultFile(this.vault, "/");
    }

    @Override
    public VaultFile getWorkingDirectory() {
        return new VaultFile(this.vault, this.directory);
    }

    @Override
    public boolean changeWorkingDirectory(final String path) throws FtpException {
        final VaultFile next = this.getFile(path);
        if (!next.isDirectory()) return false;
        this.directory = next.getAbsolutePath();

        return true;
    }

    @Override
    public VaultFile getFile(final String path) throws FtpException {
        if (path == null || path.contains("\\") || path.chars().anyMatch(Character::isISOControl))
            throw new FtpException("Invalid path");

        final String absolute = path.startsWith("/") ? path : this.directory + "/" + path;
        final Deque<String> parts = new ArrayDeque<>();
        for (final String part : absolute.split("/")) {
            if (part.isEmpty() || part.equals(".")) continue;
            if (part.equals("..")) parts.pollLast();
            else parts.addLast(part);
        }

        return new VaultFile(this.vault, "/" + String.join("/", parts));
    }

    @Override
    public boolean isRandomAccessible() {
        return true;
    }

    @Override
    public void dispose() {
        this.directory = "/";
    }
}
