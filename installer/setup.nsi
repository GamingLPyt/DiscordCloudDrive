Unicode True
!include "MUI2.nsh"
!include "x64.nsh"
!include "LogicLib.nsh"
Name "DiscordCloudDrive ${APPVERSION}"
OutFile "..\target\DiscordCloudDrive-Setup-${APPVERSION}-x64.exe"
InstallDir "$PROGRAMFILES64\DiscordCloudDrive"
RequestExecutionLevel admin
SetCompressor lzma
SetCompressorDictSize 16
ShowInstDetails show
VIProductVersion "${APPVERSION}.0"
VIAddVersionKey "ProductName" "DiscordCloudDrive"
VIAddVersionKey "FileDescription" "DiscordCloudDrive Setup (x64)"
VIAddVersionKey "FileVersion" "${APPVERSION}"
VIAddVersionKey "LegalCopyright" "DiscordCloudDrive project"
!define REGKEY "Software\Microsoft\Windows\CurrentVersion\Uninstall\DiscordCloudDrive"
!define MUI_ICON "..\src\main\resources\assets\icons\icon.ico"
!define MUI_UNICON "..\src\main\resources\assets\icons\icon.ico"
!define MUI_WELCOMEPAGE_TITLE "$(Title)"
!define MUI_WELCOMEPAGE_TEXT "$(Welcome)"
!insertmacro MUI_PAGE_WELCOME
!insertmacro MUI_PAGE_INSTFILES
!define MUI_FINISHPAGE_TEXT "$(Finish)"
!insertmacro MUI_PAGE_FINISH
!insertmacro MUI_UNPAGE_CONFIRM
!insertmacro MUI_UNPAGE_INSTFILES
!insertmacro MUI_LANGUAGE "English"
!insertmacro MUI_LANGUAGE "German"

LangString Title ${LANG_GERMAN} "DiscordCloudDrive für Windows"
LangString Title ${LANG_ENGLISH} "DiscordCloudDrive for Windows"
LangString Welcome ${LANG_GERMAN} "Dieses Setup installiert DiscordCloudDrive mit Java 26 und bei Bedarf den Dateisystemtreiber WinFsp.$\r$\n$\r$\nSchließe vor der Installation eine bereits laufende Version. Teste das Laufwerk zuerst im lokalen Modus mit Dateikopien.$\r$\n$\r$\nDu brauchst weder ein eigenes JDK noch einen Discord-Token für den lokalen Test."
LangString Welcome ${LANG_ENGLISH} "Install DiscordCloudDrive with Java 26 and WinFsp if needed.$\r$\n$\r$\nClose any running version first. Try local mode with copies of your files. No Discord token or separate JDK is required for the local test."
LangString Finish ${LANG_GERMAN} "Starte DiscordCloudDrive über das Startmenü als normaler Benutzer. Wähle einen Server und Textkanal oder teste das Laufwerk lokal. Richte die automatische Verbindung in den Einstellungen ein."
LangString Finish ${LANG_ENGLISH} "Open DiscordCloudDrive from the Start menu as a regular user. Choose a server and text channel or try the local drive. You can enable automatic connection in Settings."
LangString NeedsWindows ${LANG_GERMAN} "DiscordCloudDrive benötigt ein 64-Bit-Windows."
LangString NeedsWindows ${LANG_ENGLISH} "DiscordCloudDrive requires 64-bit Windows."
LangString ProfileError ${LANG_GERMAN} "Der lokale Profilordner konnte nicht angelegt werden."
LangString ProfileError ${LANG_ENGLISH} "Unable to create the local profile folder."
LangString Installing ${LANG_GERMAN} "Installiere WinFsp …"
LangString Installing ${LANG_ENGLISH} "Installing WinFsp ..."
LangString DriverError ${LANG_GERMAN} "WinFsp konnte nicht installiert werden (Code $1)."
LangString DriverError ${LANG_ENGLISH} "WinFsp installation failed (code $1)."
LangString un.Keep ${LANG_GERMAN} "Benutzerdaten und der gemeinsam genutzte WinFsp-Treiber bleiben erhalten."
LangString un.Keep ${LANG_ENGLISH} "The user profile and shared WinFsp driver will be kept."

Function .onInit
  ${IfNot} ${RunningX64}
    MessageBox MB_ICONSTOP "$(NeedsWindows)"
    Abort
  ${EndIf}
FunctionEnd

