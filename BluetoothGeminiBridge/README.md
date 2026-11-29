# Gemini Bluetooth Bridge for Android 4

This project has two parts:
- Android app: sends a question over Bluetooth Classic (RFCOMM).
- Windows PC bridge: receives the question, calls Gemini over the PC's internet connection, and sends the answer back over Bluetooth.

## Requirements
- Android phone with Android 4.1.2/API 16 or newer and Bluetooth Classic.
- Windows 10/11 PC with Bluetooth.
- Internet on the PC.
- Gemini API key.
- Python 3.10 64-bit on Windows.

## First-time setup
1. Install Python 3.10 (64-bit) on the PC and enable "Add Python to PATH".
2. Download this repository branch and open the folder `BluetoothGeminiBridge`.
3. Double-click `start_bridge.bat`. It installs the Bluetooth library and asks for the Gemini API key.
4. Pair the phone with the PC in the Bluetooth settings on both devices.
5. Leave the black bridge window open.
6. Install and open the Android APK. Tap "חיבור למחשב", choose the paired PC, and send a test question.

## Notes
- The API key is entered on the PC and is not stored in the Android app.
- The PC must remain awake, online, and within Bluetooth range.
- This uses Bluetooth Classic RFCOMM, not Bluetooth Low Energy.
- If Windows Firewall asks for permission, allow Python on Private networks.
- Bluetooth driver support for RFCOMM server mode varies by PC. If pairing works but the app cannot connect, the PC's Bluetooth stack/driver may not expose an RFCOMM server.

## Build the Android APK
The GitHub Actions workflow named "Build Android 4 Bluetooth Gemini APK" compiles the app for minSdk 16. Download the artifact from the workflow run after it completes.
