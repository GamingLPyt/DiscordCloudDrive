package de.discordclouddrive.bootstrap;

import de.discordclouddrive.configuration.Language;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.ResourceBundle;

import static org.junit.jupiter.api.Assertions.*;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

class PlatformTest {

    @Test
    void languageSelectionPersistsAndBothCataloguesAreComplete(@TempDir final Path home) throws IOException {
        final ResourceBundle english = ResourceBundle.getBundle("i18n.messages", Locale.ENGLISH);
        final ResourceBundle german = ResourceBundle.getBundle("i18n.messages", Locale.GERMAN);
        assertEquals(english.keySet(), german.keySet());
        final Locale previous = Locale.getDefault();
        try {
            Language.save(home, "de");
            assertEquals("de", Files.readString(home.resolve("language.txt")));
            Language.use("de");
            assertEquals("Papierkorb", Language.text("nav.trash"));
            Language.use("en");
            assertEquals("Trash", Language.text("nav.trash"));
        } finally {
            Language.use(previous.getLanguage());
            Locale.setDefault(previous);
        }
    }

    @Test
    void startupEntriesPreserveArgumentsAndEscapePaths() throws IOException {
        final Path java = Path.of("Program Files", "java");
        final Path jar = Path.of("Books & Photos", "test%drive.jar");
        assertTrue(DesktopStartup.launchAgent(java, jar).contains("Books &amp; Photos"));
        assertTrue(DesktopStartup.desktop(java, jar).contains("test%%drive.jar\" --background"));
    }
}
