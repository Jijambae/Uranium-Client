# Xray Stage 5 — stable chunk cache

- Scans loaded chunks independently, across the full build height.
- Publishes a chunk's matches only after that chunk has been fully scanned, preventing outlines from appearing/disappearing during a partial scan.
- Completed chunks are cached and are not rescanned on every tick.
- Moving within a chunk no longer resets the scanner or clears prior results.
- Newly entered, loaded chunks are discovered automatically while Xray remains enabled.
- Cached results are retained while their chunk remains inside the configured radius and removed after leaving that radius.
- Distances are recalculated from the player's current position for display and nearest-target ordering.
- Increased the per-frame outline cap to 512 to reduce the impression that results disappear when more than 96 blocks are found.

This change does not alter chunk meshes or block render shapes. It keeps the existing through-wall gizmo outline renderer.
