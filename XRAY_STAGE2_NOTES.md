# Xray Stage 2 — configuration foundation

Based on MinecraftClient_Xray_Stability_Stage1.

Implemented in this stage:
- Xray module settings: chunk distance (2–16), lava, water, ores, containers, spawners, outline toggle and thickness.
- Registry-backed block catalog search by translated block name or registry ID (vanilla and registered modded blocks).
- Per-block visibility / outline / ARGB style data model.
- Unsafe global RenderShape override remains disabled; enabling/disabling this stage cannot corrupt chunk render state.

Important limitation:
- This is not yet a complete visual Xray renderer. The block catalog and styles are configuration primitives; they are not yet injected into the Minecraft 26.4 chunk compilation/render pipeline.
- The current ClickGUI does not yet expose a dedicated searchable block-picker/color-picker screen.
- No Java 25 build or in-game verification was possible in this environment. Run `.\gradlew.bat clean build` before using it.
