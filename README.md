# Uranium Client

Source project for Uranium Control and the Uranium Fabric client mod, plus public metadata for the Stable update channel.

## Project structure

- `desktop-controller/` — Tauri 2 + React desktop controller.
- `src/` — Fabric mod source.
- `gradle/`, `build.gradle`, `gradle.properties` — Gradle/Fabric build configuration.
- `updates/` — public update metadata, schemas and examples.
- `docs/` — project and release documentation.

## Stable update channel

The desktop controller reads:

- `updates/stable/desktop.json`
- `updates/stable/mod.json`

These are active release manifests and must be added only after the matching real installer/JAR has been uploaded to GitHub Releases and its SHA-256 digest calculated. Until then, the Stage25 update check will report that the manifest is unavailable.

Current configured public repository: `Jijambae/Uranium-Client`.

## Stage25 policy

- Channel: `stable`.
- Installation: manual confirmation; Stage25 checks metadata only.
- Integrity: SHA-256.
- Desktop and Fabric mod releases are independent.
- Stage25 does not download, install, replace, or delete application/mod files.

## Build the desktop controller (Windows)

From `desktop-controller`:

```powershell
npm install
npm run build
npm run tauri build
```

## Current project identity recorded in Stage25

- Desktop version: `0.2.0`.
- Minecraft version: `26.4`.
- Fabric Loader: `0.20.1`.
- Mod version: `1.0.0`.
- Current Fabric mod ID: `template-mod` (template ID; confirm before publishing a mod release).

## Security

Never commit GitHub tokens, passwords, API keys, Tauri updater signing private keys, or other credentials. SHA-256 checks artifact integrity but does not authenticate the publisher; signed desktop updates are a separate later-stage requirement.
