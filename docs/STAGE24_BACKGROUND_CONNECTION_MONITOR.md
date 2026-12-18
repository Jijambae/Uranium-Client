# Stage 24 — Background & Connection Monitor

## Scope

Stage 24 adds a Windows system-tray companion experience, optional Windows startup, connection health monitoring, reconnection backoff, and configurable notifications.

## Windows startup

- Disabled by default: registering the app for startup only happens after the user enables the setting.
- The setting can be disabled again from Application Settings.
- When launched by the autostart entry, the app receives `--background` and starts hidden in the tray.
- The application does not start Minecraft; it waits for the user's normal launcher workflow.

## System tray and window behavior

- Tray menu: Open Uranium Control, Minimize to tray, Exit.
- Closing the main window hides it by default; this can be disabled in Application Settings.
- Selecting Exit from the tray menu terminates the application.

## Connection Monitor

- States: CONNECTED, CONNECTING, RECONNECTING, WAITING FOR MINECRAFT, OFFLINE.
- The bridge is discovered from the session descriptor and remains restricted to `127.0.0.1:8765`.
- Authenticated `ping` heartbeat is sent every five seconds while connected.
- The UI displays last heartbeat, round-trip latency, session uptime, and retry attempt.
- Discovery/reconnection uses capped backoff: 2, 4, 8, 15, then 30 seconds.
- Reconnection uses the current session descriptor and performs the normal token handshake; it does not reuse an expired token.

## Notifications

- Windows notifications are controlled by a global switch.
- Connection established, connection lost, and connection restored notifications are individually configurable.
- Module enabled/disabled notifications are off by default.
- In-app toast notifications have a separate switch.
- Repeated retry attempts do not generate repeated loss notifications; notifications are tied to connection state transitions.

## Local preferences

Notification and close-to-tray preferences are stored in the desktop app's local WebView storage. Autostart registration is managed by the Tauri autostart plugin and is not enabled during setup.

## Build

From `desktop-controller` on Windows:

```powershell
npm install
npm run tauri build
```

The Rust tray/autostart/notification integrations and Windows installer must be compiled and exercised on the user's Windows machine. This source package has not been built with the Windows MSVC toolchain in this environment.
