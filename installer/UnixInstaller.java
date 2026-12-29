import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

final class UnixInstaller {

    private static final String NAME = NativeInstaller.NAME;
    private static final Path ICONS = NativeInstaller.ICONS;

    static Path build(final Path work, final String version, final List<String> options) throws Exception {
        final boolean mac = System.getProperty("os.name").startsWith("Mac");
        final boolean arm = System.getProperty("os.arch").equals("aarch64");
        final String architecture = arm ? "arm64" : "x64";
        if (!arm && !System.getProperty("os.arch").matches("amd64|x86_64"))
            throw new IOException("Native installers require x64 or ARM64.");
        if (!mac && !System.getProperty("os.name").equals("Linux"))
            throw new IOException("Unsupported installer platform. Use -Dinstaller.skip=true for a JAR.");

        final Path icon = mac ? macIcon(work) : ICONS.resolve("icon-256.png");
        final List<String> settings = new ArrayList<>(options);
        settings.addAll(List.of("--type", "app-image", "--dest", work.toString(), "--icon", icon.toString(),
            "--add-modules", "java.se,jdk.unsupported,jdk.crypto.ec,jdk.zipfs,jdk.charsets,jdk.localedata,jdk.security.auth,jdk.management",
            "--jlink-options", "--strip-debug --no-header-files --no-man-pages"));
        if (mac) settings.addAll(List.of("--mac-package-identifier", "de.discordclouddrive.desktop"));
        NativeInstaller.pack(settings);
        final Path image = work.resolve(mac ? NAME + ".app" : NAME);
        NativeInstaller.run(image.resolve(mac ? "Contents/MacOS/" + NAME : "bin/" + NAME).toString(), "--self-test");

        if (!mac && Files.isExecutable(Path.of("/usr/bin/dpkg-deb"))) return deb(work, image, version, arm);
        final String format = mac ? "pkg" : "rpm";
        final List<String> packageOptions = new ArrayList<>(List.of("--type", format, "--name", NAME, "--app-version", version,
            "--dest", work.toString(), "--app-image", image.toString()));
        if (!mac) packageOptions.addAll(List.of("--linux-package-name", "discordclouddrive", "--linux-shortcut"));
        NativeInstaller.pack(packageOptions);

        try (final Stream<Path> files = Files.list(work)) {
            final Path file = files.filter(path -> path.toString().endsWith("." + format)).findFirst().orElseThrow();
            final String output = NAME + "-" + version + "-" + architecture + "." + format;
            return Files.move(file, NativeInstaller.TARGET.resolve(output), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static Path deb(final Path work, final Path image, final String version, final boolean arm) throws Exception {
        final String architecture = arm ? "arm64" : "amd64";
        final Path root = Files.createDirectory(work.resolve("deb"));
        final Path control = Files.createDirectory(root.resolve("DEBIAN"));
        Files.writeString(control.resolve("control"), """
            Package: discordclouddrive
            Version: %s
            Architecture: %s
            Section: utils
            Priority: optional
            Maintainer: DiscordCloudDrive
            Depends: libc6, libstdc++6, zlib1g
            Suggests: libfuse2t64 | libfuse2, fuse, libgtk-3-0t64 | libgtk-3-0, libsecret-tools
            Description: DiscordCloudDrive desktop drive and headless FTP server
            """.formatted(version, architecture));

        final Path app = Files.createDirectory(root.resolve("opt")).resolve("discordclouddrive");
        Files.move(image, app);
        final Path bin = Files.createDirectories(root.resolve("usr/bin"));
        Files.createSymbolicLink(bin.resolve("discordclouddrive"), Path.of("/opt/discordclouddrive/bin/DiscordCloudDrive"));
        final Path desktop = Files.createDirectories(root.resolve("usr/share/applications"));
        Files.writeString(desktop.resolve("discordclouddrive.desktop"), """
            [Desktop Entry]
            Type=Application
            Name=DiscordCloudDrive
            Exec=/usr/bin/discordclouddrive
            Icon=discordclouddrive
            Terminal=false
            Categories=Network;FileTransfer;
            """);
        final Path icons = Files.createDirectories(root.resolve("usr/share/icons/hicolor/256x256/apps"));
        Files.copy(ICONS.resolve("icon-256.png"), icons.resolve("discordclouddrive.png"));
        final Path docs = Files.createDirectories(root.resolve("usr/share/doc/discordclouddrive"));
        for (final String name : List.of("README.md", "README.de.md", "HINWEISE.txt")) Files.copy(Path.of(name), docs.resolve(name));

        final Path file = NativeInstaller.TARGET.resolve("discordclouddrive_" + version + "_" + architecture + ".deb");
        NativeInstaller.run("/usr/bin/dpkg-deb", "--root-owner-group", "--build", root.toString(), file.toString());
        return file;
    }

    private static Path macIcon(final Path work) throws Exception {
        final Path icons = Files.createDirectory(work.resolve(NAME + ".iconset"));
        for (final int size : List.of(16, 32, 128, 256, 512)) {
            final String name = "icon_" + size + "x" + size;
            Files.copy(ICONS.resolve("icon-" + size + ".png"), icons.resolve(name + ".png"));
            Files.copy(ICONS.resolve("icon-" + 2 * size + ".png"), icons.resolve(name + "@2x.png"));
        }
        final Path output = work.resolve(NAME + ".icns");
        NativeInstaller.run("/usr/bin/iconutil", "-c", "icns", "-o", output.toString(), icons.toString());
        return output;
    }
}
