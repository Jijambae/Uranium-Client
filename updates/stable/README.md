# Stable manifests

The Stage25 client reads these exact paths from the repository's `main` branch:

- `updates/stable/desktop.json`
- `updates/stable/mod.json`

**Do not create these files until the corresponding real release asset exists in GitHub Releases.** The Stage25 update check expects valid manifests and will report an error while they are absent.

## Desktop manifest

Required fields:

- `schemaVersion`: `1`
- `component`: `desktop`
- `channel`: `stable`
- `version`: stable SemVer, `MAJOR.MINOR.PATCH`
- `publishedAt`: ISO-8601 UTC timestamp
- `notes`: release notes
- `downloadUrl`: HTTPS URL of the actual GitHub Release installer asset
- `sha256`: 64-character SHA-256 digest of that exact installer

## Mod manifest

The same fields are required, with:

- `component`: `mod`
- `minecraftVersion`: target Minecraft version
- `fabricLoader`: minimum/target Fabric Loader version for the release
- `modId`: exact Fabric mod ID from `fabric.mod.json`

## Publishing order

1. Build the installer or mod JAR.
2. Create a GitHub Release and upload the real artifact.
3. Copy the asset's HTTPS download URL.
4. Calculate SHA-256 from the exact uploaded file.
5. Create the corresponding manifest using the `.example` file as a guide.
6. Upload the manifest to this folder on `main`.

Do not use the example hash or example URL. Desktop and mod releases can be published independently.

## Current project values recorded for Stage25

- Desktop version: `0.2.0`
- Mod version: `1.0.0`
- Minecraft version: `26.4`
- Fabric Loader: `0.20.1`
- Current Fabric mod ID: `template-mod`

The mod ID is still the template ID. Confirm the final product ID before publishing a mod release.
