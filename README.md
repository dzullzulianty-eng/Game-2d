# Pixel Farm 2D

A small original 2D pixel-art farming game for Android, built with Java Canvas.

## Current foundation
- Offline single-player farming with local save data.
- Two original pixel characters: Bima and Saru.
- Plant, water, grow, and harvest crops.
- Two-player room synchronization through a lightweight WebSocket server.
- Supports a self-hosted internet endpoint or a local Wi-Fi/hotspot server.

This repository contains original code and simple code-drawn pixel art. It does not include Harvest Moon assets, characters, music, or other proprietary materials.

## Project layout
- `app/`: Android application (Java, Canvas, min SDK 23).
- `server/`: Node.js WebSocket multiplayer server.
- `.github/workflows/`: Android and server validation workflows.
- `docs/ROADMAP.md`: staged development plan.

## Build the Android debug APK
Install JDK 17 and Android SDK (platform 35), then run:

```bash
gradle :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Run the multiplayer server locally
Requires Node.js 20 or newer:

```bash
cd server
npm install
npm start
```

The server listens on port 8080 by default. On the same Wi-Fi/hotspot, enter the host phone/computer's LAN address in the game, for example `ws://192.168.1.10:8080`. For internet play, deploy the server with TLS and enter its `wss://` URL. Never expose an unauthenticated test server to untrusted networks.

## Status
Stage 1 foundation. The multiplayer server is included but is not hosted by GitHub automatically. A server deployment is required for internet multiplayer.
