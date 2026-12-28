@echo off
rem Builds the signed phone APK and the Windows installer into dist\<version>. Publishes nothing.
pwsh -NoProfile -ExecutionPolicy Bypass -File "%~dp0tools\release.ps1" %*
