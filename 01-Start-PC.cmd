@echo off
setlocal
cd /d "%~dp0"
title StreamDock - Lokaler PC-Test
where node.exe >nul 2>nul
if errorlevel 1 goto missing
node -e "process.exit(Number(process.versions.node.split('.')[0]) >= 22 ? 0 : 1)"
if errorlevel 1 goto missing
echo Dieses Fenster offen lassen. Beenden mit Strg+C.
echo Im Browser: http://127.0.0.1:8787/
node server\index.cjs --open
pause
exit /b
:missing
echo Bitte Node.js 24 LTS von https://nodejs.org/de/download installieren.
echo Danach dieses Fenster schliessen und erneut starten.
pause
exit /b 1
