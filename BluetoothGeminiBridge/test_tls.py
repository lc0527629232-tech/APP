# -*- coding: utf-8 -*-
import sys
import ssl
import certifi
import urllib.request
import urllib.error

print("Python:", sys.version)
print("Certifi CA bundle:", certifi.where())
context = ssl.create_default_context(cafile=certifi.where())

try:
    response = urllib.request.urlopen(
        "https://generativelanguage.googleapis.com",
        context=context,
        timeout=20,
    )
    print("SSL תקין. HTTP status:", response.status)
    response.close()
except urllib.error.HTTPError as error:
    # An HTTP response, even an error such as 404, proves TLS validation succeeded.
    print("SSL תקין. השרת החזיר HTTP:", error.code)
except Exception as error:
    print("SSL נכשל:", repr(error))

input("\nלחץ Enter לסגירה...")
