@echo off
chcp 65001 >nul
title Gemini Bridge - TLS diagnostic
echo Checking Python packages...
py -3 -m pip install --upgrade --user certifi pyserial
if errorlevel 1 (
  echo Package installation failed.
  pause
  exit /b 1
)
echo.
py -3 check_tls.py
echo.
pause
