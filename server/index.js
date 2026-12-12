'use strict';

const http = require('node:http');
const { randomUUID } = require('node:crypto');
const WebSocket = require('ws');

const PORT = Number(process.env.PORT || 8080);
const MAX_PLAYERS_PER_ROOM = 2;
const WORLD_W = 36;
const WORLD_H = 30;
const CROP_COUNT = 6;
const GROW_TIME_MS = 25_000;
const rooms = new Map();

function cleanText(value, fallback, maxLength) {
  if (typeof value !== 'string') return fallback;
  const clean = value.replace(/[<>]/g, '').replace(/[\x00-\x1F]/g, '').trim().slice(0, maxLength);
  return clean || fallback;
}

function getRoom(name) {
  if (!rooms.has(name)) {
    rooms.set(name, {
      clients: new Set(),
      crops: Array(CROP_COUNT).fill(0),
      readyAt: Array(CROP_COUNT).fill(0)
    });
  }
  return rooms.get(name);
}

function sendError(ws, message) {
  if (ws.readyState === WebSocket.OPEN) {
    ws.send(JSON.stringify({ type: 'error', message }));
  }
}

function sendStateToRoom(room) {
  const players = [...room.clients].map((client, index) => ({
    id: client.playerId,
    name: client.playerName,
    x: client.x,
    y: client.y,
    facing: client.facing,
    moving: client.moving,
    female: client.female
  }));

  for (const client of room.clients) {
    if (client.readyState !== WebSocket.OPEN) continue;
    client.send(JSON.stringify({
      type: 'state',
      selfId: client.playerId,
      players,
      crops: room.crops
    }));
  }
}

function removeFromRoom(ws) {
  const room = ws.room;
  if (!room) return;
  room.clients.delete(ws);
  ws.room = null;
  if (room.clients.size === 0) {
    for (const [name, candidate] of rooms.entries()) {
      if (candidate === room) {
        rooms.delete(name);
        break;
      }
    }
  } else {
    sendStateToRoom(room);
  }
}

const server = http.createServer((request, response) => {
  if (request.url === '/health' || request.url === '/') {
    response.writeHead(200, { 'content-type': 'application/json; charset=utf-8' });
    response.end(JSON.stringify({
      name: 'Pixel Farm 2D multiplayer server',
      status: 'ok',
      protocol: 'websocket',
      maxPlayersPerRoom: MAX_PLAYERS_PER_ROOM
    }));
    return;
  }
  response.writeHead(404, { 'content-type': 'application/json' });
  response.end(JSON.stringify({ error: 'Not found' }));
});

const wss = new WebSocket.Server({
  server,
  maxPayload: 8 * 1024
});

wss.on('connection', (ws) => {
  ws.playerId = randomUUID();
  ws.playerName = 'Petani';
  ws.x = 12.5;
  ws.y = 15.5;
  ws.facing = 0;
  ws.moving = false;
  ws.female = false;
  ws.room = null;

  ws.on('message', (raw) => {
    let message;
    try {
      message = JSON.parse(raw.toString());
    } catch {
      sendError(ws, 'Format pesan tidak valid.');
      return;
    }

    if (!message || typeof message.type !== 'string') {
      sendError(ws, 'Jenis pesan tidak tersedia.');
      return;
    }

    if (message.type === 'join') {
      if (ws.room) {
        sendError(ws, 'Koneksi ini sudah berada di room.');
        return;
      }
      const roomName = cleanText(message.room, 'desa-1', 24);
      const room = getRoom(roomName);
      if (room.clients.size >= MAX_PLAYERS_PER_ROOM) {
        sendError(ws, 'Room sudah penuh. Maksimal 2 pemain.');
        return;
      }
      ws.roomName = roomName;
      ws.room = room;
      ws.playerName = cleanText(message.name, 'Petani', 18);
      ws.x = room.clients.size === 0 ? 12.5 : 17.5;
      ws.y = 15.5;
      ws.female = room.clients.size === 1;
      room.clients.add(ws);
      sendStateToRoom(room);
      return;
    }

    if (!ws.room) {
      sendError(ws, 'Masuk ke room terlebih dahulu.');
      return;
    }

    if (message.type === 'move') {
      const x = Number(message.x);
      const y = Number(message.y);
      if (!Number.isFinite(x) || !Number.isFinite(y)) return;
      ws.x = Math.max(1, Math.min(WORLD_W - 2, x));
      ws.y = Math.max(1, Math.min(WORLD_H - 2, y));
      const facing = Number(message.facing);
      if (Number.isInteger(facing) && facing >= 0 && facing <= 3) {
        ws.facing = facing;
      }
      ws.moving = message.moving === true;
      sendStateToRoom(ws.room);
      return;
    }

    if (message.type === 'farm') {
      const index = Number(message.plot);
      const action = message.action;
      if (!Number.isInteger(index) || index < 0 || index >= CROP_COUNT) return;
      const room = ws.room;
      if (action === 'plant' && room.crops[index] === 0) {
        room.crops[index] = 1;
        room.readyAt[index] = 0;
      } else if (action === 'water' && room.crops[index] === 1) {
        room.crops[index] = 2;
        room.readyAt[index] = Date.now() + GROW_TIME_MS;
      } else if (action === 'harvest' && room.crops[index] === 3) {
        room.crops[index] = 0;
        room.readyAt[index] = 0;
      }
      sendStateToRoom(room);
      return;
    }

    if (message.type === 'ready') {
      const index = Number(message.plot);
      if (Number.isInteger(index) && index >= 0 && index < CROP_COUNT) {
        const room = ws.room;
        if (room.crops[index] === 2 && Date.now() >= room.readyAt[index]) {
          room.crops[index] = 3;
          room.readyAt[index] = 0;
          sendStateToRoom(room);
        }
      }
    }
  });

  ws.on('close', () => removeFromRoom(ws));
  ws.on('error', () => removeFromRoom(ws));
});

const growthTicker = setInterval(() => {
  const now = Date.now();
  for (const room of rooms.values()) {
    let changed = false;
    for (let i = 0; i < room.crops.length; i++) {
      if (room.crops[i] === 2 && room.readyAt[i] > 0 && now >= room.readyAt[i]) {
        room.crops[i] = 3;
        room.readyAt[i] = 0;
        changed = true;
      }
    }
    if (changed) sendStateToRoom(room);
  }
}, 1000);
growthTicker.unref();

server.listen(PORT, '0.0.0.0', () => {
  console.log('Pixel Farm 2D server listening on port ' + PORT);
});

function shutdown() {
  clearInterval(growthTicker);
  wss.close(() => server.close(() => process.exit(0)));
  setTimeout(() => process.exit(0), 5000).unref();
}

process.on('SIGTERM', shutdown);
process.on('SIGINT', shutdown);
