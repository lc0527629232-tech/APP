@echo off
chcp 65001 >nul
cd /d "%~dp0"
echo VoiceNotes Wi-Fi + Gemini
echo משתמש ב-Python 3 המותקן במחשב. אין צורך בחבילות חיצוניות.
py -3 --version
if errorlevel 1 echo לא נמצא Python. התקן Python 3.11 ומעלה.
pause
