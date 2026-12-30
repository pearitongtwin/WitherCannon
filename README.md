# Wither Cannon (Fabric 1.21.11)

Made by **Pearit**. All credit goes to Pearit, see [CREDITS.txt](CREDITS.txt).

One to one creation of Unstable SMP's wither cannon. I pulled the numbers from a Flashback recording of the real one ("Wither Cannon Fail #9"): 2000 blue wither skulls fired straight down in a cone.

Its a fishing rod. Right click and it fires 25 blocks above wherever you're looking.

## Download
Grab the jar from [`releases/`](releases/) and put it in your `mods` folder with Fabric API. It's server side, so vanilla clients can join.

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

## Building
`gradle build` with Java 21. The jar ends up in `build/libs/`.
