# Stage17 — Local Communication Bridge

## Overview

Adds a loopback-only WebSocket endpoint for a future desktop controller. The bridge starts with the client mod and binds to `127.0.0.1` (loopback) on TCP port `8765`. It does not expose a public/LAN listener and does not add a third-party networking dependency.

## Authentication

On first launch the mod creates:

`<Minecraft config directory>/template-mod/control-token.txt`

The file contains a cryptographically random 256-bit URL-safe token. Keep it private. A WebSocket client must send this as its first JSON message:

```json
{"id":"auth-1","type":"auth","token":"TOKEN_FROM_FILE"}
```

The bridge responds with a standard response object. Connections that do not authenticate are closed. The token is stored locally; deleting the file causes a new token to be generated on the next launch.

## Connection

`ws://127.0.0.1:8765`

No TLS is used because the listener is restricted to loopback. Do not proxy or expose this port to another machine.

## Request protocol

Every request may include an arbitrary `id`; it is copied to its response.

### List modules / full state

```json
{"id":"1","type":"get_state"}
```

Alias: `list_modules`.

### Get settings

```json
{"id":"2","type":"get_settings","moduleId":"module-id"}
```

### Enable/disable module

```json
{"id":"3","type":"set_module","moduleId":"module-id","enabled":true}
```

### Toggle module

```json
{"id":"4","type":"toggle_module","moduleId":"module-id"}
```

### Change setting

```json
{"id":"5","type":"set_setting","moduleId":"module-id","settingId":"setting-id","value":true}
```

`value` must use the JSON representation expected by the setting. Invalid IDs and rejected values return an error response.

### Ping

```json
{"id":"6","type":"ping"}
```

## Responses

Success:

```json
{"type":"response","id":"1","ok":true,"data":{"modules":[]}}
```

Failure:

```json
{"type":"response","id":"1","ok":false,"error":{"code":"unknown_command","message":"..."}}
```

## Server-pushed events

After authentication, connected clients receive:

```json
{"type":"event","event":"MODULE_ENABLED_CHANGED","data":{"moduleId":"...","enabled":true}}
```

or:

```json
{"type":"event","event":"SETTING_VALUE_CHANGED","data":{"moduleId":"...","settingId":"...","value":...}}
```

Events cover the change tracking already provided by the module manager, including changes made through GUI, keybinds, config loading, or the control API.

## Threading and limits

- Network I/O runs on daemon background threads.
- All module and setting reads/mutations are submitted to `ClientTaskQueue` and executed on the Minecraft client thread.
- A request times out after 10 seconds if the client thread does not process it.
- Incoming WebSocket frames are limited to 1 MiB.
- The bridge supports JSON text messages and ping/pong/close control frames. Fragmented WebSocket messages and binary application messages are not supported.
- Fixed port: `8765`. If occupied, the bridge logs an error and the game continues without the bridge.

## Manual smoke test

1. Run `./gradlew.bat clean build` and then `./gradlew.bat runClient`.
2. Locate `config/template-mod/control-token.txt` inside the active Minecraft game directory.
3. Connect to `ws://127.0.0.1:8765` with a WebSocket client.
4. Send the authentication JSON as the first message.
5. Send `get_state`, then `get_settings` for a returned module ID.
6. Send `set_module` or `set_setting` and verify the game state changes.
7. Keep the connection open, change a module in ClickGUI, and verify an event arrives.
8. Close the client and verify Minecraft remains stable.

The project archive is source-checked only; run the Gradle build in the target Windows/Java 25 environment before using it.
