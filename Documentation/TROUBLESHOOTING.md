# Troubleshooting Guide

## Laptop cannot reach `http://<phone-ip>:8765`
- Verify both devices are connected to the **same Wi-Fi network**.
- Check that you are not on **Guest Wi-Fi** or a router with **AP / Client Isolation** enabled.
- Temporarily disable laptop **VPNs** or strict local-network firewalls.
- Confirm your phone's IP address has not changed (AirMedia updates the URL live whenever Wi-Fi reconnects).
- As a quick alternative, turn on your phone's **Wi-Fi Hotspot**, connect the laptop to it, and restart the server.

## Video loads but won't play / shows codec error
- Browsers natively support H.264/MP4, WebM/VP9, and AAC audio. Some `.mkv`, HEVC/H.265, or AC-3 files depend on browser/OS codec support.
- Try Chrome, Edge, or Safari, or convert unsupported recordings to MP4 (H.264 + AAC).

## Server stops when screen is locked
- Open **Settings → Background & Battery Optimization** in AirMedia and allow unrestricted battery usage for the app.
- Note that some Android manufacturers aggressively pause background apps, and Android 15+ may cap continuous `dataSync` foreground services at roughly 6 hours per session.

## GitHub Pages shows a network or mixed-content error
- Because GitHub Pages uses `https://` while the phone uses `http://`, browsers may block local HTTP fetches.
- Open the embedded web interface directly at `http://<phone-ip>:8765` in your laptop browser.

## Pairing PIN stopped working
- Tapping **New PIN & QR** generates fresh credentials immediately.
- After 5 wrong PIN entries, wait 60 seconds for the rate-limit cooldown to reset.
