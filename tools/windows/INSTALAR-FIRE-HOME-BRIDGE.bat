@echo off
chcp 65001 >nul
cd /d "%~dp0"
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0INSTALAR-FIRE-HOME-BRIDGE.ps1"
if errorlevel 1 (
  echo.
  echo Verifique a etapa indicada acima antes de repetir.
  pause
  exit /b 1
)
echo.
pause
