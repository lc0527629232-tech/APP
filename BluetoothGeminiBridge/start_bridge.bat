@echo off
chcp 65001 >nul
title Gemini Bluetooth Bridge - Windows 11
py -3 -m pip install --user pyserial certifi
if errorlevel 1 (
  echo Could not install pyserial. Install Python 3 from python.org and try again.
  pause
  exit /b 1
)
py -3 bridge.py
pause
