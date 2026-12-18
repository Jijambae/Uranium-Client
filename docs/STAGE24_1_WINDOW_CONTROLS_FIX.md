# Stage 24.1 — Window Controls and Layout Fix

## Changes

- Added custom minimize, maximize/restore, and close controls to the frameless Tauri window.
- Close continues to respect the existing `closeToTray` preference (enabled by default in Stage 24); when enabled, the close action hides the window instead of terminating the controller.
- Added explicit tray-icon left-click handling. A click restores a minimized/hidden window, shows it, and requests focus.
- Tray menu's Open action now unminimizes before showing and focusing the window.
- Disabled left-click menu behavior so a normal left-click restores the application; the context menu remains available through the tray.
- Added vertical spacing above Connection Monitor and constrained its layout to prevent it visually touching/overlapping the hero banner.

## Preserved behavior

- Connection discovery, WebSocket bridge, heartbeat, retry/backoff, event log, and notifications are unchanged.
- Windows autostart remains opt-in and disabled unless the user enables it.
- Existing close-to-tray preference and tray Exit command are preserved.

## Validation

- Source-level changes reviewed.
- Native build was not run in this environment: Rust/Cargo is unavailable, and npm dependency installation did not complete before timeout. Run `npm install`, `npm run build`, then `npm run tauri build` on the Windows development machine.
