# Multiplayer server

The Node.js server creates rooms with up to two players. It synchronizes player positions and the six shared crop plots. Crop growth is tracked by the server while both players are in the room.

## Run locally

```bash
npm install
npm start
```

Health check: `http://localhost:8080/health`

WebSocket endpoint: `ws://localhost:8080`

For a local hotspot test, run the server on a device/computer connected to the same hotspot and enter that device's LAN IP in both game clients. Android may need local-network permission/settings depending on OS version.

## Internet deployment

Deploy this folder as a Node service on a host that supports WebSockets. Set the start command to `npm start`. The host should terminate TLS and provide a secure `wss://` endpoint. Add that endpoint in the Android game's Online dialog.

The starter server is intentionally small and has no account authentication, anti-cheat, durable database, or room password. Use private test rooms only until those protections are implemented.
