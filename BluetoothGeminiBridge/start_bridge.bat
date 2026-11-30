@echo off
chcp 65001 >nul
title Gemini Bluetooth Bridge - Windows 11
cd /d "%~dp0"
py -3 -m pip install --upgrade --user pyserial certifi
if errorlevel 1 (
  echo Could not install dependencies. Check Python installation and internet connection.
  pause
  exit /b 1
)
py -3 bridge.py
pause
