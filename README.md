# Carto-BAg

**Cartographer's Bag** is a Fabric mod for Minecraft Java Edition 26.4.1. Wear a satchel over your armor, chart the terrain as you travel and print a section of your atlas onto a vanilla map to give to another player.

[Рецепты и руководство на русском языке](README.ru.md) · [Report a bug](https://github.com/d3bccq/Carto-BAg/issues)

## Getting started

Install version **0.8.0** and Fabric API on the client and server. Use Java 25, Fabric Loader 0.20.1 or newer and Fabric API 0.170.1 or newer for Minecraft 26.4.1.

1. Craft the bag with six pieces of leather across the top and bottom rows. Put a compass, a book and a glow ink sac in the middle row, from left to right. In Creative, search for **Cartographer's Satchel**.
2. Ctrl + left-click the bag in your inventory. It has its own slot, leaving the chest slot free for armor or elytra.
3. Ctrl + left-click paper to load it. One sheet charts 128 new chunks. Revisiting mapped areas is free.
4. Press **M** to open the scroll. Drag to pan, scroll to zoom and right-click to center the map on yourself.
5. Choose a scale from 1:1 to 1:16, then left-click a grid square in print mode. A filled map costs eight whole sheets and needs a free inventory slot.

## Upgrades

Install an upgrade with Ctrl + left-click in your inventory or right-click the air while holding it.

| Item | Effect |
| --- | --- |
| Cartographer's Pencil | Draw routes and choose which strokes to include on future paper maps. |
| Cartographer's Flag | Place up to 64 named markers per dimension. A new marker costs one XP level in Survival. |
| Nether Patch and End Patch | Unlock surveying and a distinct scroll frame in the corresponding dimension. |
| Paper Stack | Add 64 sheets of capacity per upgrade, up to 256 sheets. |
| Odometer | View the bag's recorded chunk count and progress through six ranks. |

Terrain is stored locally per world or server in the game's `cartobag` directory. Bags share this terrain on the same client. Paper, installed upgrades, markers and mileage travel with the bag. The odometer counts new surveys from 0.8.0 onward, including those made before installing the patch.

## Build on Windows

The [PowerShell build script](build.ps1) uses the libraries in a local Minecraft installation. Install JDK 25, launch the Fabric 0.20.1 profile for Minecraft 26.4.1 once, and put `fabric-api-0.170.1-26.4.1.jar` in that installation's `mods` folder. Set `JAVA_HOME` to your JDK directory and run the following from the repository root.

```powershell
.\build.ps1
```

Use `-Minecraft` to specify a game folder other than `%APPDATA%\.minecraft` or `-JavaHome` to specify the JDK directory. The script writes `cartobag-0.8.0-mc26.4.1.jar` to the repository root. Copy it into `mods` with the game closed and remove older versions of the mod.

All textures are included. Running `node textures.cjs` is optional and overwrites the generated PNGs.

## Reporting issues

Please include the mod version, game version, loader version, dimension and steps to reproduce. If a log is relevant, remove personal information before posting it.

---

*meow*
