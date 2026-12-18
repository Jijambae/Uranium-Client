# Stage25 — Update Core

## Chosen release policy

- Hosting: public GitHub repository `Jijambae/Uranium-Client`.
- Channel: `stable`.
- Installation policy: manual confirmation; Stage25 does not install or replace files.
- Integrity field: SHA-256.
- Desktop and Minecraft mod are separate update components.

## What Stage25 provides

The full project archive includes the desktop Update Center and its GitHub manifest reader. The client checks the public manifests at:

- `https://raw.githubusercontent.com/Jijambae/Uranium-Client/main/updates/stable/desktop.json`
- `https://raw.githubusercontent.com/Jijambae/Uranium-Client/main/updates/stable/mod.json`

The repository bootstrap archive contains documentation, JSON Schemas, and non-active example templates. It intentionally does not include active `desktop.json` or `mod.json` manifests because real installer/JAR assets and their SHA-256 digests have not yet been published.

## Explicit scope boundary

Stage25 checks and displays update metadata only. It does not download, install, replace, or delete the Desktop Client or Minecraft JAR.

- Stage26: signed Tauri Desktop updater.
- Stage27: Minecraft mod updater, game-directory selection, safe JAR replacement, backup and rollback.

## Current values found in the Stage25 project archive

- Desktop version: `0.2.0`.
- Mod version: `1.0.0`.
- Minecraft version: `26.4`.
- Fabric Loader: `0.20.1`.
- Fabric mod ID: `template-mod`.

The current mod ID is still `template-mod`; confirm the final production ID before publishing a mod release.

## Build checks

Desktop project, from `desktop-controller` on Windows:

```powershell
npm install
npm run build
npm run tauri build
```

Stage25 does not add Minecraft mod-side code, so no mod rebuild is required for the update-checking feature.
