# GitHub Pages Deployment Guide

The `Web/` folder contains a standalone copy of the AirMedia Server web player with zero build steps and zero external CDN dependencies.

## Option A: Deploy via GitHub Actions (recommended for `/Web` folder)
1. Push this repository to GitHub (private or public).
2. Open your repository **Settings → Pages**.
3. Under **Build and deployment**, set **Source** to **GitHub Actions** (or copy `Web/` contents to a `gh-pages` branch and choose **Deploy from a branch → `gh-pages` / `(root)`**).
4. Once deployed, GitHub displays your published URL (for example `https://<username>.github.io/AirMedia-Server/`).

## Configuring the Phone Connection
1. Open your GitHub Pages URL on the laptop browser.
2. Enter your phone's local URL shown in the AirMedia Server Android app (e.g., `http://192.168.1.100:8765`).
3. Tap **Test Connection** to check reachability.
4. Enter the 6-digit PIN shown on your phone and tap **Pair & Open Library**.

## Important Browser Note (HTTPS → Local HTTP)
GitHub Pages serves pages over **HTTPS**, whereas your phone's local Wi-Fi server uses plain **HTTP**. Modern browsers (Chrome, Edge, Safari, Firefox) may block requests from an HTTPS page to a local `http://192.168.x.x` address as *mixed content* or require Private Network Access permission.

- In **AirMedia Server → Settings → Web App & GitHub Pages CORS**, `Allow *.github.io Origins` is enabled by default and responds with exact origin echoing plus `Access-Control-Allow-Private-Network: true`.
- If your browser still blocks mixed content, open the **embedded web app directly** at your phone's `http://<phone-ip>:8765` URL — it serves the exact same interface with zero mixed-content restrictions and zero internet required.
