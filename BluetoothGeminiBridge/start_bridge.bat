@echo off
chcp 65001 >nul
cd /d "%~dp0"
title GPT Bluetooth Bridge
echo Installing required Python packages...
py -3 -m pip install --upgrade pyserial certifi
if errorlevel 1 (
  echo.
  echo Package installation failed. Check Python and internet connection.
  pause
  exit /b 1
)
echo.
echo Starting GPT Bluetooth Bridge...
py -3 bridge.py
echo.
pause
