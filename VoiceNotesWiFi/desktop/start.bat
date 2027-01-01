@echo off
chcp 65001 >nul
cd /d "%~dp0"
py -3 voice_notes_pc.py
pause
