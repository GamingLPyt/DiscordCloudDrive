<img src="src/main/resources/assets/icons/icon-128.png" width="72" alt="">

# DiscordCloudDrive

[English](README.md) · **Deutsch** · Version 0.4.0

Verwalte Dateien über ein virtuelles Laufwerk oder per FTP und FTPS. Der Java-Client speichert verschlüsselte
Blöcke lokal oder über einen eigenen Discord-Bot. Der SQLite-Index bleibt auf deinem Computer.

> **Wichtig** · Verwende für den ersten Test Dateikopien. Bewahre die Originale, das Passwort und eine
> vollständige Sicherung des Profils unabhängig auf. Der Discord-Kanal allein reicht zur Wiederherstellung nicht aus.

![Papierkorb mit Beispieldateien und Ordnern](docs/papierkorb.png)

## Plattformen

| System | Laufwerk | Lokaler Profilordner |
| --- | --- | --- |
| Windows x64 | WinFsp, im Setup enthalten | `%LOCALAPPDATA%\DiscordCloudDrive` |
| Linux x64 / ARM64 | FUSE 2 und Zugriff auf `/dev/fuse` | `$XDG_DATA_HOME/DiscordCloudDrive`, sonst `~/.local/share/DiscordCloudDrive` |
| macOS Intel / Apple Silicon | [macFUSE](https://macfuse.github.io/) | `~/Library/Application Support/DiscordCloudDrive` |

Windows x64 und Ubuntu x64 unter WSL wurden mit lokalen Daten getestet. Die macOS- und Linux-ARM64-JARs
sind gebaut, die Laufzeittests auf diesen Geräten stehen aus. Maven erzeugt jeweils ein Installationspaket für das Build-System.

### Linux und macOS

1. Installiere Java 26 für deine Architektur und den passenden [FUSE-Treiber](https://github.com/SerCeMan/jnr-fuse/blob/master/INSTALLATION.md).
   Linux benötigt für die Oberfläche GTK und für das Laufwerk die Bibliothek `libfuse.so.2` (z. B. `libfuse2t64`) sowie den Mount-Helfer.
2. Starte die passende JAR mit `java --enable-native-access=ALL-UNNAMED -jar DiscordCloudDrive-linux-x64.jar`.
   Ersetze den Dateinamen bei Bedarf. Als Einhängeordner wählst du einen leeren, absoluten Pfad außerhalb des Profils.
3. Wähle **Lokal testen**. Über **DE / EN** wechselst du die Sprache. Die Auswahl bleibt in `language.txt` erhalten.
4. Die automatische Anmeldung verwendet unter macOS den Schlüsselbund und unter Linux `secret-tool` mit einem entsperrten
   Secret Service. Der optionale Autostart verwendet einen LaunchAgent bzw. einen XDG-Autostarteintrag. Lass die JAR dafür am selben Ort.

### Betrieb ohne Oberfläche

Der FTP-Server arbeitet direkt mit dem Profil. Java 26 reicht für diesen Modus aus. Dieses Bash-Beispiel startet einen
lokalen Test. Passe den JAR-Namen an und gib zwei verschiedene Passwörter ein.

```bash
export DCD_MODE=local DCD_TRASH=true DCD_LANGUAGE=de
read -rsp 'Laufwerkspasswort (mind. 10 Zeichen) ' DCD_PASSWORD; echo
read -rsp 'FTP-Passwort (mind. 12 Zeichen) ' DCD_FTP_PASSWORD; echo
export DCD_PASSWORD DCD_FTP_PASSWORD
java --enable-native-access=ALL-UNNAMED -jar DiscordCloudDrive-linux-x64.jar --ftp
unset DCD_PASSWORD DCD_FTP_PASSWORD
```

- Verbinde einen passiven FTP-Client mit `127.0.0.1`, Port `2121`, Benutzer `drive`. Ohne Oberfläche startet die Anwendung
  auch ohne Argumente im FTP-Modus. Beende sie nach Abschluss aller Übertragungen mit Strg+C.
- Für andere Rechner ist **implizites FTPS** erforderlich. Setze `DCD_FTP_BIND` auf die gewünschte Schnittstelle,
  `DCD_FTP_KEYSTORE` auf eine PKCS#12-Datei mit privatem Schlüssel und Zertifikatskette und `DCD_FTP_KEYSTORE_PASSWORD`
  auf das zugehörige Passwort. Der Client muss das Zertifikat prüfen und den Datenkanal verschlüsseln.
  Gib Steuerport und passive Ports nur für berechtigte Clients frei. Klartext-FTP bleibt auf Loopback beschränkt.
- Für Discord `DCD_MODE=discord` und `DCD_BOT_TOKEN` sicher setzen. Mit `--guilds` und `--channels SERVER_ID`
  Namen und IDs anzeigen und `DCD_CHANNEL` auf die gewünschte Kanal-ID setzen. Für den Dauerbetrieb die Zugangsdaten
  über die geschützte Umgebung des Dienstes bereitstellen. Keine Zugangsdaten ins Repository schreiben.
- Mit einem angemeldeten Client `SITE TRASH`, `SITE RESTORE ID` und `SITE RETRY` als FTP-Befehle senden.
  Alternativ den Server stoppen und `--trash`, `--restore ID` oder `--retry` verwenden. `--mount` bindet das
  Laufwerk ohne JavaFX ein. Nur ein Prozess pro Profil.
- Die [vollständige Variablenliste](README.md#configuration) beschreibt Ports, Datenordner und Netzwerkoptionen.

## Schnellstart unter Windows

1. Starte das Setup für Windows x64. Es installiert die Anwendung samt JAR und eigener Java-26-Laufzeit unter
   `C:\Program Files\DiscordCloudDrive`. WinFsp wird bei Bedarf installiert. Windows fragt für die Installation nach
   Administratorrechten. Bei einer Neustartaufforderung zuerst neu starten.
2. Starte DiscordCloudDrive über das Startmenü als normaler Benutzer. Falls der Explorer das Laufwerk nicht sieht, prüfe, ob
   beide Prozesse im gleichen Benutzerkontext laufen.
3. Wähle unter **Laufwerk & Bot** zunächst **Lokal testen** und einen freien Buchstaben, beispielsweise **V:**. Vergib ein neues, langes Passwort und
   bewahre es getrennt vom PC auf. Bei einem neuen Profil das Passwort nach **Speichern & verbinden** bestätigen.
4. Öffne das Laufwerk und kopiere eine Testdatei hinein. Warte auf **Ausstehend 0** und **Fehler 0**. Schließe die Datei
   und trenne das Laufwerk. Verbinde es mit demselben Passwort und vergleiche die zurückkopierte Datei mit dem Original.
5. Über **Index sichern** kannst du eine Kopie der Metadaten auf einem anderen Datenträger ablegen. Nach Änderungen
   aktualisieren. Zum Beenden das Menü des Wolkensymbols verwenden.

Das Setup ist unsigniert. Der optionale Shell-Test bindet ein temporäres lokales Profil ein.
Ein Test mit dem eigenen Discord-Kanal ist ein separater Schritt. SmartScreen kann vor unbekannten Herausgebern warnen. Prüfe vor dem Start den
Quellcode und die Prüfsumme. Die Deinstallation über die Windows-Einstellungen lässt das Benutzerprofil und den
gemeinsam verwendbaren WinFsp-Treiber bestehen.

### Test unter Windows

Das optionale Skript schreibt 22 MiB Zufallsdaten und benennt die Datei um. Es wartet, bis du das Laufwerk getrennt und
neu verbunden hast. Danach prüft es SHA-256 und löscht ausschließlich die Testdatei und ihren Testordner. Verwende
zuerst den lokalen Modus. Alte, unreferenzierte Testblöcke lassen sich anschließend über die Oberfläche entfernen.

```powershell
& "$env:ProgramFiles\DiscordCloudDrive\Windows-Test.ps1" -Letter V
```

## Discord einrichten

Für den lokalen Test sind weder ein Konto noch ein Bot nötig. Vor dem Onlinebetrieb die
[Developer Policy](https://support-dev.discord.com/hc/en-us/articles/8563934450327-Discord-Developer-Policy)
und die [Developer Terms](https://support-dev.discord.com/hc/en-us/articles/8562894815383-Discord-Developer-Terms-of-Service)
prüfen. Die Blockaufteilung dient Teilzugriffen, Deduplizierung und Wiederaufnahme. Sie darf nicht zum Umgehen
von Upload- oder API-Grenzen verwendet werden. Die Verwendung von Discord als Dateispeicher ist durch einen
erfolgreichen Test nicht freigegeben. Bei unklarer Zulässigkeit vorab eine Bestätigung von Discord einholen.
Keine zusätzlichen Bots zur Umgehung von Limits verwenden. Unabhängige Kopien aufbewahren.

1. Im [Discord Developer Portal](https://discord.com/developers/applications) eine eigene Anwendung mit Bot anlegen. Den
   Bot über den Installationslink mit dem Scope `bot` auf einen privaten Server einladen. Keine Administratorrechte
   vergeben.
2. Einen eigenen privaten Textkanal anlegen. Der Bot braucht Kanal anzeigen, Nachrichten senden, Dateien anhängen und
   Nachrichtenverlauf anzeigen. Bot-eigene Nachrichten müssen erhalten bleiben. Auto-Löschung und Aufräum-Bots in diesem
   Kanal deaktivieren.
3. Unter **Laufwerk & Bot** den Modus **Discord-Bot** wählen und den reinen Bot-Token einfügen. Kein
   persönliches Benutzer-Token verwenden. Die App lädt die Server des Bots nach einer kurzen Eingabepause.
   **Neu laden** aktualisiert die Liste. Bei nur einem Server wird er direkt ausgewählt.
4. **Server** und **Textkanal** aus den Listen wählen. Bei gleichnamigen Kanälen auf die Kategorie achten.
   Den Versand an den gewünschten Kanal bestätigen. Nach einem Serverwechsel ist eine neue Bestätigung nötig.
   Die App merkt sich die ausgewählten IDs intern. Die Kanalliste allein garantiert keine Schreibrechte.
5. Ein neues Passwort für das Profil vergeben. Beim Verbinden prüft die Anwendung den Kanalzugriff. Erst ein
   erfolgreicher Testupload mit anschließendem Lesen nach erneutem Verbinden bestätigt die nötigen Rechte. Der lokale
   Test und jeder Discord-Kanal haben voneinander getrennte Profile. Es findet keine automatische Migration statt.

## Einmal einrichten und im Hintergrund verwenden

- Unter **Übertragung** lassen sich Blockgröße, Kompression, Cache und Parallelität einstellen.
  **Automatisch verbinden** und bei Bedarf **Bei Anmeldung starten** auswählen. **Speichern & verbinden**
  übernimmt das Profil nach erfolgreicher Verbindung. Bei der Windows-Anmeldung startet die installierte
  EXE dann im Benutzerkonto. Der Autostart ist im IntelliJ-Klassenverzeichnis deaktiviert.
- Unter Windows speichert die App bei aktiver Automatik Passwort und Bot-Token zusammen über
  [Windows DPAPI](https://learn.microsoft.com/windows/win32/api/dpapi/nf-dpapi-cryptprotectdata)
  als geschützten Eintrag in `settings.properties`. Ohne Automatik speichert sie keine Zugangsdaten.
  Programme im gleichen Windows-Konto können DPAPI nutzen. Passwort und Token separat sicher aufbewahren.
  Beim Wechsel des PCs oder Windows-Kontos müssen sie gegebenenfalls neu eingegeben werden.
- Ein erneuter Start öffnet das vorhandene Fenster. Das Schließen des Fensters lässt die App mit
  dem Wolkensymbol im Infobereich laufen, sofern **Hintergrund → Im Infobereich weiterlaufen** aktiv ist. Über das Kontextmenü sind Explorer, Upload-Pause und
  **DiscordCloudDrive beenden** erreichbar. Ohne verfügbaren Infobereich bleibt das Fenster sichtbar.
- Für Änderungen zuerst **Laufwerk trennen**. Das trennt die aktuelle Sitzung. **Hintergrund → Anmeldung löschen**
  entfernt die gespeicherten Zugangsdaten und deaktiviert den Autostart. Bei manueller Neuverbindung kann
  ein leer gelassenes Passwort nur für das zuletzt gespeicherte Profil übernommen werden.
- Bei vorübergehenden Netzfehlern versucht der Hintergrundstart es nach 30 Sekunden erneut. Bereits
  eingebundene Laufwerke nehmen fehlgeschlagene Netzwerk-Uploads nach 60 Sekunden wieder auf.
  Ungültige Anmeldedaten, fehlende Rechte oder ein belegter Laufwerksbuchstabe erfordern eine Korrektur.
  Die Bot-Anbindung verwendet die Discord-REST-API. Ein dauerhaft sichtbarer Online-Status im Discord-Client
  ist dafür nicht erforderlich.

## Daten, Sicherung und Wiederanlauf

- Unter Windows legen das Setup und der erste Programmstart `%LOCALAPPDATA%\DiscordCloudDrive` an. Dort liegen die Einstellungen, das Profil `local` und je Kanal ein Profil
  `discord-<ID>`. Existiert ein Profil nur unter `%LOCALAPPDATA%\CloudDrive`, wird es weiterhin dort
  geöffnet. Sind beide vorhanden, hat DiscordCloudDrive Vorrang. Gleiches gilt beim Laden der Einstellungen.
  Neue Einstellungen werden unter `DiscordCloudDrive\settings.properties` gespeichert. Der Client verschiebt
  keine Daten. Vor dem Wechsel das vollständige Profil bei geschlossener Anwendung sichern. Je Profil darf nur
  eine Instanz laufen.
- **index.db** ist der SQLite-Katalog einschließlich Salt, Passwortprüfung, Dateinamen, Ordnern, Größen, Prüfsummen und
  Nachrichtenreferenzen. Dateinamen und Metadaten stehen dort im Klartext. Direkte Download-URLs verfallen und werden
  aus der jeweiligen Nachricht neu abgerufen.
- **staging** enthält noch nicht bestätigte Änderungen im Klartext. Freier Platz mindestens in Höhe der gleichzeitig
  geschriebenen Dateien ist nötig. Vor dem Ändern eines bestehenden Inhalts wird ggf. die komplette Datei lokal geladen.
  Die Kapazitätsanzeige bezieht sich auf die lokale Platte. Die RAM-Cachegrenze betrifft nur gelesene Blöcke.
- Jeder neue Block wird nach dem Upload erneut abgerufen und geprüft. Ein neuer Dateistand wird erst nach Abschluss im
  Katalog aktiviert. Ein erfolgreicher Explorer-Kopiervorgang bestätigt zunächst die lokale Kopie. Warte vor dem Löschen
  des Originals auf die Synchronisierung und prüfe eine Rückkopie.
- Ein unterbrochener Hintergrundupload wird aus dem Schreibcache neu eingelesen. Bereits bestätigte Blöcke im Index
  werden wiederverwendet. Eine unterbrochene Kopie **vom Explorer in den Schreibcache** kann unvollständig sein. Prüfe
  sie nach einem Absturz am Original. Bei Netzfehlern nach ausgeschöpften Versuchen **Aktivität → Erneut versuchen** wählen.
- **blocks** enthält im lokalen Testprofil die verschlüsselten Nutzdaten. Im Discord-Modus liegen diese in
  Bot-Nachrichten. Die automatische Bereinigung ist standardmäßig aktiv. Ältere Indexsicherungen können
  dadurch unbrauchbar werden. Der optionale Papierkorb ist zunächst ausgeschaltet.
- **Sicherung** bei geschlossenem Programm den gesamten Profilordner auf einen geschützten externen Datenträger
  kopieren. Zusätzlich Originaldateien unabhängig sichern. Ein Indexexport allein enthält keine Nutzdaten. Lokale Daten
  durch Zugriffsrechte und Laufwerksverschlüsselung schützen.
- **Wiederherstellung** bei geschlossenem Programm den bisherigen Profilordner separat sichern. Den vollständigen
  gesicherten Profilordner an derselben Stelle wiederherstellen. Bei einem einzelnen Datenbankexport diesen als
  `index.db` in ein leeres Profil des gleichen Kanals legen. Im lokalen Modus auch die zugehörigen `blocks`
  wiederherstellen. Keine alten Journaldateien mit einem neuen Index mischen. Mit demselben Passwort und bei Discord mit
  Zugriff auf die ursprünglichen Nachrichten verbinden. Ohne Passwort oder Index ist keine Wiederherstellung aus Discord
  vorgesehen.

## Löschen und Wiederherstellen

**Vor einem Update** alle Schreibvorgänge abschließen und die Anwendung über das Tray-Menü beenden.
Sichere die Originaldateien unabhängig vom Index. Das Setup ersetzt Programmdateien. Es lässt Benutzerdaten
und Anmeldedaten bestehen. Beim ersten erfolgreichen Öffnen werden die zusätzlichen Tabellen und Trigger
in einer Transaktion angelegt. Für ein Profil mit Papierkorbeinträgen ab dann mindestens Version 0.3.0 verwenden.

- Unter **Bereinigung** kann der App-Papierkorb vor dem Verbinden aktiviert werden. In diesem Fall gilt auch
  Umschalt + Entf als Verschieben in den App-Papierkorb. Der FUSE-Aufruf enthält keine Information über die
  gedrückten Tasten. Im Shell-Test mit erlaubtem Rückgängigmachen verblieb kein wiederherstellbarer Eintrag im
  virtuellen Laufwerk. Deshalb verlässt sich die App nicht auf einen Windows-Papierkorb.
- Unter **Papierkorb** nach Name oder Pfad suchen und direkt in der Zeile **Wiederherstellen** drücken.
  Bei aktiver Suche ist **Papierkorb leeren** gesperrt. Ein fehlender
  Elternordner im Papierkorb wird mit wiederhergestellt. Beim Wiederherstellen eines Ordners werden dessen
  enthaltene Einträge berücksichtigt. Bei einem Namenskonflikt bleibt die Wiederherstellung aus.
  Gleichnamige neu angelegte Dateien vorher umbenennen. Ungesendete Inhalte bleiben im Schreibcache.
  Bei solchen Einträgen ist der reine Indexexport gesperrt.
- **Papierkorb leeren** entfernt geschlossene Einträge endgültig. Automatisches Leeren ist für die
  Papierkorbfunktion mit zunächst 30 Tagen vorgesehen. Deaktivieren des Papierkorbs entfernt vorhandene
  Einträge nicht. Bei deaktiviertem Papierkorb werden neue Löschungen sofort endgültig. Das Ersetzen einer
  bestehenden Datei und das Überschreiben des Inhalts erzeugen keine historischen Versionen.
- **Automatisch aus Discord löschen** steuert die Blockbereinigung für Discord und lokale Profile. Sie ist
  standardmäßig eingeschaltet. Pro Profil wird zunächst ein Löschauftrag gleichzeitig verarbeitet, mit bis
  zu sechs Wiederholungen und fünf Sekunden Prüfintervall. Die Optionen gelten ab **Speichern & verbinden**.
  Die Warteschlange arbeitet, solange das Profil verbunden und die Synchronisierung aktiv ist.
  **Daten & Sicherung → Alte Blöcke löschen** startet eine zusätzliche manuelle Bereinigung. Sie bezieht auch
  ungenutzte Blöcke aus älteren Versionen ein. Dafür zuerst offene Dateien und Übertragungen abschließen.
- **Aktivität** und **Papierkorb** zeigen aktive, ausstehende und fehlgeschlagene Vorgänge an.
  **Fehler erneut versuchen** stellt fehlgeschlagene Aufträge wieder bereit. Bei fehlenden Rechten erst
  die Ursache korrigieren und neu verbinden. Die gelöschten Blöcke und Byte zählen bestätigte Löschungen
  des Profils einschließlich Komprimierung und Verschlüsselung. Bereits fehlende Nachrichten zählen mit
  null Byte. Die physische Speicherfreigabe auf Discord-Servern ist nicht messbar.

### Wie der Löschvorgang abgesichert ist

[WinFsp Cleanup](https://github.com/winfsp/winfsp/blob/master/src/dll/fuse/fuse_intf.c) kann vor
`release` und `releasedir` eintreffen. Das frühere Verbot, geöffnete Dateien zu entfernen, ließ
Dateien trotz einer Erfolgsmeldung von Windows im Verzeichnis stehen. Der Elternordner blieb belegt.
Nun wird der Name sofort frei. Andere Handles greifen über die bisherige ID weiter zu. Beim letzten
Schließen räumt die Anwendung zurückgestellte Einträge auf. Ein Neustart holt das nach.
Die Wurzel bleibt geschützt. Nur leere Verzeichnisse können per `rmdir` entfernt werden.

Die Tabelle `parts` ist maßgeblich für die Referenzen. Bei Verlust der letzten Referenz erzeugt ein
SQLite-Trigger in derselben Transaktion einen Auftrag in `deletions`. Temporäre Upload-Reservierungen
und aktive Lesezugriffe verhindern eine vorzeitige Löschung. Die Beanspruchung entfernt den alten Verweis
atomar aus der Deduplizierung. Neue Daten gleichen Inhalts erhalten bei Bedarf einen neuen Speicherort.
Laufende Aufträge wechseln nach einem Neustart von `PROCESSING` zu `RETRY_WAITING`.
Temporäre Fehler führen zu exponentiell längeren Pausen. HTTP 429 übernimmt die längere Discord-Wartezeit
aus Header und Antwort. Nach dem Wiederholungslimit oder bei dauerhaftem Fehler bleibt der Auftrag
als `FAILED` erhalten. Die Pausen sind über Neustarts hinweg gespeichert.

Vor dem [Löschen einer Nachricht](https://docs.discord.com/developers/resources/message#delete-message)
prüft der Client die Bot-Identität, den Textkanal, die Nachrichten-ID, genau einen passenden Anhang
und den Inhalt mit Profilschlüssel und Prüfsumme. Das benötigt einen zusätzlichen Download pro Block.
Ein nicht eindeutig zuordenbarer Block bleibt erhalten. Nur die Discord-Antwort 10008 gilt als bereits
entfernte Nachricht. Nach einem Upload wird der neue Verweis noch vor der Rückleseprüfung erfasst.
Bricht die Verbindung zwischen Versand und Empfang der Nachrichten-ID ab, kann eine verwaiste Nachricht
ohne lokale Zuordnung verbleiben. Es gibt keine pauschale Löschung des Kanalverlaufs.

## IntelliJ IDEA und Maven

`pom.xml` als Maven-Projekt öffnen. Für Projekt-SDK, Maven-Runner und `JAVA_HOME` ein JDK 26 verwenden.
Der Compiler erzeugt Java-26-Bytecode. Lombok ist als Annotation Processor konfiguriert. Die vorhandenen
IntelliJ Save Actions können aktiv bleiben. Einstiegspunkt ist `de.discordclouddrive.DiscordCloudDrive`.

```powershell
mvn clean package
java -jar target/DiscordCloudDrive.jar --self-test
java -Xmx1536m -jar target/DiscordCloudDrive.jar
```

Der Selbsttest prüft SQLite, Komprimierung, Verschlüsselung, Prüfsummen, Blockaufteilung und Umbenennen.
Die Windows-Tests prüfen die Anmeldedaten mit Testwerten und die JavaFX-Auswahl mit einem lokalen HTTP-Server.
Die JAR enthält JavaFX für die Build-Plattform. Mit PowerShell 7 baut `./installer/build-portable.ps1` die vier Unix-JARs unter `dist/`. Beim Start über den Klassenpfad kann JavaFX
eine Warnung über das unbenannte Modul ausgeben.
Der normale Testlauf benötigt keinen Bot und keinen Treiber. HTTP-Tests verwenden ausschließlich einen lokalen
Server. Der optionale Callback-Test läuft mit WinFsp oder libfuse2 über `mvn "-Dtest.fuse=true" test`.
Für eine separat entpackte Windows-DLL zusätzlich `"-Djnr-fuse.windows.libpath=C:\Pfad\winfsp-x64.dll"` angeben.
Der zusätzliche Windows-Shell-Test benötigt einen freien Laufwerksbuchstaben und installiertes WinFsp.
Mit `mvn "-Dtest.fuse=true" "-Dtest.mount=Y" clean verify` werden die Callbacks und ein echter Mount
mit einem neu erzeugten lokalen Testprofil geprüft. Der Test bricht ab, falls Y bereits belegt ist.

Ein zusätzlicher Speichertest lässt sich mit
`mvn "-Dtest.heap=64m" "-Dtest=TransferTest#streamsLargeFileWithBoundedMemory" test` ausführen.
Er schreibt und liest 128 MiB blockweise. Der Test legt kein Windows-Laufwerk an. Den vollständigen Ablauf prüft das oben beschriebene Windows-Skript.

### Installer mit Maven bauen

Mit JDK 26 und Maven 3.9.11 im Projektordner **`mvn clean package`** ausführen. In IntelliJ genügt nach dem
Neuladen der Maven-Projekte ein Doppelklick auf **Maven → Lifecycle → package**. Der Maven-Runner muss das
JDK 26 verwenden. Maven führt die Tests aus, baut die JAR mit allen Abhängigkeiten und startet dann
`installer/NativeInstaller.java`. Die Versionsnummer stammt aus der `pom.xml`.

| Build-System | Ausgabe in `target/` | Voraussetzung |
| --- | --- | --- |
| Windows x64 | `DiscordCloudDrive-Setup-0.4.0-x64.exe` | NSIS 3.13 wird bei Bedarf geladen |
| Debian / Ubuntu | `discordclouddrive_0.4.0_amd64.deb` oder `_arm64.deb` | `dpkg-deb` mit `--root-owner-group` |
| RPM-Linux ohne `dpkg-deb` | `DiscordCloudDrive-0.4.0-x64.rpm` oder `-arm64.rpm` | `rpmbuild` |
| macOS | `DiscordCloudDrive-0.4.0-x64.pkg` oder `-arm64.pkg` | `iconutil`, `pkgbuild`, `productbuild` |

Jedes Paket enthält eine Java-Laufzeit. Der Launcher muss vor dem Verpacken den Selbsttest bestehen.
Unter Linux und macOS den FUSE-Treiber für den Laufwerksmodus separat installieren.
Unter Debian startet `discordclouddrive --ftp` nach der Installation den Server mit den oben beschriebenen
Umgebungsvariablen. Die Pakete sind unsigniert. Die Prüfsummen stehen in `target/SHA256SUMS.txt`.

- Für die JAR allein `mvn clean package "-Dinstaller.skip=true"` verwenden. `mvn test` und `mvn compile` erzeugen kein Setup.
- `mvn verify` und `mvn install` durchlaufen ebenfalls die Phase `package`. Ein `clean` löscht den Inhalt von `target/`.
- Windows verwendet WinFsp 2.2.26323 und Temurin 26.0.2.1+1. Fehlende Archive werden nach `installer/vendor/` geladen und per SHA-256 geprüft.
  Maven findet NSIS im Standardordner oder über `PATH`. Alternativ `"-Dinstaller.nsis=C:\Pfad\makensis.exe"` angeben.
  Das bisherige Skript `./installer/build.ps1` bleibt ein optionaler Einstieg mit `-Maven` und `-Nsis`.
  Zum portablen Start unter Windows den kompletten Ordner `target/DiscordCloudDrive` zusammenhalten.
- Für Linux und macOS erzeugt `./installer/build-portable.ps1` weiterhin vier JARs in `dist/` und überspringt die Installer.

### Symbole und Windows-Integration

Die Quelle liegt unter `src/main/resources/assets/icons/icon.svg`. Nach einem Build erzeugt
`java -cp target/DiscordCloudDrive.jar installer/IconBuilder.java` aus dem SVG die zwölf PNG-Größen,
die zehn eingebetteten ICO-Größen, die neun zusätzlichen Tray-Zustände und `installer/icon-preview.png`.
Danach neu bauen, um sie zu verpacken. Die kleinen Größen bis 32 Pixel verwenden eine vereinfachte Front.
`IconManager` setzt die AppUserModelID `GamingLPyt.DiscordCloudDrive`. Die Verknüpfungen verweisen
auf den nativen Launcher. Der Benutzer erhält eine lokale Kopie von `drive.ico`.
Für den verbundenen Buchstaben registriert die App unter
`HKCU\Software\Classes\Applications\Explorer.exe\Drives` ein eigenes DefaultIcon, sofern kein
bestehendes Symbol erkannt wird. Beim Trennen, nach einem Absturz beim nächsten Start sowie bei der
Deinstallation im selben Benutzerkonto wird nur die passende eigene Zuordnung entfernt.
Die Anzeige kann sich durch den Explorer-Symbolcache verzögern.

## Architektur und Kompatibilität

| Package | Verantwortung |
|---|---|
| `bootstrap`, `configuration` | Laufwerkssitzung, Selbsttest, Profilwahl und Einstellungen |
| `ui` | JavaFX-Ansichten, Server- und Kanalauswahl, AWT-Infobereich und Hintergrundaufgaben |
| `filesystem` | WinFsp, libfuse2 oder macFUSE über jnr-fuse, stabile Datei-IDs und FUSE-Fehlercodes |
| `service` | Verzeichnisoperationen, Dateizugriffe und Koordination des Profilzustands |
| `database` | Profilsperre, SQLite-Transaktionen, Einträge und Repositories |
| `storage` | Speicheranbieter, LRU-Lesecache, Schreibcache, Blockzugriff und Deduplizierung |
| `compression`, `encryption` | Zstandard und AES-256-GCM mit zufälliger Nonce |
| `transfer` | Upload- und Löschwarteschlangen, Fortschritt, Fehler und Wiederaufnahme |
| `discord` | REST v10, getrennte CDN-Anfragen ohne Bot-Token und Rate-Limits |

Die bisherigen Tabellen und das Blockformat von 0.1.0 bleiben erhalten. Die Passwortprüfung verwendet
weiterhin den ursprünglichen Wert `CloudDrive v1`, einen 16-Byte-Salt und PBKDF2-HMAC-SHA256 mit 600.000
Iterationen. Jeder Block enthält ein Kompressionsflag, die vier Byte lange Originalgröße, eine 12-Byte-Nonce,
die verschlüsselten Daten und einen 16-Byte-Tag. Die ersten 17 Byte werden als zusätzliche Daten authentifiziert.
Die SHA-256-Prüfsumme bezieht sich auf die Originaldaten. Die Testdaten unter `src/test/resources/v1` wurden
mit dem alten Code und einem reinen Testpasswort erzeugt. Sie enthalten zwei unterschiedlich kodierte Blöcke.

Während eines Uploads speichert eine temporäre SQLite-Tabelle die Reihenfolge der bestätigten Blöcke. Der
dauerhafte Index wird erst nach der letzten Prüfung in einer Transaktion umgeschaltet. Das Profil enthält
weiterhin die bestätigten Blockreferenzen für einen Neustart. Die Übertragung benötigt Arbeitsspeicher
pro aktivem Block und für den konfigurierten Lesecache. Bei knappem RAM die Parallelität reduzieren.
Gleichzeitige Zugriffe auf denselben Hash teilen sich laufende Übertragungen. Uploads und Dashboard-Abfragen
laufen auf virtuellen Threads. Die Oberfläche bleibt während eines Indexexports reaktionsfähig.
Weitere Aktionen sind bis zum Abschluss gesperrt.

## Grenzen

Die Blockgröße ist fest pro Dateiversion, 1 bis 19 MiB, standardmäßig 8 MiB. Es wird kein FastCDC verwendet. Änderungen
der Blockgröße wirken bei neuen Schreibvorgängen. Die Erkennung gleicher Blöcke arbeitet pro Profil. Die Einstellung für
parallele Uploads bezieht sich auf Dateien. Anfragen für Downloads werden bei parallelen Lesezugriffen begrenzt. Bei
HTTP 429 wird die angegebene Wartezeit eingehalten, ohne das reguläre Fehlerbudget zu verbrauchen.
Bei HTTP 401 oder 403 stoppt der Client weitere Anfragen der Sitzung. Nach Korrektur neu verbinden.
Bereits laufende Anfragen können noch abschließen. Längere Wartezeiten können Explorer-Zeitüberschreitungen verursachen.

Version 0.4.0 ist für einen Benutzer und einen Profilserver ausgelegt. Es gibt keine automatische Synchronisierung mehrerer PCs,
keinen Hintergrunddienst nach dem Beenden, keine Explorer-Statussymbole, Versionierung, Bandbreitendrosselung oder
automatische Reparatur fehlender Blöcke. Der Client ist kein vollständiger NTFS-Ersatz. Verwende ihn zunächst für
gewöhnliche Dateikopien. Keine laufenden Datenbanken, Programme oder VM-Images darauf betreiben.

[Discord Developer Policy](https://support-dev.discord.com/hc/en-us/articles/8563934450327-Discord-Developer-Policy) · [API-Limits](https://docs.discord.com/developers/topics/rate-limits) · [Anhänge](https://docs.discord.com/developers/reference) · [WinFsp](https://winfsp.dev/)
