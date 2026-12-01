#!/usr/bin/env python3
"""Local HTTP <-> Bluetooth serial bridge for the Phone Link Chrome extension."""
import argparse
import json
import queue
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

try:
    import serial
except ImportError:
    serial = None

incoming = queue.Queue()
serial_state = {"connected": False, "error": "not started"}
serial_lock = threading.Lock()
serial_port = None

def serial_reader(port_name, baud):
    global serial_port
    if serial is None:
        serial_state["error"] = "Install pyserial: py -m pip install pyserial"
        return
    while True:
        try:
            with serial_lock:
                if serial_port is None or not serial_port.is_open:
                    serial_port = serial.Serial(port_name, baud, timeout=1, write_timeout=2)
                port = serial_port
            serial_state.update(connected=True, error="")
            raw = port.readline()
            if raw:
                try:
                    item = json.loads(raw.decode("utf-8", errors="replace").strip())
                    if isinstance(item, dict):
                        item.setdefault("id", str(time.time_ns()))
                        incoming.put(item)
                except json.JSONDecodeError:
                    incoming.put({"id": str(time.time_ns()), "text": raw.decode("utf-8", errors="replace").strip()})
        except Exception as exc:
            serial_state.update(connected=False, error=str(exc))
            with serial_lock:
                try:
                    if serial_port:
                        serial_port.close()
                except Exception:
                    pass
                serial_port = None
            time.sleep(3)

class Handler(BaseHTTPRequestHandler):
    def _reply(self, code, obj):
        body = json.dumps(obj, ensure_ascii=False).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
        self.send_header("Access-Control-Allow-Headers", "Content-Type")
        self.end_headers()
        self.wfile.write(body)

    def do_OPTIONS(self):
        self._reply(200, {"ok": True})

    def do_GET(self):
        if self.path == "/health":
            self._reply(200, {"ok": True, "serial_connected": serial_state["connected"], "error": serial_state["error"]})
        elif self.path == "/messages":
            items = []
            while not incoming.empty() and len(items) < 50:
                try: items.append(incoming.get_nowait())
                except queue.Empty: break
            self._reply(200, {"messages": items})
        else:
            self._reply(404, {"ok": False, "error": "not found"})

    def do_POST(self):
        if self.path != "/send":
            self._reply(404, {"ok": False, "error": "not found"})
            return
        try:
            length = int(self.headers.get("Content-Length", "0"))
            data = json.loads(self.rfile.read(length).decode("utf-8"))
            text = str(data.get("text", "")).strip()
            if not text:
                self._reply(400, {"ok": False, "error": "empty message"})
                return
            with serial_lock:
                if serial_port is None or not serial_port.is_open:
                    self._reply(503, {"ok": False, "error": "Bluetooth COM port is not connected"})
                    return
                packet = {"type": "browser_message", "text": text}
                serial_port.write((json.dumps(packet, ensure_ascii=False) + "\n").encode("utf-8"))
            self._reply(200, {"ok": True})
        except Exception as exc:
            self._reply(500, {"ok": False, "error": str(exc)})

    def log_message(self, fmt, *args):
        print("[HTTP]", fmt % args)

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--port", required=True, help="Bluetooth incoming COM port, e.g. COM5")
    parser.add_argument("--baud", type=int, default=9600)
    parser.add_argument("--http-port", type=int, default=8765)
    args = parser.parse_args()
    threading.Thread(target=serial_reader, args=(args.port, args.baud), daemon=True).start()
    server = ThreadingHTTPServer(("127.0.0.1", args.http_port), Handler)
    print(f"Phone Link bridge: http://127.0.0.1:{args.http_port}")
    print(f"Bluetooth serial: {args.port} at {args.baud} baud")
    print("Keep this window open. Press Ctrl+C to stop.")
    try: server.serve_forever()
    except KeyboardInterrupt: pass
    finally: server.server_close()

if __name__ == "__main__":
    main()