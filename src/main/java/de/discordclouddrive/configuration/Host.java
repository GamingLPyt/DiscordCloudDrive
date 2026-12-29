package de.discordclouddrive.configuration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

public final class Host {

    public static final boolean WINDOWS = System.getProperty("os.name").startsWith("Windows");
    public static final boolean MAC = System.getProperty("os.name").startsWith("Mac");
    public static final Path HOME = Path.of(System.getProperty("user.home")).toAbsolutePath();

    private Host() {
    }

    public static Path base() {
        if (WINDOWS) return Path.of(System.getenv().getOrDefault("LOCALAPPDATA", HOME.toString()));
        if (MAC) return HOME.resolve("Library/Application Support");

        return Path.of(System.getenv().getOrDefault("XDG_DATA_HOME", HOME.resolve(".local/share").toString()));
    }

    public static String defaultDrive() {
        return WINDOWS ? "V:" : HOME.resolve("DiscordCloudDrive").toString();
    }

    public static Path mountPoint(final String drive, final Path profile) throws IOException {
        if (WINDOWS) {
            if (!drive.matches("[D-Z]:")) throw new IOException(Language.text("invalidDrive"));

            final Path root = Path.of(drive + "\\");
            if (!Files.notExists(root)) throw new IOException(Language.text("driveBusy"));

            return root;
        }

        final Path directory = Path.of(drive).normalize();
        if (!directory.isAbsolute() || directory.getParent() == null || Files.isSymbolicLink(directory))
            throw new IOException(Language.text("chooseMount"));

        Files.createDirectories(directory);
        final Path root = directory.toRealPath();
        final Path data = Files.exists(profile) ? profile.toRealPath() : profile.toAbsolutePath().normalize();
        if (root.startsWith(data) || data.startsWith(root) || root.equals(HOME))
            throw new IOException(Language.text("mountSeparate"));

        try (final Stream<Path> entries = Files.list(root)) {
            if (entries.findAny().isPresent()) throw new IOException(Language.text("mountEmpty"));
        }

        return root;
    }

    public static String[] options() {
        if (WINDOWS) return new String[]{"-o", "volname=DiscordCloudDrive,uid=-1,gid=-1,umask=077"};

        final String options = "fsname=DiscordCloudDrive,umask=077,hard_remove,attr_timeout=0,entry_timeout=0,negative_timeout=0";
        return new String[]{"-o", MAC ? options + ",volname=DiscordCloudDrive,noappledouble" : options};
    }
}
