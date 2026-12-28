; Built with:  ISCC.exe windows\installer\setup.iss   (after stage.py)
; Installs for the one person who runs it, so no administrator is asked for.
[Setup]
AppId={{7D0E6B52-3C1F-4B8E-9A57-2C3E9C1B7A41}
AppName=Cinder&&Cream Time
AppVersion=1.0.0
AppPublisher=Crescendo_BLYAT
DefaultDirName={localappdata}\Programs\CinderCreamTime
DisableProgramGroupPage=yes
PrivilegesRequired=lowest
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
OutputDir=..\build\installer
OutputBaseFilename=CinderCreamTime-Setup-1.0.0
SetupIconFile=..\icon.ico
UninstallDisplayIcon={app}\CinderCreamTime.exe
Compression=lzma2/normal
SolidCompression=yes
LZMAUseSeparateProcess=yes
ExtraDiskSpaceRequired=7516192768
WizardStyle=modern

[Tasks]
Name: desktopicon; Description: "Create a desktop shortcut"; Flags: unchecked

[Files]
Source: "..\build\stage\*"; DestDir: "{app}"; Flags: recursesubdirs ignoreversion

[Icons]
Name: "{userprograms}\Cinder&&Cream Time"; Filename: "{app}\CinderCreamTime.exe"
Name: "{userprograms}\Get the music models"; Filename: "{app}\python\python.exe"; Parameters: "-I -X utf8 ""{app}\setup\download_models.py"""
Name: "{userdesktop}\Cinder&&Cream Time"; Filename: "{app}\CinderCreamTime.exe"; Tasks: desktopicon

[Run]
Filename: "{app}\python\python.exe"; Parameters: "-I -X utf8 ""{app}\setup\download_models.py"""; Description: "Download the music models now (about 6 GB)"; Flags: postinstall nowait
Filename: "{app}\CinderCreamTime.exe"; Description: "Open Cinder&&Cream Time"; Flags: postinstall nowait skipifsilent unchecked

[UninstallDelete]
Type: filesandordirs; Name: "{app}\python"
Type: filesandordirs; Name: "{app}\ace-step"
