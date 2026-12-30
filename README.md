# Unstable Wither Cannon

Made by **Pearit**. All credit goes to Pearit, see [CREDITS.txt](CREDITS.txt).

One to one creation of Unstable SMP's wither cannon. I pulled the numbers from a Flashback recording of the real one ("Wither Cannon Fail #9"): 2000 blue wither skulls fired straight down in a cone.

It's a fishing rod. Right click and it fires 25 blocks above wherever you're looking.

This mod is server side, you do not need to have a Fabric Client or have the mod installed to join a server with this.

Download on [Github](https://github.com/pearitongtwin/WitherCannon) & [Modrinth](https://modrinth.com/plugin/unstable-smp-withercannon).

## Fabric API
Fabric API is required for this mod to work. You can download it [here](https://modrinth.com/mod/fabric-api).

## Commands
All op only. `/wcannon` works too.

- `/withercannon give [player]` gives you the rod
- `/withercannon fire [count]`
- `/withercannon launch <target|feet|above> [height]` where your shots come from
- `/withercannon mode <normal|magazine>` (or press F while holding the rod)
- `/withercannon mag <add|undo|remove|clear|list|start|stop|delay|loop|target>`
- `/withercannon count`, `cooldown`, `reload`, `status`, `credits`

### Magazine mode
Press F with the rod to switch to magazine mode. Shift + right click to set spots, then right click to start. It fires spot 1, waits 5 seconds, fires spot 2, and so on.

`/withercannon mag target <player> [height]` makes every magazine shot go above that player instead.

Your own skulls can't hurt you. Settings are in `config/withercannon.properties`.

# Building from source
Requirements:
 - JDK 25

## Linux/macOS
 - Builds all versions of the mod: `./gradlew build`
 - Builds one version of the mod: `./gradlew :mc-<version>:build`

Example:
 - `./gradlew :mc-1.21.11:build` builds the mod for Minecraft 1.21.11

## Windows
 - Builds all versions of the mod: `.\gradlew.bat build`
 - Builds one version of the mod: `.\gradlew.bat :mc-<version>:build`

Example:
 - `.\gradlew.bat :mc-1.21.11:build` builds the mod for Minecraft 1.21.11

The jars are in `versions/<version>/build/libs`.
