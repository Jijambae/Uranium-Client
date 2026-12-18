# Stage 14 — Stable Settings Contracts

- Added a stable machine-facing setting ID distinct from the user-facing display name. Legacy constructors remain source-compatible; explicit-ID overloads are available for all current setting types.
- Added `Module.getSettingById` and duplicate ID validation while preserving `getSetting(name)` for the existing GUI.
- Added immutable transport-neutral `SettingDescriptor` contract.
- Added `MultiSelectSetting`: immutable ordered values, fixed options, strict JSON array decoding, unknown/duplicate value rejection.
- Config schema advanced from v1 to v2. New writes serialize by setting ID; loading supports both v1 display-name keys and v2 IDs, preferring IDs if both exist.
- Unknown modules/settings remain preserved. Recognized legacy display-name aliases are not reintroduced after the ID-based key is written.
- Existing setting IDs are deterministically derived from their display names. For future settings whose display name may change, use the explicit-ID constructor and treat the ID as permanent.
- Existing GUI display-name lookups and old constructors remain compatible.

## Deferred
The transport adapter will expose setting mutation and dispatch calls onto the Minecraft client thread. Gradle was not run here; verify on the configured Windows/Java 25 environment with `./gradlew.bat clean build`.
