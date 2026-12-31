@echo off
chcp 65001 >nul
cd /d "%~dp0"
echo מתקין רכיבים לתוכנת ההקלטות...
py -3 -m pip install --user pyserial truststore
if errorlevel 1 echo ההתקנה נכשלה. בדוק חיבור לאינטרנט ו-Python 3.13.
pause
