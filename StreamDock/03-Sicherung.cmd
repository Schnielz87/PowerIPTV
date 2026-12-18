@echo off
setlocal
cd /d "%~dp0"
title StreamDock - Lokale verschluesselte Sicherung
if not defined STREAMDOCK_DATA set "STREAMDOCK_DATA=%LOCALAPPDATA%\StreamDock"
if not exist "%STREAMDOCK_DATA%\streamdock.dat" (
  echo Zuerst 01-Start-PC.cmd starten und die Verwaltung einrichten.
  pause
  exit /b 1
)
if not exist "%USERPROFILE%\StreamDock-Backups" mkdir "%USERPROFILE%\StreamDock-Backups"
set "ARCHIVE=%USERPROFILE%\StreamDock-Backups\StreamDock-%RANDOM%-%RANDOM%.sdb"
echo Bitte ein eigenes Sicherungspasswort mit mindestens 16 Zeichen verwenden.
echo Das Passwort bleibt bei der Eingabe unsichtbar.
node server\maintenance.cjs backup "%STREAMDOCK_DATA%" "%ARCHIVE%"
if errorlevel 1 (
  echo Sicherung fehlgeschlagen. Die bestehende Datenbank bleibt erhalten.
  pause
  exit /b 1
)
echo Erstellt und geprueft: "%ARCHIVE%"
echo Datei getrennt vom Passwort an einem sicheren Ort aufbewahren.
pause
