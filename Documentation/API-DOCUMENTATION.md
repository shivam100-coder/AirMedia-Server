# AirMedia Server HTTP API Documentation

Default port: `8765` (configurable in Android Settings, range `1024–65535`).

## Standard JSON Envelope
```json
{
  "success": true,
  "data": {},
  "error": null,
  "message": "Human-readable status",
  "pagination": null
}
```

## Authentication
- **API calls**: Send `Authorization: Bearer <sessionToken>`.
- **HTML5 media & thumbnails**: `<video>`, `<audio>`, and `<img>` elements cannot set custom headers. Pass the short-lived stream ticket issued during pairing: `?mt=<mediaTicket>`.
- Refresh expiring media tickets using `POST /api/refresh-ticket`.

## Endpoints

### `GET /api/status` *(public)*
Returns server health, version, device model, uptime, active client count, and whether permissions are granted. Never returns media metadata or secrets.

### `POST /api/pair` *(public, rate-limited)*
Body: `{ "token": "<qrToken>" }` or `{ "pin": "123456" }` (optional `"deviceName"`).
Returns `clientId`, `sessionToken`, `mediaTicket`, `sessionExpiresAtMs`, and `ticketExpiresAtMs`.
After 5 failed attempts from one IP, returns HTTP `429 RATE_LIMITED` for 60 seconds.

### `POST /api/revoke` *(authenticated)*
Revokes the caller's session token (optional `{ "clientId": "..." }`).

### `POST /api/refresh-ticket` *(authenticated)*
Issues a new 2-hour `mediaTicket` bound to the active client session.

### `GET /api/stats` *(authenticated)*
Returns `totalVideos`, `totalImages`, `totalAudio`, `totalMedia`, and `lastRefreshedMs`.

### `GET /api/media` *(authenticated)*
Query parameters:
- `type`: `video` | `image` | `audio` | `all`
- `q`: case-insensitive search matching display name, artist, album, or MIME type
- `sort`: `date` | `name` | `size` | `type`
- `order`: `asc` | `desc`
- `page`: integer `>= 1` (default `1`)
- `limit`: integer `1..200` (default `40`)

Returns an array of media metadata objects plus `pagination`.

### `GET /api/media/{id}` *(authenticated)*
Returns metadata for one strictly validated positive numeric `MediaStore` ID.

### `GET /api/thumbnail/{id}` *(authenticated via Bearer or `?mt=`)*
Returns a cached JPEG preview (`Cache-Control: private, max-age=3600`).

### `GET / HEAD /media/{id}` *(authenticated via Bearer or `?mt=`)*
Streams media bytes directly from Android `ParcelFileDescriptor` + `FileChannel` in 64 KB chunks without loading the file into memory.
- Supports `Range: bytes=start-end`, `bytes=start-`, and `bytes=-suffix`.
- Responds with `206 Partial Content`, `Accept-Ranges: bytes`, `Content-Range`, `Content-Length`, and `Content-Type`.
- Responds with `416 Range Not Satisfiable` for invalid or out-of-bounds ranges.
