package de.discordclouddrive.filesystem;

import de.discordclouddrive.configuration.Language;
import com.sun.jna.Native;
import com.sun.jna.platform.win32.Advapi32Util;
import com.sun.jna.win32.StdCallLibrary;
import com.sun.jna.WString;
import lombok.extern.slf4j.Slf4j;

import java.nio.file.Files;
import java.nio.file.Path;

import static com.sun.jna.platform.win32.WinReg.HKEY_CURRENT_USER;
import static com.sun.jna.platform.win32.WinReg.HKEY_LOCAL_MACHINE;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

@Slf4j
public final class DriveIcon {

    private static final String OWNER = "Software\\DiscordCloudDrive";
    private static final String VALUE = "DriveIcon";
    private static final String DRIVES = "Software\\Classes\\Applications\\Explorer.exe\\Drives\\";
    private static final String MACHINE = "Software\\Microsoft\\Windows\\CurrentVersion\\Explorer\\DriveIcons\\";

    private static Path image;

    public static void configure(final Path icon) {
        image = icon;
        apply(null);
    }

    private DriveIcon() {
    }

    private interface Shell extends StdCallLibrary {
        void SHChangeNotify(int event, int flags, WString first, WString second);
    }

    public static void refresh(final Path root) {
        if (image == null) return;
        try {
            Native.load("shell32", Shell.class).SHChangeNotify(0x00001000, 0x0005, new WString(root.toString()), null);
        } catch (final RuntimeException | LinkageError failure) {
            log.warn(Language.text("refreshFailed"), failure);
        }
    }

    private static String key(final String letter) {
        return DRIVES + letter + "\\DefaultIcon";
    }

    private static void clear(final String icon) {
        if (!Advapi32Util.registryValueExists(HKEY_CURRENT_USER, OWNER, VALUE)) return;
        final String letter = Advapi32Util.registryGetStringValue(HKEY_CURRENT_USER, OWNER, VALUE);
        if (!letter.matches("[D-Z]")) return;

        final String key = key(letter);
        if (Advapi32Util.registryValueExists(HKEY_CURRENT_USER, key, "")
            && icon.equals(Advapi32Util.registryGetStringValue(HKEY_CURRENT_USER, key, ""))) {
            Advapi32Util.registryDeleteValue(HKEY_CURRENT_USER, key, "");
            if (Advapi32Util.registryGetValues(HKEY_CURRENT_USER, key).isEmpty()
                && Advapi32Util.registryGetKeys(HKEY_CURRENT_USER, key).length == 0)
                Advapi32Util.registryDeleteKey(HKEY_CURRENT_USER, key);
            final String drive = DRIVES + letter;
            if (Advapi32Util.registryGetValues(HKEY_CURRENT_USER, drive).isEmpty()
                && Advapi32Util.registryGetKeys(HKEY_CURRENT_USER, drive).length == 0)
                Advapi32Util.registryDeleteKey(HKEY_CURRENT_USER, drive);
        }
        Advapi32Util.registryDeleteValue(HKEY_CURRENT_USER, OWNER, VALUE);
    }

    public static void apply(final Path root) {
        final Path icon = image;
        if (icon == null) return;

        try {
            clear(icon.toString());
            if (root == null || !Files.isRegularFile(icon)) return;

            final String letter = root.toString().substring(0, 1);
            if (!letter.matches("[D-Z]") || Advapi32Util.registryKeyExists(HKEY_CURRENT_USER, key(letter))
                || Advapi32Util.registryKeyExists(HKEY_LOCAL_MACHINE, MACHINE + letter + "\\DefaultIcon")
                || Advapi32Util.registryKeyExists(HKEY_LOCAL_MACHINE, key(letter))) return;

            Advapi32Util.registryCreateKey(HKEY_CURRENT_USER, OWNER);
            if (!Advapi32Util.registryCreateKey(HKEY_CURRENT_USER, key(letter))) return;
            Advapi32Util.registrySetStringValue(HKEY_CURRENT_USER, OWNER, VALUE, letter);
            Advapi32Util.registrySetStringValue(HKEY_CURRENT_USER, key(letter), "", icon.toString());
            refresh(root);
        } catch (final RuntimeException | LinkageError failure) {
            log.warn(Language.text("setIconFailed"), failure);
        }
    }
}
