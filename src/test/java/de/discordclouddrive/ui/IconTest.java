package de.discordclouddrive.ui;

import de.discordclouddrive.transfer.DeletionStats;
import de.discordclouddrive.transfer.TransferStatus;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import javax.imageio.ImageIO;

import static org.junit.jupiter.api.Assertions.*;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

class IconTest {

    private static byte[] resource(final String name) throws IOException {
        try (final InputStream stream = IconTest.class.getResourceAsStream("/assets/icons/" + name)) {
            return Objects.requireNonNull(stream, name).readAllBytes();
        }
    }

    @Test
    void allRasterSizesAndEmbeddedFramesMatch(@TempDir final Path folder) throws IOException {
        assertArrayEquals(resource("icon.ico"), Files.readAllBytes(IconManager.driveIcon(folder)));
        assertTrue(resource("icon.svg").length > 100);
        for (final int size : new int[]{16, 20, 24, 32, 40, 48, 64, 96, 128, 256, 512, 1024}) {
            final BufferedImage image = ImageIO.read(new ByteArrayInputStream(resource("icon-" + size + ".png")));
            assertEquals(size, image.getWidth());
            assertEquals(size, image.getHeight());
            assertEquals(0, image.getRGB(0, 0) >>> 24);
            assertEquals(255, image.getRGB(size / 2, size / 2) >>> 24);
        }

        final ByteBuffer icon = ByteBuffer.wrap(resource("icon.ico")).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals(0, icon.getShort());
        assertEquals(1, icon.getShort());
        final int count = icon.getShort();
        final Set<Integer> sizes = new TreeSet<>();
        for (int index = 0; index < count; index++) {
            final int width = Byte.toUnsignedInt(icon.get());
            assertEquals(width, Byte.toUnsignedInt(icon.get()));
            final int size = width == 0 ? 256 : width;
            assertTrue(sizes.add(size));
            icon.getInt();
            assertEquals(32, icon.getShort());
            final int length = icon.getInt();
            final int offset = icon.getInt();
            assertArrayEquals(resource("icon-" + size + ".png"), Arrays.copyOfRange(icon.array(), offset, offset + length));
        }
        assertEquals(Set.of(16, 20, 24, 32, 40, 48, 64, 96, 128, 256), sizes);
    }

    @Test
    void trayImagesAndTransitions() {
        for (final String badge : List.of("icon", "synced", "upload", "download", "sync", "delete", "paused", "limited", "error", "offline"))
            assertNotNull(IconManager.tray(badge));
        final TransferStatus status = new TransferStatus();
        assertEquals("synced", TrayMenu.badge(status, 0, 0, DeletionStats.EMPTY));
        status.getUploads().incrementAndGet();
        assertEquals("upload", TrayMenu.badge(status, 1, 0, DeletionStats.EMPTY));
        status.getDownloads().incrementAndGet();
        assertEquals("sync", TrayMenu.badge(status, 1, 0, DeletionStats.EMPTY));
        assertEquals("delete", TrayMenu.badge(status, 1, 0, new DeletionStats(0, 1, 0, 0, 0, "")));
        status.setPaused(true);
        assertEquals("paused", TrayMenu.badge(status, 1, 0, DeletionStats.EMPTY));
    }
}
