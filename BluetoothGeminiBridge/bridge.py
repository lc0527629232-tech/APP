# -*- coding: utf-8 -*-
"""Windows COM-port bridge: Android 4 -> Bluetooth SPP -> Windows -> Gemini."""
import base64
import json
import os
import urllib.request
import urllib.error
import ssl
import certifi

try:
    import serial
except ImportError as e:
    print("Missing dependency:", e)
    print("Run: py -3 -m pip install --user pyserial certifi")
    input("Press Enter to close...")
    raise SystemExit(1)

# Use the current Mozilla CA bundle supplied by certifi.
# TLS certificate verification remains enabled; verification is never disabled.
SSL_CONTEXT = ssl.create_default_context(cafile=certifi.where())

MODEL = "gemini-2.5-flash"
API_URL = "https://generativelanguage.googleapis.com/v1beta/models/" + MODEL + ":generateContent"

def ask_gemini(question, api_key):
    body = {"contents": [{"parts": [{"text": question}]}]}
    req = urllib.request.Request(
        API_URL + "?key=" + api_key,
        data=json.dumps(body).encode("utf-8"),
        headers={"Content-Type": "application/json"},
        method="POST"
    )
    try:
        with urllib.request.urlopen(req, timeout=90, context=SSL_CONTEXT) as response:
            result = json.loads(response.read().decode("utf-8"))
        candidates = result.get("candidates") or []
        if not candidates:
            return "Gemini returned no answer: " + json.dumps(result, ensure_ascii=False)[:900]
        parts = candidates[0].get("content", {}).get("parts", [])
        answer = "\n".join(p.get("text", "") for p in parts if p.get("text"))
        return answer or "Gemini returned an empty response."
    except urllib.error.HTTPError as e:
        details = e.read().decode("utf-8", "replace")[:900]
        return "Gemini HTTP error " + str(e.code) + ": " + details
    except urllib.error.URLError as e:
        reason = getattr(e, "reason", e)
        if isinstance(reason, ssl.SSLCertVerificationError):
            return ("SSL CERTIFICATE ERROR: Windows still cannot verify the certificate. "
                    "Check Windows date/time and whether antivirus, proxy, or network filtering "
                    "is intercepting HTTPS. Details: " + repr(reason))
        return "Gemini URL error: " + repr(reason)
    except ssl.SSLCertVerificationError as e:
        return "SSL CERTIFICATE ERROR: " + repr(e)
    except Exception as e:
        return "Gemini connection error: " + repr(e)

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
    print("TLS CA bundle:", certifi.where())
    print("Testing HTTPS certificate validation...")
    try:
        urllib.request.urlopen("https://generativelanguage.googleapis.com", timeout=20, context=SSL_CONTEXT).close()
    except urllib.error.HTTPError:
        print("HTTPS/TLS test passed (API endpoint responded).")
    except Exception as e:
        print("HTTPS/TLS test FAILED:", repr(e))
        print("If this fails, check Windows date/time, antivirus HTTPS scanning, proxy, or network filtering.")
    else:
        print("HTTPS/TLS test passed.")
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
                print("Gemini result:", answer[:500].replace("\n", " "))
            except Exception as e:
                answer = "Bridge error: " + str(e)
            payload = base64.b64encode(answer.encode("utf-8")) + b"\n"
            ser.write(payload)
            ser.flush()
            print("Response sent to phone.")
    except KeyboardInterrupt:
        print("\nStopping...")
    finally:
        ser.close()

if __name__ == "__main__":
    main()
