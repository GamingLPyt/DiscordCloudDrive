<img src="src/main/resources/assets/icons/icon-128.png" width="72" alt="">

# DiscordCloudDrive

**English** · [Deutsch](README.de.md) · 0.4.0

Browse files in your file manager or connect with an FTP client. DiscordCloudDrive splits files into encrypted
blocks and keeps a local SQLite index. Try it entirely offline, or connect a Discord bot to a private text channel.

> [!IMPORTANT]
> This is an experimental, single-user project. Start with disposable copies. Keep independent backups of
> your files, profile and password. A Discord channel alone cannot reconstruct the drive.

![Trash view showing example files, folders, original locations and restore actions](docs/trash.png)

## Choose how to run it

| Platform | Desktop drive | Default profile directory |
| --- | --- | --- |
| Windows x64 | Setup includes Java 26 and [WinFsp](https://winfsp.dev/) | `%LOCALAPPDATA%\DiscordCloudDrive` |
| Linux x64 / ARM64 | Java 26, GTK, libfuse 2, mount helper and access to `/dev/fuse` | `$XDG_DATA_HOME/DiscordCloudDrive` or `~/.local/share/DiscordCloudDrive` |
| macOS Intel / Apple Silicon | Java 26 and [macFUSE](https://macfuse.github.io/) | `~/Library/Application Support/DiscordCloudDrive` |
| Headless | Java 26 and the matching JAR. FTP runs without JavaFX startup or a FUSE mount. | Same as the host OS |

Local drive tests cover Windows x64 and Ubuntu x64 under WSL. The Linux ARM64 and macOS builds still need runtime
testing on those systems. See [FUSE installation notes](https://github.com/SerCeMan/jnr-fuse/blob/master/INSTALLATION.md).
Linux needs `libfuse.so.2`, available in packages such as `libfuse2t64`.

## First run

1. On Windows, exit any running copy before starting the unsigned x64 installer. Launch the app as your regular user.
   On Linux or macOS, use the matching JAR, for example
   `java --enable-native-access=ALL-UNNAMED -jar DiscordCloudDrive-linux-x64.jar`.
2. Select **Drive & bot → Test locally**. Pick a free Windows drive letter or an absolute, empty mount folder
   outside your profile. Choose a long, unique drive password and keep it safe.
3. Enable **Cleanup → Enable trash** before connecting if you want to recover deleted files. It is off by default.
   Choose **Save & connect** and copy a sample file. Wait for the queue to finish, reconnect and compare a downloaded copy.
4. Use **Trash** to search by name or original path. Click **Restore** on a row or select it and press Enter.
   Clearing the search enables **Empty trash**. Emptying the trash permanently removes closed items.
   With automatic expiry enabled, the default retention period is 30 days.

Switch between **DE** and **EN** in the sidebar. The app saves the choice in `language.txt`.
With **Connect automatically**, credentials are protected using Windows DPAPI, macOS Keychain or Linux
Secret Service (`secret-tool` and an unlocked keyring). **Start at sign-in** registers a Windows startup entry,
macOS LaunchAgent or XDG autostart file. Keep the application and Java installation in place.
When tray support is available, closing the window can leave the drive running. Use **Quit** to stop it.

## Connect a Discord bot

Review the [Developer Policy](https://support-dev.discord.com/hc/en-us/articles/8563934450327-Discord-Developer-Policy)
and [Developer Terms](https://support-dev.discord.com/hc/en-us/articles/8562894815383-Discord-Developer-Terms-of-Service)
before enabling remote storage. Confirm your intended use is permitted. Respect upload and API limits.
This independent project has no affiliation with Discord.

1. Create a bot in the [Developer Portal](https://discord.com/developers/applications). Invite it to your private
   server with access to a dedicated text channel. Grant View Channel, Send Messages, Attach Files and Read Message History.
   Keep the bot's messages intact. Disable automatic channel cleanup.
2. Select **Discord bot** and paste the bot token. Use the server and text channel pickers, then confirm the destination.
   Never use a personal user token.
3. Connect and test a small round trip. Each channel has its own profile. Switching channels does not migrate files.
   The bot uses the REST API and may appear offline in Discord.

## Headless FTP and FTPS

The server presents the contents of one drive. It does not expose host paths. Use a separate FTP password.
The following example uses Bash and local storage. Adjust the JAR filename for your platform.

```bash
export DCD_MODE=local DCD_TRASH=true
read -rsp 'Drive password (10+ characters) ' DCD_PASSWORD; echo
read -rsp 'Separate FTP password (12+ characters) ' DCD_FTP_PASSWORD; echo
export DCD_PASSWORD DCD_FTP_PASSWORD
java --enable-native-access=ALL-UNNAMED -jar DiscordCloudDrive-linux-x64.jar --ftp
unset DCD_PASSWORD DCD_FTP_PASSWORD
```

Connect in passive, binary mode to `127.0.0.1:2121` as `drive`. Plain FTP sends credentials and data in cleartext
and is restricted to loopback. A headless start without arguments selects FTP. Missing credentials stop startup.
For unattended operation, supply secrets through the protected environment of your service manager.
Keep secrets out of scripts, shell history, logs and version control.

For remote clients use **implicit FTPS**. Configure a PKCS#12 keystore with a private key and certificate chain,
set the two keystore variables below and bind to the intended interface. Use the same password for key and store.
Verify the certificate on the client and use private data protection (`PROT P`). Restrict the control port and
passive port range to trusted clients. Active mode and anonymous access are disabled. SFTP is a different protocol.

| Authenticated FTP command | Action |
| --- | --- |
| `SITE TRASH` | List up to 50 deleted items with IDs. Follow the returned offset for more. |
| `SITE RESTORE 42` | Restore item 42 to its original location. |
| `SITE RETRY` | Retry failed transfers. |

For a Discord-backed server, supply `DCD_BOT_TOKEN` securely and use `--guilds`, then `--channels GUILD_ID`
to find a channel by name. Set `DCD_MODE=discord` and `DCD_CHANNEL` before starting the server.
Stop the active session before using standalone `--trash`, `--restore ID`, `--retry` or `--mount`.
Allow pending transfers to finish before stopping with Ctrl+C or SIGTERM.

## Configuration

| Environment variable | Purpose or default |
| --- | --- |
| `DCD_HOME` | Parent of the `DiscordCloudDrive` profile directory |
| `DCD_LANGUAGE` | `de` or `en`, overriding the saved selection at startup |
| `DCD_MODE`, `DCD_CHANNEL` | `local` or `discord`, plus the text channel ID for Discord. Defaults to saved settings. |
| `DCD_PASSWORD`, `DCD_BOT_TOKEN` | Drive password and, in Discord mode, bot token for the command line |
| `DCD_TRASH`, `DCD_MOUNT` | Override the trash setting (`true` / `false`) and mount location |
| `DCD_FTP_USER`, `DCD_FTP_PASSWORD` | `drive` and a required separate password |
| `DCD_FTP_BIND`, `DCD_FTP_PORT` | `127.0.0.1` and `2121` |
| `DCD_FTP_PORTS`, `DCD_FTP_EXTERNAL` | Passive ports `42000-42031` and optional advertised NAT address |
| `DCD_FTP_KEYSTORE`, `DCD_FTP_KEYSTORE_PASSWORD` | PKCS#12 path and password. Setting the path enables implicit FTPS. |

## Storage and recovery

- Run one process per profile. Use the same server for all clients and avoid simultaneous edits to a file.
- File blocks use AES-256-GCM and optional Zstandard compression. File names, metadata and pending writes
  in `index.db` and `staging/` can be read locally. Protect the profile with OS permissions and disk encryption.
- A completed copy may still be waiting for background upload. Interrupted transfers can leave partial files.
  Check the queue and verify a round trip before removing a source file.
- Back up the entire profile with the app stopped. Local mode needs the `blocks/` directory.
  An index export alone contains no file contents. Cleanup may invalidate older index backups.
- Keep original files separately. There is no multi-host sync, file version history or repair of missing blocks.

## Build and test

Use JDK 26 and Maven 3.9.11. Run **`mvn clean package`** or reload Maven in IntelliJ and select
**Maven → Lifecycle → package** with the Maven runner set to JDK 26. Maven runs the tests, builds the
standalone JAR and packages the application for the host OS. The launcher runs a self-test before packaging.

| Build host | Installer in `target/` | Build tools |
| --- | --- | --- |
| Windows x64 | `DiscordCloudDrive-Setup-0.4.0-x64.exe` | NSIS 3.13, downloaded if needed |
| Debian / Ubuntu | `discordclouddrive_0.4.0_amd64.deb` or `_arm64.deb` | `dpkg-deb` with `--root-owner-group` |
| RPM Linux without `dpkg-deb` | `DiscordCloudDrive-0.4.0-x64.rpm` or `-arm64.rpm` | `rpmbuild` |
| macOS | `DiscordCloudDrive-0.4.0-x64.pkg` or `-arm64.pkg` | `iconutil`, `pkgbuild`, `productbuild` |

Packages include a Java runtime. Install the FUSE driver separately on Linux and macOS for desktop mounts.
After installing the Debian package, run `discordclouddrive --ftp` with the environment described above.
Installers are unsigned. Check `target/SHA256SUMS.txt` for hashes.

```sh
mvn clean package
mvn clean package "-Dinstaller.skip=true"    # JAR only, replaces the previous target directory
java --enable-native-access=ALL-UNNAMED -jar target/DiscordCloudDrive.jar --self-test
```

`verify` and `install` include the package phase. `compile` and `test` stop earlier.

The regular tests use local storage and local test servers. Add `-Dtest.fuse=true` to test native callbacks.
On Windows with WinFsp, also specify a **free** test drive such as `-Dtest.mount=Y` for the shell integration test.

- With PowerShell 7, `./installer/build-portable.ps1` builds four architecture-specific JARs and SHA-256 checksums in `dist/`.
- Windows caches verified installer dependencies under `installer/vendor/`. To use your own NSIS compiler,
  pass `"-Dinstaller.nsis=C:\path\makensis.exe"`. The optional `./installer/build.ps1` wrapper calls Maven.
  Both PowerShell scripts clean `target/`.
- Translation files live in [src/main/resources/i18n](src/main/resources/i18n). See [dependency notices](HINWEISE.txt)
  and the [detailed German guide](README.de.md) for additional information.
