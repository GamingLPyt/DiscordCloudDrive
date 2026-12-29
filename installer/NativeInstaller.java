import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

final class NativeInstaller {

    static final String NAME = "DiscordCloudDrive";
    static final Path TARGET = Path.of("target").toAbsolutePath().normalize();
    static final Path ICONS = Path.of("src/main/resources/assets/icons").toAbsolutePath();
    static final Path JAR = TARGET.resolve(NAME + ".jar");
    private static final Path VENDOR = Path.of("installer/vendor").toAbsolutePath();
    private static final Path BIN = Path.of(System.getProperty("java.home"), "bin");
    private static final boolean WINDOWS = System.getProperty("os.name").startsWith("Windows");

    public static void main(final String[] arguments) throws Exception {
        final String version = arguments[0];
        if (!version.matches("[0-9]+\\.[0-9]+\\.[0-9]+"))
            throw new IOException("Native packages require a numeric major.minor.patch version. Use -Dinstaller.skip=true for JAR builds.");

        final Path work = Files.createTempDirectory(TARGET, "packaging-");
        try {
            final Path input = Files.createDirectory(work.resolve("input"));
            Files.copy(JAR, input.resolve(JAR.getFileName()));
            final List<Path> artifacts = new ArrayList<>();
            artifacts.add(JAR);
            final List<String> options = List.of("--name", NAME, "--app-version", version, "--input", input.toString(),
                "--main-jar", JAR.getFileName().toString(), "--main-class", "de.discordclouddrive.DiscordCloudDrive",
                "--java-options", "-Xmx1536m", "--java-options", "--enable-native-access=ALL-UNNAMED");

            if (WINDOWS) windows(work, version, arguments[1], options, artifacts);
            else artifacts.add(UnixInstaller.build(work, version, options));

            final List<String> sums = new ArrayList<>();
            for (final Path artifact : artifacts) {
                System.out.println("Built " + artifact);
                sums.add(sha256(artifact) + "  " + TARGET.relativize(artifact).toString().replace('\\', '/'));
            }
            Files.write(TARGET.resolve("SHA256SUMS.txt"), sums);
        } finally {
            try (final Stream<Path> paths = Files.walk(work)) {
                for (final Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
    }

    static void pack(final List<String> options, final String... extra) throws IOException, InterruptedException {
        final List<String> command = new ArrayList<>();
        command.add(BIN.resolve(WINDOWS ? "jpackage.exe" : "jpackage").toString());
        command.addAll(options);
        command.addAll(List.of(extra));
        run(command.toArray(String[]::new));
    }

    static void run(final String... command) throws IOException, InterruptedException {
        final int result = new ProcessBuilder(command).inheritIO().start().waitFor();
        if (result != 0) throw new IOException(command[0] + " exited with code " + result);
    }

    private static void windows(final Path work, final String version, final String compiler,
                                final List<String> options, final List<Path> artifacts) throws Exception {
        if (!System.getProperty("os.arch").matches("amd64|x86_64")) throw new IOException("Use an x64 JDK for Windows setup.");

        Files.createDirectories(VENDOR);
        verified("winfsp.msi", "https://github.com/winfsp/winfsp/releases/download/v2.2/winfsp-2.2.26323.msi",
            "36ce01f9eedbbe6842b7fb4bedc79d7d4f71983e8aceb6877b46a07b331c7e19");
        final Path runtime = verified("temurin-26.0.2.1.zip",
            "https://github.com/adoptium/temurin26-binaries/releases/download/jdk-26.0.2.1%2B1/OpenJDK26U-jre_x64_windows_hotspot_26.0.2.1_1.zip",
            "b2abd775b612d718a7b0893c59673a96cf6a46179834efd1752ca17efe554ed1");
        final Path nsis = nsis(work, compiler);
        extract(runtime, work);
        final Path home = work.resolve("jdk-26.0.2.1+1-jre");
        run(home.resolve("bin/java.exe").toString(), "-jar", JAR.toString(), "--self-test");

        final Path icon = ICONS.resolve("icon.ico");
        pack(options, "--type", "app-image", "--dest", work.toString(), "--icon", icon.toString(), "--runtime-image", home.toString());
        final Path image = work.resolve(NAME);
        Files.copy(icon, image.resolve("icon.ico"), StandardCopyOption.REPLACE_EXISTING);
        run(image.resolve(NAME + ".exe").toString(), "--self-test");
        run(nsis.toString(), "/INPUTCHARSET", "UTF8", "/DAPPIMAGE=" + image, "/DAPPVERSION=" + version,
            Path.of("installer/setup.nsi").toAbsolutePath().toString());

        final Path destination = TARGET.resolve(NAME);
        if (Files.notExists(destination)) Files.move(image, destination);
        else {
            try (final Stream<Path> paths = Files.walk(image)) {
                for (final Path file : paths.toList()) {
                    final Path copy = destination.resolve(image.relativize(file));
                    if (Files.isSymbolicLink(copy)) throw new IOException("Unexpected link in build directory: " + copy);
                    if (Files.isDirectory(file)) Files.createDirectories(copy);
                    else Files.copy(file, copy, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
        artifacts.add(TARGET.resolve(NAME + "-Setup-" + version + "-x64.exe"));
        artifacts.add(destination.resolve(NAME + ".exe"));
    }

    private static Path nsis(final Path work, final String compiler) throws Exception {
        if (!compiler.equals("makensis.exe")) return Path.of(compiler).toRealPath();

        final Path installed = Path.of(System.getenv().getOrDefault("ProgramFiles(x86)", "C:\\Program Files (x86)"), "NSIS", compiler);
        if (Files.isRegularFile(installed)) return installed;
        for (final String dir : System.getenv().getOrDefault("PATH", "").split(";")) {
            if (dir.isBlank()) continue;
            final Path path = Path.of(dir.replace("\"", ""), compiler);
            if (path.isAbsolute() && Files.isRegularFile(path)) return path;
        }

        final Path zip = verified("nsis-3.13.zip", "https://downloads.sourceforge.net/project/nsis/NSIS%203/3.13/nsis-3.13.zip",
            "ba63dffc4410ee89193e1cb5a41989991bd77c61068da17e3156d136b7b0b3d8");
        extract(zip, work);
        return work.resolve("nsis-3.13/makensis.exe");
    }

    private static Path verified(final String name, final String url, final String expected) throws Exception {
        final Path file = VENDOR.resolve(name);
        if (Files.exists(file)) {
            if (!sha256(file).equals(expected)) throw new IOException("Checksum mismatch: " + file);
            return file;
        }

        System.out.println("Downloading " + name);
        final Path temporary = Files.createTempFile(VENDOR, name, ".download");
        try (final HttpClient client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build()) {
            final HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(java.time.Duration.ofMinutes(10)).build();
            final HttpResponse<Path> response = client.send(request, HttpResponse.BodyHandlers.ofFile(temporary));
            if (response.statusCode() != 200 || !sha256(temporary).equals(expected))
                throw new IOException("Download verification failed for " + url + ". Place the verified archive at " + file);

            return Files.move(temporary, file);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static String sha256(final Path path) throws Exception {
        final MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (final InputStream input = new DigestInputStream(Files.newInputStream(path), digest)) {
            input.transferTo(java.io.OutputStream.nullOutputStream());
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private static void extract(final Path file, final Path directory) throws IOException {
        try (final ZipInputStream input = new ZipInputStream(Files.newInputStream(file))) {
            ZipEntry entry;
            while ((entry = input.getNextEntry()) != null) {
                final Path destination = directory.resolve(entry.getName()).normalize();
                if (!destination.startsWith(directory)) throw new IOException("Invalid ZIP entry: " + entry.getName());
                if (entry.isDirectory()) Files.createDirectories(destination);
                else {
                    Files.createDirectories(destination.getParent());
                    Files.copy(input, destination);
                }
            }
        }
    }
}
