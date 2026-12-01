@echo off
chcp 65001 >nul
title Phone Link - Bluetooth Bridge
echo מתקין את ספריית Bluetooth למחשב...
py -m pip install --user pyserial
echo.
set /p PORT=הקלד את מספר ה-COM של Bluetooth הנכנס (לדוגמה COM5): 
py "%~dp0PhoneLinkBridge.py" --port %PORT%
pause