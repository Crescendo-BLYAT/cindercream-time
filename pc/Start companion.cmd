@echo off
rem Makes records for your phone. The first time, it sets up the composer in music-gen and downloads the models.
set MUSIC=%~dp0..\music-gen
py -3.12 --version >nul 2>&1
if errorlevel 1 (
    echo This needs Python 3.12:  winget install Python.Python.3.12
    pause
    exit /b 1
)
py -3.12 -X utf8 "%MUSIC%\prepare.py"
if not errorlevel 1 "%MUSIC%\venv\Scripts\python.exe" -X utf8 "%~dp0companion.py" "%MUSIC%\src" "%MUSIC%"
pause
