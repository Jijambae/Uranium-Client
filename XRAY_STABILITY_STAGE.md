# Xray Stability — Stage 1

- Detached the global `BlockBehaviour#getRenderShape` mixin.
- Removed the old implementation that replaced non-target block shapes with `INVISIBLE`.
- Xray toggle no longer mutates block render state or invalidates chunk geometry.
- The module remains restricted to an integrated singleplayer world.

This is a stability patch, not the completed Xray renderer. Ore filtering, block search,
chunk distance, lava visibility and per-block outlines require a dedicated render pipeline
and will be implemented after validating the supported Minecraft 26.4 rendering hooks.
