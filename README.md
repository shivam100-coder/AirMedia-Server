# AirMedia Server

Turn your Android smartphone into a private, wireless personal media server and stream videos, photos, and music directly to your laptop browser over local Wi-Fi — **no cables, no cloud uploads, no full-file downloads before playback**.

## Components

- **Android Server App (`app/`)**: Kotlin + Jetpack Compose + Material 3 dark obsidian UI, foreground service with persistent notification and Stop action, bounded partial `WakeLock`, Android `MediaStore` discovery, offline QR code generation (ZXing), cryptographic QR token + 6-digit PIN pairing, and a custom embedded HTTP/1.1 streaming server with full `Range` / `206 Partial Content` seeking support.
- **Laptop Web Player (`Web/` and `app/src/main/assets/web/`)**: Responsive HTML5 / CSS3 / Vanilla JS app with dashboard stats, instant debounced search, sorting, pagination, HTML5 video player (speed, PiP, fullscreen, resume playback, keyboard shortcuts), zoomable fullscreen photo lightbox, persistent bottom music player (queue, shuffle, repeat, album artwork), favorites, and recently played history.
- **Documentation (`Documentation/`)**: Installation, Android build, GitHub Pages hosting, API reference, security model, and troubleshooting guides.

## Quick Start

1. Open **AirMedia Server** on your Android phone.
2. Grant Photos, Videos, Audio (and optional Notification) permissions.
3. Tap **Start Server**.
4. Make sure your laptop is connected to the same Wi-Fi network.
5. Scan the QR code shown on your phone, or open `http://<phone-ip>:8765` in your laptop browser and enter the 6-digit PIN.

## Documentation

- [Installation & Phone–Laptop Guide](Documentation/INSTALLATION.md)
- [Android Studio Build & APK Guide](Documentation/ANDROID-BUILD.md)
- [GitHub Pages Deployment Guide](Documentation/GITHUB-PAGES.md)
- [HTTP API Documentation](Documentation/API-DOCUMENTATION.md)
- [Security & Privacy Model](Documentation/SECURITY.md)
- [Troubleshooting](Documentation/TROUBLESHOOTING.md)

## Security & Network Notes

- Media streams directly over local Wi-Fi without cloud storage or external servers.
- Local HTTP traffic is **unencrypted**; use AirMedia Server only on trusted private Wi-Fi networks and never forward port `8765` to the public internet.
- Session tokens stay strictly in browser memory (never persisted in `localStorage` or committed to GitHub).
- Android 15+ and OEM battery optimizations may limit continuous background operation (up to ~6 hours for `dataSync` foreground services).
