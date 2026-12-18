# Stage 19 Patch — Xray Block Picker & Keybind Persistence

## Desktop Xray block picker

When the Xray module is selected in Uranium Control, the details panel now includes a searchable block catalog. Search accepts localized display names and registry IDs. Each result shows its name, registry ID, and a visibility toggle.

WebSocket commands added:

- `search_xray_blocks` with `{ "query": "diamond" }` returns up to 120 matching blocks with `id`, `name`, `visible`, and `argb`.
- `set_xray_block` with `{ "blockId": "minecraft:diamond_ore", "visible": true }` changes the selected block filter.

Block selection is persisted in the active Minecraft profile under `xrayBlocks`, alongside module settings. Existing profile schemas remain readable; profiles without this field load with no explicit block overrides.

## Keybind persistence

Successful `set_setting` requests now immediately call `ConfigManager.saveActiveProfile()`. This makes Keybind changes written to the active profile immediately instead of relying only on the next client tick/autosave. The normal tick-based autosave remains enabled.

## Validation

- ZIP integrity and source-level checks performed.
- TypeScript/Tauri and Gradle builds were not run in this environment.
- Runtime verification is required on the user's Windows setup.
