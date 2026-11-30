# GPT Bluetooth Bridge for Android 4

This folder replaces the old Gemini connection with **OpenAI GPT**.

## How it works
Android 4 phone -> Bluetooth SPP -> Windows PC -> OpenAI Responses API -> Windows PC -> Bluetooth -> phone.

The Android app continues to use the existing Bluetooth serial protocol, so this branch keeps the Android project and changes the Windows bridge to GPT.

## Requirements
- Windows 10/11 PC with Bluetooth.
- Android phone paired with the PC.
- Python 3 installed on Windows.
- An OpenAI API key with API billing/credits enabled. ChatGPT subscription and API billing are separate.

## First-time setup
1. Download this repository branch as a ZIP and extract it.
2. On Windows, open `BluetoothGeminiBridge`.
3. Double-click `start_bridge.bat`.
4. Enter the Windows Bluetooth **Incoming** COM port (for example, COM5).
5. Paste your OpenAI API key into the black window. It is held in memory for this run and is not saved by this program.
6. Open the Android app, connect to the paired PC, and send a short test question.

## Model
Default: `gpt-4.1-mini`. To select another model available to your API account, set the `OPENAI_MODEL` environment variable before launching the bridge.

## API key
Create an API key in the OpenAI platform dashboard. Do not share it in chat, screenshots, GitHub, or source files. The bridge sends it securely in the HTTPS Authorization header.

## Important
- The PC must have internet access. The Android phone communicates with GPT through the PC over Bluetooth.
- Keep the bridge window open while using the phone.
- Use the Windows **Incoming** Bluetooth COM port, not the outgoing one.
- TLS certificate verification stays enabled.
- API calls may incur charges according to your OpenAI API account.
