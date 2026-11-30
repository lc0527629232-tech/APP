# -*- coding: utf-8 -*-
"""Diagnose HTTPS/TLS certificate validation for the Gemini Bluetooth bridge."""
import sys
import ssl
import certifi
import urllib.request
import urllib.error

print("Python:", sys.executable)
print("Certifi CA bundle:", certifi.where())
print("Testing TLS with certificate verification ENABLED...")
context = ssl.create_default_context(cafile=certifi.where())
try:
    with urllib.request.urlopen(
        "https://generativelanguage.googleapis.com",
        timeout=20,
        context=context
    ) as response:
        print("TLS OK. HTTP status:", response.status)
except urllib.error.HTTPError as exc:
    # An HTTP response (even 404/403) means the TLS handshake succeeded.
    print("TLS OK. Server returned HTTP:", exc.code)
except Exception as exc:
    print("TLS FAILED:", type(exc).__name__, repr(exc))
    print("")
    print("Do not disable certificate verification.")
    print("Check Windows date/time, antivirus HTTPS scanning, proxy, and network filtering.")
    sys.exit(1)
