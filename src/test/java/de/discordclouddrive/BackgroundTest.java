package de.discordclouddrive;

import de.discordclouddrive.bootstrap.ConnectionService;
import de.discordclouddrive.bootstrap.DesktopInstance;
import de.discordclouddrive.configuration.DrivePreferences;
import de.discordclouddrive.configuration.Login;
import de.discordclouddrive.configuration.Settings;
import de.discordclouddrive.configuration.SettingsStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

class BackgroundTest {

    @TempDir
    Path folder;

    private static Settings settings(final String channel) {
        return new Settings(true, "V:", channel, 8, 3, 128, 1, 2, 4);
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    void protectsLoginAndRestoresOnlyForSameProfile() throws IOException {
        final SettingsStore store = new SettingsStore(this.folder);
        final char[] password = "Prüfung-9-🔒".toCharArray();
        final char[] token = "dummy-token-only".toCharArray();
        final String encrypted;

        try (final Login login = new Login(password, token)) {
            encrypted = login.protect(settings("123"));
        }

        assertArrayEquals(new char[password.length], password);
        assertArrayEquals(new char[token.length], token);

        final DrivePreferences preferences = new DrivePreferences(settings("123"), "44", "Testserver", "#dateien", true, encrypted);
        store.save(preferences);
        final String data = Files.readString(store.home().resolve("settings.properties"));

        assertFalse(data.contains("dummy-token-only"));
        assertFalse(data.contains("Prüfung"));
        assertEquals(preferences, store.preferences());

        try (final Login restored = Login.unlock(store.preferences())) {
            assertArrayEquals("Prüfung-9-🔒".toCharArray(), restored.password());
            assertArrayEquals("dummy-token-only".toCharArray(), restored.token());
        }

        final DrivePreferences changed = new DrivePreferences(settings("456"), "44", "Testserver", "#andere", false, encrypted);
        assertThrows(IOException.class, () -> Login.unlock(changed));
        new ConnectionService(store).forget(preferences);
        assertFalse(store.preferences().automatic());
        assertFalse(store.preferences().startWithWindows());
        assertFalse(Files.readString(store.home().resolve("settings.properties")).contains(encrypted));
    }

    @Test
    void neverRecreatesMissingDatabaseDuringAutoconnect() throws IOException {
        final SettingsStore store = new SettingsStore(this.folder);
        final DrivePreferences missing = new DrivePreferences(settings("123"), "44", "Test", "#test", false, "invalid");

        assertThrows(IOException.class, () -> new ConnectionService(store).restore(missing));
        assertFalse(Files.exists(store.profile(missing.settings())));
        assertThrows(IOException.class, () -> Login.unlock(missing));
    }

    @Test
    void relaunchSignalsFirstInstanceAndReleasesLock() throws IOException, InterruptedException {
        final CountDownLatch activated = new CountDownLatch(1);

        try (final DesktopInstance first = new DesktopInstance(this.folder);
             final DesktopInstance second = new DesktopInstance(this.folder)) {
            assertTrue(first.acquire(false));
            assertFalse(second.acquire(true));
            assertFalse(Files.exists(this.folder.resolve("show-window")));
            first.listen(activated::countDown);
            assertFalse(second.acquire(false));
            assertTrue(activated.await(4, TimeUnit.SECONDS));
        }

        try (final DesktopInstance next = new DesktopInstance(this.folder)) {
            assertTrue(next.acquire(false));
        }
    }
}
