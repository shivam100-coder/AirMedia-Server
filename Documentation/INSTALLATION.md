# Installation & Connection Guide

## 1. Install on Android
1. Export or build the debug APK (see `ANDROID-BUILD.md`).
2. Transfer the APK to your Android phone (Android 7.0 / API 24+; optimized for Android 10–16).
3. Install the APK (allow installing from your file manager/browser if prompted).

## 2. First Launch
1. Open **AirMedia Server**.
2. Tap **Grant Permissions** to allow Android `MediaStore` access for Videos, Photos, and Music.
3. Optionally allow **Notifications** so Android displays the persistent Stop Server notification while running.

## 3. Connect Your Laptop
1. Connect both phone and laptop to the **same private Wi-Fi network** (or use your phone's mobile hotspot).
2. Tap **Start Server** on the phone.
3. Choose either pairing method:
   - **QR Code (recommended):** Scan the QR code on your phone to open the web interface with the pairing token in the URL hash fragment (`#pair=...`). The browser automatically completes pairing and clears the URL bar.
   - **Manual URL + PIN:** Type the URL displayed on the phone (for example `http://192.168.1.100:8765`) into your laptop browser, then enter the 6-digit PIN.

## 4. Background Playback & Locking Screen
AirMedia runs inside an Android foreground service with a bounded partial `WakeLock`. You can lock the screen or switch apps while streaming. If your phone kills the server aggressively, visit **Settings → Background & Battery Optimization** inside the app.
