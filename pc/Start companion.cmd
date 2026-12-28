@echo off
rem Makes records for your phone. The model lives in the music-gen folder next to the repository.
set MUSIC=%~dp0..\..\music-gen
"%MUSIC%\venv\Scripts\python.exe" -X utf8 "%~dp0companion.py" "%MUSIC%\src" "%MUSIC%"
pause
