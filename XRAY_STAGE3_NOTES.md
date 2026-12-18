# Xray Stage 3 — safe scanner

This stage adds an incremental singleplayer block scanner and a HUD list of nearby matching blocks with coordinates and distance. It scans at most 2,048 block positions per client tick in a 97×65×97 volume around the player and only reads loaded world block states.

Important: this is a block radar/scanner, not yet a through-wall chunk renderer. It deliberately does not modify block render shapes, chunk meshes, or global renderer state. The old unsafe RenderShape mixin remains absent.

Build with `./gradlew.bat clean build`. Test in a singleplayer world by enabling Xray in ClickGUI. The scanner should show `Xray Scanner | singleplayer` and then nearby ores, chests, barrels, and spawners with coordinates.