Section "DiscordCloudDrive"
  SetShellVarContext current
  ClearErrors
  CreateDirectory "$LOCALAPPDATA\DiscordCloudDrive"
  ${If} ${Errors}
    MessageBox MB_ICONSTOP "$(ProfileError)"
    Abort
  ${EndIf}
  SetShellVarContext all
  SetRegView 32
  ReadRegStr $0 HKLM "SOFTWARE\WinFsp" "InstallDir"
  StrCmp $0 "" checkdefault
  IfFileExists "$0\bin\winfsp-x64.dll" installed
  checkdefault:
  IfFileExists "$PROGRAMFILES32\WinFsp\bin\winfsp-x64.dll" installed
  InitPluginsDir
  SetOutPath "$PLUGINSDIR"
  File "vendor\winfsp.msi"
  DetailPrint "$(Installing)"
  ClearErrors
  ExecWait '"$SYSDIR\msiexec.exe" /i "$PLUGINSDIR\winfsp.msi" /passive /norestart' $1
  IfErrors failed
  StrCmp $1 0 installed
  StrCmp $1 3010 reboot
  failed:
    MessageBox MB_ICONSTOP "$(DriverError)"
    SetErrorLevel 1
    Abort
  reboot:
    SetRebootFlag true
  installed:
  SetRegView 64
  SetOutPath "$INSTDIR"
  File /r "${APPIMAGE}\*.*"
  Delete "$INSTDIR\DiscordCloudDrive.jar"
  ReadRegStr $0 HKCU "Software\Microsoft\Windows\CurrentVersion\Run" "DiscordCloudDrive"
  StrCmp $0 '$\"$INSTDIR\runtime\bin\javaw.exe$\" -Xmx1536m -jar $\"$INSTDIR\DiscordCloudDrive.jar$\" --background' 0 +2
  WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Run" "DiscordCloudDrive" '$\"$INSTDIR\DiscordCloudDrive.exe$\" --background'
  File "..\README.md"
  File "..\README.de.md"
  File "..\HINWEISE.txt"
  File "..\Windows-Test.ps1"
  WriteUninstaller "$INSTDIR\Uninstall.exe"
  CreateShortcut "$SMPROGRAMS\DiscordCloudDrive.lnk" "$INSTDIR\DiscordCloudDrive.exe" "" "$INSTDIR\DiscordCloudDrive.exe" 0
  CreateShortcut "$DESKTOP\DiscordCloudDrive.lnk" "$INSTDIR\DiscordCloudDrive.exe" "" "$INSTDIR\DiscordCloudDrive.exe" 0
  WriteRegStr HKLM "${REGKEY}" "DisplayIcon" "$INSTDIR\DiscordCloudDrive.exe,0"
  WriteRegStr HKLM "${REGKEY}" "DisplayName" "DiscordCloudDrive"
  WriteRegStr HKLM "${REGKEY}" "DisplayVersion" "${APPVERSION}"
  WriteRegStr HKLM "${REGKEY}" "InstallLocation" "$INSTDIR"
  WriteRegStr HKLM "${REGKEY}" "UninstallString" '"$INSTDIR\Uninstall.exe"'
  WriteRegDWORD HKLM "${REGKEY}" "NoModify" 1
  WriteRegDWORD HKLM "${REGKEY}" "NoRepair" 1
SectionEnd

Section "Uninstall"
  SetShellVarContext all
  SetRegView 64
  Delete "$SMPROGRAMS\DiscordCloudDrive.lnk"
  Delete "$DESKTOP\DiscordCloudDrive.lnk"
  Delete "$INSTDIR\DiscordCloudDrive.jar"
  Delete "$INSTDIR\README.md"
  Delete "$INSTDIR\README.de.md"
  Delete "$INSTDIR\HINWEISE.txt"
  Delete "$INSTDIR\Windows-Test.ps1"
  Delete "$INSTDIR\Uninstall.exe"
  Delete "$INSTDIR\DiscordCloudDrive.exe"
  Delete "$INSTDIR\icon.ico"
  Delete "$INSTDIR\app\DiscordCloudDrive.jar"
  Delete "$INSTDIR\app\DiscordCloudDrive.cfg"
  Delete "$INSTDIR\app\.jpackage.xml"
  RMDir "$INSTDIR\app"
  SetShellVarContext current
  ReadRegStr $0 HKCU "Software\DiscordCloudDrive" "DriveIcon"
  StrLen $1 $0
  StrCmp $1 1 0 doneIcon
  StrCpy $2 "Software\Classes\Applications\Explorer.exe\Drives\$0\DefaultIcon"
  ReadRegStr $1 HKCU "$2" ""
  StrCmp $1 "$LOCALAPPDATA\DiscordCloudDrive\drive.ico" 0 doneIcon
  DeleteRegValue HKCU "$2" ""
  DeleteRegKey /ifempty HKCU "$2"
  DeleteRegKey /ifempty HKCU "Software\Classes\Applications\Explorer.exe\Drives\$0"
  doneIcon:
  Delete "$LOCALAPPDATA\DiscordCloudDrive\drive.ico"
  DeleteRegValue HKCU "Software\DiscordCloudDrive" "DriveIcon"
  DeleteRegKey /ifempty HKCU "Software\DiscordCloudDrive"
  RMDir /r "$INSTDIR\runtime"
  RMDir "$INSTDIR"
  ReadRegStr $0 HKCU "Software\Microsoft\Windows\CurrentVersion\Run" "DiscordCloudDrive"
  StrCmp $0 '$\"$INSTDIR\DiscordCloudDrive.exe$\" --background' 0 +2
  DeleteRegValue HKCU "Software\Microsoft\Windows\CurrentVersion\Run" "DiscordCloudDrive"
  DeleteRegKey HKLM "${REGKEY}"
  DetailPrint "$(un.Keep)"
SectionEnd
