# Stage26 — Desktop Updater

## Tauri updater configuration

The desktop updater uses the official Tauri 2 updater plugin and a GitHub Releases static JSON endpoint:

**Reserve GitHub's `Latest release` designation for Uranium Control Desktop releases.** When the Minecraft mod gets its own release workflow in Stage27, do not mark a mod-only release as the repository's latest release; otherwise the Desktop updater's `latest.json` endpoint could point to a release without the desktop update manifest. We can revisit a separate release repository if the publishing model expands.

`https://github.com/Jijambae/Uranium-Client/releases/latest/download/latest.json`

The public key in `desktop-controller/src-tauri/tauri.conf.json` is the public key generated for this project. The private key is not included in this repository or this patch.

## Release version

The first updater-enabled desktop package is version `0.2.1`. This is an intentional version bump from `0.2.0`.

Existing installations built before Stage26 do not yet contain the updater plugin. They must receive the first updater-enabled installer once through a manual installation. Subsequent releases can be installed from within the app.

## User experience

- Desktop checks for a Stable update when the app opens.
- The user can manually run the check again.
- A new version is displayed before installation.
- Installation requires an explicit confirmation.
- Download progress is shown.
- Tauri verifies the cryptographic signature against the embedded public key before installation.
- Windows closes the running app as part of the updater install flow and relaunches it when requested by the plugin.

## GitHub Actions secrets

Create these repository secrets before committing the Stage26 workflows:

- `TAURI_SIGNING_PRIVATE_KEY` — full text contents of the local `uranium-updater.key` private key file.
- `TAURI_SIGNING_PRIVATE_KEY_PASSWORD` — password used when the key pair was generated.

To read the private key locally for copying into GitHub Secrets, run:

```powershell
Get-Content "$env:USERPROFILE\.tauri\uranium-updater.key" -Raw
```

Do not paste this output into chat, issues, README files, or repository files. Store a backup of the private key and password securely.

## CI and release process

- `.github/workflows/build.yml` builds the Fabric mod and validates the desktop frontend/Rust backend on pull requests.
- On pushes to `main`, it also creates signed NSIS updater bundles and uploads them as workflow artifacts.
- `.github/workflows/release-desktop.yml` is manually dispatched from the Actions tab. It builds version `0.2.1`, creates a draft GitHub Release, uploads the updater bundle/signature, and generates `latest.json`.
- Review the draft release and publish it manually. Only a published Stable release is served by the updater's `/releases/latest/download/latest.json` endpoint.

## Files

- `desktop-controller/src/DesktopUpdater.tsx`
- `desktop-controller/src/desktopUpdater.css`
- `desktop-controller/package.json`
- `desktop-controller/src-tauri/Cargo.toml`
- `desktop-controller/src-tauri/tauri.conf.json`
- `desktop-controller/src-tauri/capabilities/default.json`
- `.github/workflows/build.yml`
- `.github/workflows/release-desktop.yml`
- `APPLY_STAGE26.ps1` patches the existing App.tsx, updateService.ts and main.rs at the verified insertion points.

## Scope boundary

This stage updates the Desktop Client only. The Minecraft Fabric mod is not replaced by this updater; mod installation will be handled in a separate stage.
