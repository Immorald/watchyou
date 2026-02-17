# WatchYou Signaling Server

This service relays WebRTC signaling messages between:
- one host per 6-character room code
- one or more clients joining that room

## Local run
```bash
cd apps/server
npm install
npm run dev
```

Production:
```bash
cd apps/server
npm install
npm run build
npm run start
```

## Environment variables
- `PORT` default: `8080`
- `HOST` default: `0.0.0.0`
- `WS_PATH` default: `/ws`

Copy `apps/server/.env.example` if your host supports `.env` files.

HTTP endpoints:
- `GET /health` returns status JSON for host health checks
- `GET /` returns service info JSON

WebSocket endpoint:
- `ws://<host>:<port><WS_PATH>`
- `ws://<host>:<port>/` is still accepted for backward compatibility

## Deploy to a public host (step-by-step)

These steps work on most Node.js hosts (Render, Railway, Fly, VPS, etc.):

1. Push this repository to GitHub.
2. Create a new Web Service from that repo.
3. Set service root directory to `apps/server`.
4. Set build command to `npm install && npm run build`.
5. Set start command to `npm run start`.
6. Set env var `WS_PATH=/ws` (recommended).
7. Deploy and copy the public URL, for example `https://watchyou-signaling.example.com`.
8. Verify health URL in browser:
   - `https://watchyou-signaling.example.com/health`
9. In the Android app `Connection Settings`, set signaling URL to:
   - `wss://watchyou-signaling.example.com/ws`

## Android app settings (exact format)
- `Signaling Server URL`: `wss://<your-public-domain>/ws`
- `TURN URL`: optional but recommended for cross-internet media reliability
- `TURN Username`: from your TURN provider
- `TURN Password`: from your TURN provider

## Notes for cross-internet calls
- Signaling can work with only `wss://`, but media may still fail behind strict NATs.
- For stable host/client streaming across different ISPs, configure a TURN server.
