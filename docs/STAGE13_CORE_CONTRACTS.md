# Stage13 — Core Contracts

## Scope
Introduces a transport-neutral control boundary between Fabric core and a future desktop UI. No WebSocket/Tauri code is added. Existing module implementations, Xray scanning/rendering, Combat behavior, GUI rendering, and config serialization are unchanged.

## Added API
- `api.ModuleControl`: list, inspect, enable/disable, and toggle operations.
- `api.ModuleDescriptor`: immutable module snapshot with stable ID, display name, description, category ID, and enabled state.
- `ModuleManager` implements `ModuleControl`; existing domain methods remain available.

## Compatibility
- Existing module IDs remain canonical identifiers.
- Category IDs derive from enum names using lowercase `Locale.ROOT` (`RENDER` -> `render`).
- API responses are immutable snapshots; callers cannot mutate the registry.
- The API contains no Minecraft GUI types and can later be adapted to JSON/WebSocket.

## Deferred intentionally
- Settings descriptors and stable setting IDs: current settings are name-keyed in ConfigManager. This requires a backward-compatible config migration.
- Lifecycle dependency injection: `Module.setEnabled` currently unregisters through static `ClientCore.getEventBus()`. Removing this safely requires a separate migration of module lifecycle paths.
- Thread marshalling: current calls must occur on the Minecraft client thread. The future transport adapter must schedule commands onto that thread.

## Validation
- Source-level checks and archive structure checks only.
- Full Gradle build against Minecraft 26.4 was not run in this environment.
