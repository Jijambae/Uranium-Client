# Combat Stage 4

## Target HUD range and target acquisition
- Default Target HUD range increased to 20 blocks; configurable up to 50 blocks.
- Target HUD no longer relies on Minecraft's vanilla `hitResult`, whose normal entity pick distance is much shorter.
- A shared view-direction scan selects a living entity within a 12-degree cone, within range, and with line of sight.
- Existing KillAura, Aim Assist, AutoClicker and TriggerBot implementations are preserved.
- CPS Counter remains removed.
- Automated combat remains restricted to singleplayer.

## Build
Run `gradlew.bat clean build` using JDK 25.
