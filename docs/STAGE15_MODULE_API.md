# Stage15 — Module API

## Goal
Expose a transport-neutral control surface for the future desktop companion application without coupling the game core to Tauri, React, WebSocket, HTTP, or Minecraft GUI classes.

## Entry point

`ClientCore.getModuleControl()` returns the `ModuleControl` interface. Integrations should depend on this interface rather than the concrete `ModuleManager`.

## Supported operations

- `listModules()` and `describeModule(id)` return immutable module metadata.
- `setEnabled(id, enabled)` and `toggle(id)` control module lifecycle.
- `listSettings(moduleId)` and `describeSetting(moduleId, settingId)` return immutable setting snapshots.
- `setSettingValue(moduleId, settingId, JsonElement)` validates the supplied JSON through the setting's own decoder/validator. Invalid values, unknown IDs, and unavailable settings are rejected with `false`.
- `addListener` / `removeListener` manage local change listeners.

## Setting descriptor types

`boolean`, `number`, `mode`, `color`, `multi_select`, `keybind`, `string`, and `custom`. Numeric descriptors expose `min` and `max`; mode and multi-select descriptors expose their allowed `options`. Current/default values are represented as JSON values. The descriptor defensively copies JSON and option lists.

## Events

`ControlEvent` currently defines `MODULE_ENABLED_CHANGED` and `SETTING_VALUE_CHANGED`. Events are emitted after successful mutations performed through `ModuleControl`. Listener exceptions are isolated and logged so they cannot break the game loop or a control request.

Important scope note: this first event implementation reports mutations made through the control API. Direct changes initiated by the existing in-game GUI, keybind handler, or module-specific code are not yet observed by this API event stream. A later lifecycle/settings event unification stage should route every mutation through a shared change-notification mechanism.

## Threading contract

All read and mutation operations must currently be called from the Minecraft client thread. This is documented at the API boundary. A future transport adapter must marshal incoming requests onto that thread before calling `ModuleControl`; network threads must not call module methods directly.

## Persistence

The API does not write configuration files directly. Setting changes are made to the live setting objects and are picked up by the existing ConfigManager save mechanism. Existing schema-v2 persistence remains unchanged.

## Deliberately not included

- No WebSocket/HTTP server or open network port.
- No Tauri/React application.
- No background thread executor or network protocol.
- No direct Minecraft GUI dependency in the API package.

These are separate integration concerns and should be added only after the in-process contract is stable.
