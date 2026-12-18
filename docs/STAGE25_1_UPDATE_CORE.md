# Stage25.1 — Update Core Stabilization

## Purpose

Stage25.1 hardens the existing Stage25 update check and extends CI so that both main project components are built on every push to `main` and on pull requests.

## 1. Independent component checks

`desktop-controller/src/updateService.ts` now checks `desktop.json` and `mod.json` independently.

Expected behavior:

- If both manifests are available and valid, both components are shown.
- If only the Desktop manifest is available, the Desktop result is still returned.
- If only the Mod manifest is available, the Mod result is still returned.
- If neither manifest can be checked, the service returns a combined error.
- Missing manifests are treated as unpublished releases (HTTP 404), not as evidence that the whole updater is broken.
- Invalid JSON, invalid SHA-256 values, invalid URLs, and incomplete mod metadata are rejected.

The Settings UI continues to show results for every component that has a valid published manifest. A partial failure is also written to the WebView developer console.

## 2. CI jobs

`.github/workflows/build.yml` contains two jobs:

- `fabric-mod`: Java 25 + Gradle build, followed by upload of the JAR artifact.
- `desktop-client`: Node.js 22 + Rust stable + NSIS, followed by a Windows NSIS installer build and upload.

The CI artifacts are build outputs for inspection and testing. This workflow does not create GitHub Releases and does not publish active update manifests automatically.

## 3. Files in this patch

- `desktop-controller/src/updateService.ts`
- `.github/workflows/build.yml`
- `docs/STAGE25_1_UPDATE_CORE.md`

## 4. How to apply

Upload the three files to the exact paths above, replacing the existing files with the same paths. Do not upload the patch ZIP itself into the repository.

After committing, open the repository's **Actions** tab and verify that both jobs complete successfully.
