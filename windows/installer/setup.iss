; Built with:  ISCC.exe windows\installer\setup.iss   (after stage.py)
; Installs for the one person who runs it, so no administrator is asked for.
[Setup]
AppId={{7D0E6B52-3C1F-4B8E-9A57-2C3E9C1B7A41}
AppName=Cinder&Cream Time
AppVersion=1.0.3
AppPublisher=Crescendo_BLYAT
DefaultDirName={localappdata}\Programs\CinderCreamTime
DisableProgramGroupPage=yes
PrivilegesRequired=lowest
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
OutputDir=..\build\installer
OutputBaseFilename=CinderCreamTime-Setup-1.0.3
SetupIconFile=..\icon.ico
; Windows shows the version on its own line: the name stays plain
UninstallDisplayName=Cinder&Cream Time
UninstallDisplayIcon={app}\CinderCreamTime.exe
Compression=lzma2/normal
SolidCompression=yes
LZMAUseSeparateProcess=yes
ExtraDiskSpaceRequired=7516192768
WizardStyle=modern

[Tasks]
Name: phones; Description: "Let my phone get songs from this computer (Windows asks once: choose Yes)"; Check: not PhonesLetIn
Name: desktopicon; Description: "Create a desktop shortcut"; Flags: unchecked

[Files]
Source: "..\build\stage\*"; DestDir: "{app}"; Flags: recursesubdirs ignoreversion

; the models are fetched by the app when it first opens; these shortcuts are from before that, and the doubled &
; and the songs that come with the app were renamed after 1.0.3, so the old copies go
[InstallDelete]
Type: files; Name: "{app}\records\*.m4a"
Type: files; Name: "{userprograms}\Get the music models.lnk"
Type: files; Name: "{userprograms}\Cinder&&Cream Time.lnk"
Type: files; Name: "{userdesktop}\Cinder&&Cream Time.lnk"

[Icons]
Name: "{userprograms}\Cinder&Cream Time"; Filename: "{app}\CinderCreamTime.exe"
Name: "{userdesktop}\Cinder&Cream Time"; Filename: "{app}\CinderCreamTime.exe"; Tasks: desktopicon

[Run]
Filename: "{app}\CinderCreamTime.exe"; Description: "Open Cinder&Cream Time"; Flags: postinstall nowait skipifsilent

[UninstallDelete]
Type: filesandordirs; Name: "{app}\python"
Type: filesandordirs; Name: "{app}\ace-step"

; The companion is a Python program that a phone connects to. Without a rule, Windows Firewall asks about "Python" the
; first time, which few people can answer. A rule takes an administrator, so this one step asks for a Yes.
[Code]
const
  Rule = 'Cinder&Cream Time';

function PhonesLetIn: Boolean;
var
  Code: Integer;
begin
  Result := Exec(ExpandConstant('{sys}\netsh.exe'), 'advfirewall firewall show rule name="' + Rule + '"', '', SW_HIDE, ewWaitUntilTerminated, Code) and (Code = 0);
end;

{ One question for both commands. A "no" once given to Windows left a rule that blocks, which would win: it goes first. }
procedure LetPhonesIn;
var
  Code: Integer;
  Netsh, Python: String;
begin
  Netsh := '"' + ExpandConstant('{sys}\netsh.exe') + '" advfirewall firewall ';
  Python := ' program="' + ExpandConstant('{app}\python\python.exe') + '"';
  if not ShellExec('runas', ExpandConstant('{cmd}'),
    '/d /c "' + Netsh + 'delete rule name=all dir=in' + Python + ' & ' +
    Netsh + 'add rule name="' + Rule + '" dir=in action=allow protocol=TCP localport=47821 profile=any remoteip=localsubnet,100.64.0.0/10' + Python + '"',
    '', SW_HIDE, ewWaitUntilTerminated, Code) then
    Log('The firewall was left as it is: ' + SysErrorMessage(Code));
end;

procedure CurStepChanged(CurStep: TSetupStep);
begin
  if (CurStep = ssPostInstall) and WizardIsTaskSelected('phones') and not WizardSilent then LetPhonesIn;
end;

procedure CurUninstallStepChanged(CurUninstallStep: TUninstallStep);
var
  Code: Integer;
begin
  if (CurUninstallStep = usPostUninstall) and not UninstallSilent and PhonesLetIn then
    ShellExec('runas', ExpandConstant('{sys}\netsh.exe'), 'advfirewall firewall delete rule name="' + Rule + '"', '', SW_HIDE, ewWaitUntilTerminated, Code);
end;
