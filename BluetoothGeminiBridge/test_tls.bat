@echo off
chcp 65001 >nul
title בדיקת חיבור מאובטח ל-Gemini
echo ==========================================
echo בדיקת SSL של Python מול שרתי Google
echo ==========================================
py -3 -c "import sys,ssl,certifi,urllib.request,urllib.error; print('Python:',sys.version); print('Certifi:',certifi.where()); c=ssl.create_default_context(cafile=certifi.where()); u='https://generativelanguage.googleapis.com'; exec(\"try: r=urllib.request.urlopen(u,context=c,timeout=20); print('תוצאת HTTPS:',r.status); r.close()\\nexcept urllib.error.HTTPError as e: print('SSL תקין; השרת החזיר HTTP',e.code)\\nexcept Exception as e: print('SSL נכשל:',repr(e))\")"
echo.
echo אם כתוב SSL תקין - שלחו לי צילום מסך ונמשיך לבדוק את הגישור.
echo אם כתוב SSL נכשל - שלחו לי את השגיאה המלאה.
pause
