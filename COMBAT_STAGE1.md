# Combat stage 1

- Removed `Module List` from `ClientCore` registration, as requested. The source class is retained but inactive.
- Added `CombatTargetManager`, which exposes the living entity currently under the crosshair.
- Target acquisition is deliberately limited to singleplayer and does not rotate the camera, attack, or select entities through walls.
- Added `Target HUD` to the Combat category. It displays the target name, health, and distance, with a configurable display range.
- The target manager updates on the client tick before enabled modules tick.

Next implementation stage: add a shared target-selection policy (range, entity filters, visibility and prioritization), then build the combat actions on top of it.
