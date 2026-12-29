package de.discordclouddrive.configuration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.ResourceBundle;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

public final class Language {

    private static volatile ResourceBundle messages = bundle(Locale.getDefault().getLanguage());

    private Language() {
    }

    private static ResourceBundle bundle(final String code) {
        return ResourceBundle.getBundle("i18n.messages", code.equals("de") ? Locale.GERMAN : Locale.ENGLISH);
    }

    public static void load(final Path home) throws IOException {
        final Path selection = home.resolve("language.txt");
        final String saved = Files.isRegularFile(selection) ? Files.readString(selection).strip() : Locale.getDefault().getLanguage();
        use(System.getenv().getOrDefault("DCD_LANGUAGE", saved));
    }

    public static void save(final Path home, final String code) throws IOException {
        final Path temporary = Files.createTempFile(home, "language-", ".tmp");
        try {
            Files.writeString(temporary, code);
            Files.move(temporary, home.resolve("language.txt"), StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    public static void use(final String code) {
        messages = bundle(code);
        Locale.setDefault(messages.getLocale());
    }

    public static String code() {
        return messages.getLocale().getLanguage();
    }

    public static String text(final String key) {
        return messages.getString(key);
    }
}
