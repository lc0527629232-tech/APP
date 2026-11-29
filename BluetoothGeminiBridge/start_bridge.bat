@echo off
chcp 65001 >nul
title Gemini Bluetooth Bridge
py -3.10 -m pip install --user pybluez2
if errorlevel 1 (
  echo.
  echo Could not install pybluez2. Install Python 3.10 64-bit and try again.
  pause
  exit /b 1
)
py -3.10 bridge.py
pause
