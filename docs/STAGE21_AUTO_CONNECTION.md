# Stage21 — Automatic Connection

## Goal
Uranium Control automatically discovers a running Minecraft instance with the Uranium Fabric mod. The user no longer needs to copy the WebSocket URL or control token. No custom Minecraft launcher is introduced.

## Discovery flow
1. The Fabric bridge starts its loopback WebSocket server on 127.0.0.1:8765.
2. It writes `%LOCALAPPDATA%/Uranium/bridge.json` containing the loopback URL, port, token and process metadata. The file is created atomically.
3. On shutdown, the bridge removes the descriptor only if its token still matches, avoiding deletion of a descriptor written by another running instance.
4. The Tauri command `discover_minecraft_bridge` reads the descriptor and checks that the loopback TCP port is accepting connections. It returns URL and token only to the local desktop app.
5. React polls discovery every two seconds while offline and authenticates automatically. If Minecraft closes, WebSocket close changes the UI to offline; polling resumes and reconnects when a new instance appears.

## Security notes
- WebSocket remains bound to 127.0.0.1.
- The discovery descriptor is stored in the current Windows user's LocalAppData, not in the project folder.
- The token is no longer persisted in browser localStorage. It is read from the local descriptor and held in memory for the active connection.
- The descriptor contains a bearer token and should not be shared.

## User workflow
1. Start Minecraft from the user's usual launcher.
2. Start Uranium Control.
3. The app detects and connects automatically.

No Stage20 Config Manager is included. This stage intentionally implements option A only: Desktop Controller attaches to an already-running Minecraft instance and does not launch Minecraft itself.

## Validation
Archive/source checks only. Gradle and Tauri builds must be run on the user's Windows machine.
