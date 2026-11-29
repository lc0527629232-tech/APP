# Gemini Bluetooth Bridge for Windows 11 + Android 4

The phone uses Bluetooth Classic Serial Port Profile (SPP). Windows exposes the paired phone link as an incoming Bluetooth COM port. This avoids needing a custom Bluetooth server library on Windows.

## Requirements
- Windows 11 PC with Bluetooth Classic SPP support/driver
- Android 4.1.2+ phone with Bluetooth
- Python 3 installed on Windows
- Gemini API key; the PC needs internet

## Windows 11 setup
1. Pair the phone and PC using Settings > Bluetooth & devices > Add device > Bluetooth. Keep the devices paired.
2. Open Control Panel > Hardware and Sound > Devices and Printers.
3. Open Bluetooth settings / More Bluetooth settings, then the COM Ports tab.
4. Choose Add > Incoming (device initiates the connection). Windows should create an incoming COM port, e.g. COM5. Record the port number.
5. Open this folder and double-click start_bridge.bat.
6. Enter the incoming COM port (for example COM5) and paste the Gemini API key. The key is used only during this run.
7. Keep the bridge window open. Open the Android app, tap "חיבור למחשב", select the paired PC and send a question.

If the COM Ports tab or Incoming option is missing, the PC Bluetooth driver may not support Bluetooth SPP server mode. Install the PC manufacturer's Bluetooth driver or use a USB Bluetooth adapter that supports SPP.

## Security
The Gemini API key is entered on the PC and is not stored in the Android app. The PC must remain online and awake.
