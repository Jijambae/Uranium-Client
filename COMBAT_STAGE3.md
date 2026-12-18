# Combat Stage 3

- Removed CPS Counter from module registration and source.
- Added KillAura, Aim Assist, AutoClicker and TriggerBot.
- All four automation modules explicitly require a local integrated singleplayer server.
- KillAura and Aim Assist select the nearest visible living entity within their configured range.
- AutoClicker repeats attacks only while the physical attack key is held and a living entity is under the crosshair.
- TriggerBot attacks only a living entity already under the crosshair.
- No multiplayer behavior, anti-cheat bypass, stealth, or server-side interaction is implemented.

Build with Java 25: `gradlew.bat clean build`.
