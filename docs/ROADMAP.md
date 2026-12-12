# Development roadmap

## Stage 1 — Playable foundation
- [x] Android Java Canvas project.
- [x] Original code-drawn pixel characters Bima and Saru.
- [x] Walkable farm map, house, pond, trees, paths, and six crop plots.
- [x] Offline save data.
- [x] Plant, water, timed growth, and harvest loop.
- [x] Two-player WebSocket room server and client synchronization.
- [x] GitHub Actions debug-build and server syntax checks.

## Stage 2 — Farm systems
- [ ] Inventory, seed shop, tool upgrades, stamina, and a proper day/night clock.
- [ ] More crop types and growth stages.
- [ ] Animals, barns, livestock care, and crafting.
- [ ] Expanded map, interior scenes, doors, and collision boundaries.
- [ ] Audio, settings, and accessibility controls.

## Stage 3 — Multiplayer hardening
- [ ] Account/guest identity, room codes, reconnect handling, and server-side validation.
- [ ] Persistent room saves and database-backed player progress.
- [ ] Network interpolation and conflict-safe shared farm actions.
- [ ] Host a secure WebSocket server and test two physical Android devices.
- [ ] Add automated protocol and gameplay tests.

## Stage 4 — Art and polish
- [ ] Replace placeholder code-drawn scenery with a consistent original pixel-art tileset.
- [ ] Character animation spritesheets (idle, walk, tools, emotes).
- [ ] Seasonal tiles, weather, lighting, and richer environmental details.
- [ ] Performance profiling on low-end Android devices.

The first stage is a prototype foundation, not a finished commercial game. Internet multiplayer requires deploying the server separately.
