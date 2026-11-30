@echo off
chcp 65001 >nul
title בדיקת חיבור מאובטח ל-Gemini
cd /d "%~dp0"
py -3 -m pip install --upgrade --user certifi
py -3 test_tls.py
pause
