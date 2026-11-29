# -*- coding: utf-8 -*-
"""Bluetooth RFCOMM bridge: Android 4 phone -> Windows PC -> Gemini -> phone."""
import base64
import json
import os
import struct
import sys
import urllib.request
import urllib.error

try:
    import bluetooth
except ImportError:
    print("Bluetooth library missing. Run: py -m pip install pybluez2")
    input("Press Enter to close...")
    raise SystemExit(1)

SERVICE_UUID = "7f2d8b10-6d5a-4c6b-9a21-3b8e4d5f6012"
SERVICE_NAME = "Gemini Bluetooth Bridge"
MODEL = "gemini-2.5-flash"
API_URL = "https://generativelanguage.googleapis.com/v1beta/models/" + MODEL + ":generateContent"

def ask_gemini(question, api_key):
    body = {"contents": [{"parts": [{"text": question}]}]}
    data = json.dumps(body).encode("utf-8")
    req = urllib.request.Request(API_URL + "?key=" + api_key, data=data,
        headers={"Content-Type": "application/json"}, method="POST")
    try:
        with urllib.request.urlopen(req, timeout=90) as response:
            result = json.loads(response.read().decode("utf-8"))
        return result["candidates"][0]["content"]["parts"][0].get("text", "Gemini returned an empty response.")
    except urllib.error.HTTPError as e:
        detail = e.read().decode("utf-8", "replace")
        return "Gemini HTTP error " + str(e.code) + ": " + detail[:1200]
    except Exception as e:
        return "Gemini connection error: " + str(e)

def recv_line(sock):
    data = bytearray()
    while True:
        chunk = sock.recv(1)
        if not chunk:
            return None
        if chunk == b"\n":
            return bytes(data).decode("ascii", "replace").strip()
        if chunk != b"\r":
            data.extend(chunk)
        if len(data) > 200000:
            raise ValueError("Message too long")

def send_line(sock, text):
    encoded = base64.b64encode(text.encode("utf-8")) + b"\n"
    sock.sendall(encoded)

def main():
    api_key = os.environ.get("GEMINI_API_KEY", "").strip()
    if not api_key:
        api_key = input("Paste your Gemini API key (it stays on this PC): ").strip()
    if not api_key:
        print("No API key supplied.")
        input("Press Enter to close...")
        return

    server = bluetooth.BluetoothSocket(bluetooth.RFCOMM)
    server.bind(("", bluetooth.PORT_ANY))
    server.listen(1)
    port = server.getsockname()[1]
    bluetooth.advertise_service(server, SERVICE_NAME, service_id=SERVICE_UUID,
        service_classes=[SERVICE_UUID, bluetooth.SERIAL_PORT_CLASS],
        profiles=[bluetooth.SERIAL_PORT_PROFILE])
    print("\nBridge is running. Pair your phone with this PC in Windows Bluetooth settings.")
    print("RFCOMM channel:", port)
    print("Open the Android app and choose this PC. Keep this window open.")
    print("Waiting for phone connection... (Ctrl+C to stop)")
    try:
        while True:
            client, address = server.accept()
            print("\nPhone connected:", address)
            try:
                while True:
                    line = recv_line(client)
                    if line is None:
                        break
                    try:
                        question = base64.b64decode(line).decode("utf-8")
                        print("Question:", question[:160].replace("\n", " "))
                        answer = ask_gemini(question, api_key)
                    except Exception as e:
                        answer = "Bridge error: " + str(e)
                    send_line(client, answer)
                    print("Answer sent.")
            except Exception as e:
                print("Phone connection ended:", e)
            finally:
                try: client.close()
                except Exception: pass
            print("Waiting for phone connection...")
    except KeyboardInterrupt:
        print("\nStopping bridge...")
    finally:
        try: server.close()
        except Exception: pass

if __name__ == "__main__":
    main()
