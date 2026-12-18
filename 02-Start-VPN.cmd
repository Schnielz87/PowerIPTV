@echo off
setlocal
cd /d "%~dp0"
title StreamDock - Privater VPN-Test
where node.exe >nul 2>nul
if errorlevel 1 (
  echo Bitte zuerst 01-Start-PC.cmd verwenden.
  pause
  exit /b 1
)
if not exist "%LOCALAPPDATA%\StreamDock\streamdock.dat" (
  echo Bitte zuerst den lokalen Admin mit 01-Start-PC.cmd anlegen.
  pause
  exit /b 1
)
echo Vorher 01-Start-PC beenden. Tailscale auf PC und Handy anmelden.
echo Dieser Start richtet Tailscale Serve per HTTPS auf Port 443 ein.
echo Die Freigabe im privaten Netz bleibt bis zur Abschaltung bestehen.
echo Den Befehl zum Abschalten findest Du in START_HIER.md.
choice /C JN /N /M "Private Freigabe jetzt starten? [J/N] "
if errorlevel 2 exit /b
node server\index.cjs --activate-vpn --open
pause
