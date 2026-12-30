# AirMedia Server — Web Player

This standalone web frontend connects to the **AirMedia Server** Android app over your local Wi-Fi network. It is identical to the embedded frontend served directly from the phone (`http://<phone-ip>:8765`), and can also be hosted independently on **GitHub Pages**.

## Files
- `index.html` — Responsive single-page dashboard, media grid, video player, photo lightbox, and persistent music dock.
- `style.css` — Dark obsidian & electric cyan design system.
- `app.js` — Vanilla JS client using Fetch API, in-memory bearer tokens, short-lived stream tickets, debounced search, pagination, and local browser favorites/history.
- `assets/logo.svg` — Brand emblem.

## Hosting Notes
See `../Documentation/GITHUB-PAGES.md` for deployment steps and browser HTTPS-to-HTTP mixed-content notes.
