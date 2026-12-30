# Security & Privacy Model

## Protections Implemented
- **Cryptographic pairing credentials**: Every server start or credential regeneration generates a random 192-bit URL-safe QR token and a 6-digit manual PIN using `SecureRandom`.
- **URL fragment QR handoff**: QR URLs place the pairing token in `#pair=...` so browsers never send the token in HTTP request lines or `Referer` headers; the web app clears the hash bar immediately with `history.replaceState`.
- **Hashed credential verification**: Tokens and PINs are hashed with SHA-256 and verified using constant-time comparison (`MessageDigest.isEqual`).
- **Rate limiting**: 5 failed pairing attempts from an IP trigger a 60-second cooldown (`429 Too Many Requests`).
- **In-memory browser tokens**: Pairing session tokens and stream tickets are kept in JavaScript memory and are never written to `localStorage`.
- **Short-lived revocable stream tickets**: `<video>`, `<audio>`, and `<img>` elements authenticate via 2-hour session-bound tickets (`?mt=...`). Revoking a client on Android immediately blocks both API and media streaming requests.
- **No filesystem traversal**: Media IDs are validated strictly as positive numeric `MediaStore` IDs. Static web assets sanitize paths against `..`, backslashes, and null bytes.
- **Origin-aware CORS**: The server never returns `Access-Control-Allow-Origin: *` alongside credentials; it echoes only validated local/configured origins with `Vary: Origin`.
- **Zero logging of tokens**: Pairing tokens, PINs, and bearer tokens are never written to logs.

## Honest Limitations
- **Unencrypted local HTTP**: Traffic between your phone and laptop uses plain HTTP over Wi-Fi. Use AirMedia Server only on trusted private home/office networks — never on public Wi-Fi or forwarded to the internet.
- **CORS is not authentication**: Browser CORS policies only govern cross-origin reads in browsers; actual access control is enforced server-side via pairing tokens and stream tickets.
- **Device media permissions**: Full library streaming requires `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`, and `READ_MEDIA_AUDIO` on Android 13+. Files are only read locally from `MediaStore` to serve authenticated requests on your LAN.
