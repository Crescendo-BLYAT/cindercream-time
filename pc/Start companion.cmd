@echo off
rem Makes records for your phone. The model lives in the music-gen folder next to the repository.
set MUSIC=%~dp0..\..\music-gen
set PY=%MUSIC%\venv\Scripts\python.exe
if exist "%MUSIC%\venv-rocm\Scripts\python.exe" set PY=%MUSIC%\venv-rocm\Scripts\python.exe
"%PY%" -X utf8 "%~dp0companion.py" "%MUSIC%\src" "%MUSIC%"
pause
