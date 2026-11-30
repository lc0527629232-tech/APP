# -*- coding: utf-8 -*-
"""
OpenAI GPT Bluetooth bridge.
Android 4 app <-> Bluetooth SPP COM port <-> Windows PC <-> OpenAI Responses API.
The phone sends one UTF-8 question per line, Base64 encoded.
The PC returns one UTF-8 answer per line, Base64 encoded.
"""
import base64
import json
import os
import ssl
import urllib.request
import urllib.error

try:
    import serial
    import certifi
except ImportError as exc:
    print("Missing package:", exc)
    print("Run: py -3 -m pip install --upgrade pyserial certifi")
    input("Press Enter to close...")
    raise SystemExit(1)

MODEL = os.environ.get("OPENAI_MODEL", "gpt-4.1-mini").strip()
API_URL = "https://api.openai.com/v1/responses"
SSL_CONTEXT = ssl.create_default_context(cafile=certifi.where())

def ask_gpt(question, api_key):
    body = {
        "model": MODEL,
        "input": question,
        "max_output_tokens": 1200
    }
    request = urllib.request.Request(
        API_URL,
        data=json.dumps(body, ensure_ascii=False).encode("utf-8"),
        headers={
            "Content-Type": "application/json",
            "Authorization": "Bearer " + api_key
        },
        method="POST"
    )
    try:
        with urllib.request.urlopen(request, timeout=120, context=SSL_CONTEXT) as response:
            result = json.loads(response.read().decode("utf-8"))

        # The Responses API may return a convenient output_text field,
        # or text blocks nested under output[].content[].
        answer = result.get("output_text", "")
        if not answer:
            chunks = []
            for item in result.get("output", []):
                for part in item.get("content", []):
                    if part.get("type") == "output_text" and part.get("text"):
                        chunks.append(part["text"])
            answer = "\n".join(chunks)
        if not answer:
            return "GPT לא החזיר תשובה. בדוק את פרטי הבקשה ואת המודל."
        return answer.strip()

    except urllib.error.HTTPError as exc:
        try:
            details = exc.read().decode("utf-8", "replace")
            data = json.loads(details)
            message = data.get("error", {}).get("message", details)
        except Exception:
            message = "לא ניתן לקרוא את פרטי השגיאה."
        return "שגיאת OpenAI HTTP " + str(exc.code) + ": " + str(message)[:700]
    except urllib.error.URLError as exc:
        reason = getattr(exc, "reason", exc)
        if isinstance(reason, ssl.SSLCertVerificationError):
            return "שגיאת תעודת אבטחה SSL במחשב: " + str(reason)
        return "שגיאת חיבור ל-OpenAI: " + str(reason)
    except ssl.SSLCertVerificationError as exc:
        return "שגיאת תעודת אבטחה SSL: " + str(exc)
    except Exception as exc:
        return "שגיאה בתקשורת עם GPT: " + repr(exc)

def main():
    print("=" * 54)
    print("  GPT Bluetooth Bridge | Android 4 + Windows")
    print("=" * 54)
    print("Model:", MODEL)
    print("TLS certificate bundle:", certifi.where())
    print("Create/use the Windows Bluetooth INCOMING COM port.")
    port = input("Incoming COM port (for example COM5): ").strip().upper()
    if not port:
        print("No COM port entered.")
        input("Press Enter to close...")
        return

    api_key = os.environ.get("OPENAI_API_KEY", "").strip()
    if not api_key:
        api_key = input("Paste your OpenAI API key (not saved): ").strip()
    if not api_key:
        print("No OpenAI API key entered.")
        input("Press Enter to close...")
        return

    try:
        # Keep the same SPP serial settings/protocol used by the Android app.
        connection = serial.Serial(port, 115200, timeout=None, write_timeout=30)
    except Exception as exc:
        print("Cannot open", port, ":", exc)
        print("Check that this is the INCOMING Bluetooth COM port and no other app uses it.")
        input("Press Enter to close...")
        return

    print("Connected to", port)
    print("Waiting for the Android app. Keep this window open.")
    print("OpenAI key is used only in memory and is not written to disk.")
    try:
        while True:
            line = connection.readline()
            if not line:
                continue
            try:
                question = base64.b64decode(line.strip(), validate=True).decode("utf-8")
                if not question.strip():
                    continue
                print("\nQuestion:", question[:250])
                answer = ask_gpt(question, api_key)
                print("GPT:", answer[:500].replace("\n", " "))
            except Exception as exc:
                answer = "שגיאת גישור: " + str(exc)

            # Preserve the exact Base64 line protocol expected by the phone.
            payload = base64.b64encode(answer.encode("utf-8")) + b"\n"
            connection.write(payload)
            connection.flush()
            print("Answer sent to phone.")
    except KeyboardInterrupt:
        print("\nStopping bridge...")
    finally:
        connection.close()

if __name__ == "__main__":
    main()
