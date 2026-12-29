package de.discordclouddrive;

import com.sun.jna.platform.win32.Shell32;
import com.sun.jna.platform.win32.ShellAPI;
import de.discordclouddrive.filesystem.WindowsDrive;
import de.discordclouddrive.service.Vault;
import de.discordclouddrive.storage.provider.LocalStorage;
import de.discordclouddrive.transfer.TransferStatus;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

class WindowsDeletionTest {

    @TempDir
    Path profile;

    @Test
    void deleteNestedTemporaryTreeThroughWindowsShell() throws Exception {
        final String letter = System.getProperty("test.mount", "");
        Assumptions.assumeTrue(letter.matches("[D-Z]"), "Für den Shell-Test einen freien Buchstaben mit -Dtest.mount=Y angeben");
        final Path root = Path.of(letter + ":\\");
        assertTrue(Files.notExists(root), "Testlaufwerk ist belegt");

        try (final Vault vault = new Vault(this.profile, "Testpasswort".toCharArray(), 3, 4096, 1, 1,
            new LocalStorage(this.profile.resolve("blocks")), new TransferStatus())) {
            final WindowsDrive drive = new WindowsDrive(vault, this.profile);
            try {
                drive.mount(root, false, false, new String[]{"-o", "volname=DiscordCloudDrive,uid=-1,gid=-1,umask=077"});
                final String name = "DiscordCloudDrive-Test-" + UUID.randomUUID();
                final Path folder = Files.createDirectory(root.resolve(name));
                assertTrue(vault.stat("/" + name).directory());
                Files.delete(folder);
                assertTrue(Files.notExists(folder));
                Files.createDirectory(folder);
                final Path child = Files.createDirectories(folder.resolve("Ordner/Unterordner"));
                final Path file = Files.writeString(child.resolve("Text.txt"), "Test");
                Files.delete(file);
                assertTrue(Files.notExists(file));
                Files.writeString(child.resolve("Test.txt"), "Test");
                Files.writeString(folder.resolve("Kopie.txt"), "Test");
                assertTrue(vault.stat("/" + name).directory());

                final ShellAPI.SHFILEOPSTRUCT operation = new ShellAPI.SHFILEOPSTRUCT();
                operation.wFunc = ShellAPI.FO_DELETE;
                operation.pFrom = operation.encodePaths(new String[]{folder.toString()});
                operation.fFlags = ShellAPI.FOF_NO_UI;

                assertEquals(0, Shell32.INSTANCE.SHFileOperation(operation));
                assertFalse(operation.fAnyOperationsAborted);
                assertTrue(Files.notExists(folder));
                assertTrue(vault.list("/").stream().noneMatch(entry -> entry.name().equals(name)));
            } finally {
                drive.umount();
            }
        }
    }
}
