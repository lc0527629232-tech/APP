# -*- coding: utf-8 -*-
"""Windows COM-port bridge: Android 4 -> Bluetooth SPP -> Windows -> Gemini."""
import base64
import json
import os
import sys
import urllib.request
import urllib.error
import ssl
import certifi

try:
    import serial
except ImportError:
    print("Missing pyserial. Run: py -m pip install pyserial")
    input("Press Enter to close...")
    raise SystemExit(1)

MODEL = "gemini-2.5-flash"
API_URL = "https://generativelanguage.googleapis.com/v1beta/models/" + MODEL + ":generateContent"

def ask_gemini(question, api_key):
    body = {"contents": [{"parts": [{"text": question}]}]}
    req = urllib.request.Request(API_URL + "?key=" + api_key,
        data=json.dumps(body).encode("utf-8"),
        headers={"Content-Type": "application/json"}, method="POST")
    try:
        ssl_context = ssl.create_default_context(cafile=certifi.where())
        with urllib.request.urlopen(req, timeout=90, context=ssl_context) as response:
            result = json.loads(response.read().decode("utf-8"))
        return result["candidates"][0]["content"]["parts"][0].get("text", "Gemini returned an empty response.")
    except urllib.error.HTTPError as e:
        return "Gemini HTTP error " + str(e.code) + ": " + e.read().decode("utf-8", "replace")[:1000]
    except Exception as e:
        return "Gemini connection error: " + str(e)

def main():
    print("=== Gemini Bluetooth Bridge for Windows 11 ===")
    print("First create an INCOMING Bluetooth COM port in Windows.")
    port = input("Enter incoming COM port (example COM5): ").strip().upper()
    if not port:
        print("No COM port entered."); input("Enter to close..."); return
    key = os.environ.get("GEMINI_API_KEY", "").strip()
    if not key:
        key = input("Paste Gemini API key (stored only for this run): ").strip()
    if not key:
        print("No API key entered."); input("Enter to close..."); return
    try:
        ser = serial.Serial(port, 115200, timeout=None, write_timeout=30)
    except Exception as e:
        print("Cannot open", port, ":", e)
        print("Check Windows Bluetooth Incoming COM port and close other programs using it.")
        input("Enter to close..."); return
    print("Listening on", port, "- keep this window open.")
    print("Pair the phone with this PC, open the app and connect.")
    try:
        while True:
            raw = ser.readline()
            if not raw:
                continue
            try:
                question = base64.b64decode(raw.strip()).decode("utf-8")
                print("\nQuestion:", question[:180])
                answer = ask_gemini(question, key)
            except Exception as e:
                answer = "Bridge error: " + str(e)
            payload = base64.b64encode(answer.encode("utf-8")) + b"\n"
            ser.write(payload)
            ser.flush()
            print("Answer sent to phone.")
    except KeyboardInterrupt:
        print("\nStopping...")
    finally:
        ser.close()

if __name__ == "__main__":
    main()
