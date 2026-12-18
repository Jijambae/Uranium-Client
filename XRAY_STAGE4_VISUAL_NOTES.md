# Xray Stage 4 — through-wall outline renderer

This stage adds a real world-space outline renderer for the scanner's discovered block positions.

- Uses Fabric API 0.169.x `LevelRenderEvents.COLLECT_SUBMITS` and Minecraft 26.4's `SubmitNodeCollector`.
- Builds the 12 edges of each selected block as `DrawableGizmoPrimitives.Line` entries.
- Submits the gizmo group with `onTop=true`, so outlines are rendered in the always-on-top gizmo phase and remain visible through opaque blocks.
- Caps rendering at 96 discovered blocks per frame and 64 blocks from the player.
- Uses each block's configured ARGB color from `XrayBlockSelection`.
- Runs only in an active singleplayer world.
- Does not alter block render shapes, chunk meshes, or global renderer state; the old unsafe Xray mixin is not reintroduced.

The scanner still determines which blocks are discovered (currently ores, ancient debris, spawners, chests and barrels). The catalog and per-block style storage exist, but a full searchable selection/color editor in ClickGUI is not included in this stage.

Build and test on the target Minecraft 26.4 / Java 25 environment. Compilation and in-game rendering have not been independently verified in this environment.
