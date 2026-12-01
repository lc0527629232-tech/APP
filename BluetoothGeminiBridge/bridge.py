# -*- coding: utf-8 -*-
"""
GPT Bluetooth bridge for Android 4 and Windows 10/11.

Protocol:
- Phone -> PC: one UTF-8 question per line, Base64 encoded.
- PC -> Phone: one UTF-8 answer per line, Base64 encoded.

The OpenAI API key is requested at runtime (hidden input) and is never saved.
TLS certificate verification is enabled.
"""

import base64
import getpass
import json
import os
import ssl
import sys
import time
import urllib.error
import urllib.request

try:
    import serial
except ImportError:
    print("חסרה ספריית pyserial.")
    print("התקן באמצעות: py -3 -m pip install --upgrade pyserial certifi")
    input("לחץ Enter לסגירה...")
    raise SystemExit(1)

API_URL = "https://api.openai.com/v1/chat/completions"
DEFAULT_MODEL = "gpt-4o-mini"
BAUD_RATE = 115200
MAX_LINE_BYTES = 1024 * 1024


def make_ssl_context():
    try:
        import certifi
        return ssl.create_default_context(cafile=certifi.where())
    except ImportError:
        return ssl.create_default_context()


def read_api_error(exc):
    try:
        raw = exc.read().decode("utf-8", "replace")
        data = json.loads(raw)
        error = data.get("error", {})
        message = error.get("message") or raw
        code = error.get("code")
        if code:
            message += " (code: %s)" % code
        return message
    except Exception:
        return "לא ניתן לקרוא את פרטי השגיאה מהשרת."


def ask_gpt(question, api_key, model, ssl_context):
    payload = {
        "model": model,
        "messages": [
            {
                "role": "system",
                "content": "ענה בעברית ברורה, אלא אם המשתמש מבקש שפה אחרת."
            },
            {"role": "user", "content": question}
        ],
        "temperature": 0.7,
        "max_tokens": 1200
    }

    request = urllib.request.Request(
        API_URL,
        data=json.dumps(payload, ensure_ascii=False).encode("utf-8"),
        headers={
            "Content-Type": "application/json",
            "Authorization": "Bearer " + api_key,
            "User-Agent": "Android4-GPT-Bluetooth-Bridge/2.0"
        },
        method="POST"
    )

    try:
        with urllib.request.urlopen(
            request, timeout=90, context=ssl_context
        ) as response:
            data = json.loads(response.read().decode("utf-8"))

        choices = data.get("choices") or []
        if not choices:
            return "שגיאה: OpenAI החזיר תשובה ללא choices."
        message = choices[0].get("message") or {}
        answer = message.get("content")

        if isinstance(answer, list):
            answer = "\n".join(
                part.get("text", "")
                for part in answer
                if isinstance(part, dict) and part.get("type") in ("text", "output_text")
            )

        if not answer or not str(answer).strip():
            return "שגיאה: GPT החזיר תשובה ריקה."
        return str(answer).strip()

    except urllib.error.HTTPError as exc:
        detail = read_api_error(exc)
        return "שגיאת OpenAI HTTP %s: %s" % (exc.code, detail[:700])
    except urllib.error.URLError as exc:
        reason = getattr(exc, "reason", exc)
        if isinstance(reason, ssl.SSLCertVerificationError):
            return "שגיאת תעודת אבטחה SSL במחשב: %s" % reason
        return "שגיאת חיבור ל-OpenAI: %s" % reason
    except ssl.SSLCertVerificationError as exc:
        return "שגיאת תעודת אבטחה SSL: %s" % exc
    except Exception as exc:
        return "שגיאה בעיבוד תשובת GPT: %s: %s" % (
            type(exc).__name__, exc
        )


def decode_question(line):
    raw = line.strip()
    if not raw:
        return ""
    try:
        return base64.b64decode(raw, validate=True).decode("utf-8")
    except Exception:
        return raw.decode("utf-8", "replace")


def encode_answer(answer):
    return base64.b64encode(answer.encode("utf-8")) + b"\n"


def main():
    print("=" * 60)
    print("   GPT Bluetooth Bridge 2.0 | Android 4 + Windows")
    print("=" * 60)

    model = os.environ.get("OPENAI_MODEL", DEFAULT_MODEL).strip() or DEFAULT_MODEL
    api_key = os.environ.get("OPENAI_API_KEY", "").strip()
    if not api_key:
        api_key = getpass.getpass("הדבק מפתח OpenAI API (הקלט מוסתר): ").strip()

    if not api_key:
        print("לא הוזן מפתח API.")
        input("לחץ Enter לסגירה...")
        return

    port = input("הכנס COM נכנס של Bluetooth (לדוגמה COM5): ").strip().upper()
    if not port:
        print("לא הוזנה יציאת COM.")
        input("לחץ Enter לסגירה...")
        return

    ssl_context = make_ssl_context()
    print("מודל:", model)
    print("שרת API:", API_URL)
    print("פותח יציאה:", port)

    try:
        connection = serial.Serial(
            port=port,
            baudrate=BAUD_RATE,
            timeout=1,
            write_timeout=30
        )
    except Exception as exc:
        print("לא ניתן לפתוח את %s: %s" % (port, exc))
        print("בחר את Bluetooth Incoming COM ולא את Outgoing COM.")
        input("לחץ Enter לסגירה...")
        return

    print("\nהחיבור ל-Bluetooth נפתח.")
    print("ממתין לשאלות מהטלפון. השאר את החלון פתוח.")
    print("מפתח ה-API נשאר בזיכרון בלבד ואינו נשמר בקובץ.")
    print("לעצירה לחץ Ctrl+C.\n")

    try:
        while True:
            line = connection.readline()
            if not line:
                continue

            if len(line) > MAX_LINE_BYTES:
                answer = "השגיאה: התקבלה הודעה ארוכה מדי מהטלפון."
            else:
                try:
                    question = decode_question(line)
                    if not question.strip():
                        continue
                    print("\nשאלה מהטלפון: %s" % question[:400], flush=True)
                    print("שולח בקשה ל-OpenAI...", flush=True)
                    answer = ask_gpt(question, api_key, model, ssl_context)
                    print("תשובת GPT: %s" % answer[:700].replace("\n", " "), flush=True)
                except Exception as exc:
                    answer = "שגיאת גישור: %s: %s" % (type(exc).__name__, exc)

            try:
                connection.write(encode_answer(answer))
                connection.flush()
                print("התשובה נשלחה דרך Bluetooth.", flush=True)
            except Exception as exc:
                print("כשל בשליחת התשובה לטלפון: %s" % exc, flush=True)
                print("בדוק שהטלפון עדיין מחובר ושיציאת COM נכונה.", flush=True)
                time.sleep(1)

    except KeyboardInterrupt:
        print("\nהגישור נעצר.")
    finally:
        try:
            connection.close()
        except Exception:
            pass


if __name__ == "__main__":
    main()
