@echo off
chcp 65001 >nul
cd /d "%~dp0"
echo ==========================================
echo   VoiceNotes - Wi-Fi + Gemini
echo ==========================================
where py >nul 2>nul
if errorlevel 1 (
  echo לא נמצא Python Launcher.
  echo יש להתקין Python 3 ולהפעיל את האפשרות Python Launcher.
  pause
  exit /b 1
)
py -3 --version
if errorlevel 1 (
  echo לא ניתן להפעיל Python 3.
  pause
  exit /b 1
)
call start.bat
