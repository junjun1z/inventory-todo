---
description: Minecraft versions and mod loaders supported by Inventory ToDo (Forge, Fabric, NeoForge, 1.7.10 to 26.3) and the optional recipe viewer integrations.
---

# Supported versions

Inventory ToDo supports every Minecraft release from **1.7.10 to 26.3**: Forge, Fabric and NeoForge where the loader exists for that version. Download the file that matches your version and loader from [Modrinth](https://modrinth.com/mod/inventory-todo) or [CurseForge](https://www.curseforge.com/minecraft/mc-mods/inventory-todo).

- **No required dependencies.** The Fabric builds use [Fabric API](https://modrinth.com/mod/fabric-api), like most Fabric mods.
- The same jar works on the client and on the server. The server side is [optional](/guide/getting-started#server-optional).
- For 1.20 and 1.20.1 the Forge jar also runs on NeoForge.

| Minecraft | Loaders |
| --- | --- |
| 26.3 | Forge, NeoForge, Fabric |
| 26.2 | Forge, NeoForge, Fabric |
| 26.1.2 | Forge, NeoForge, Fabric |
| 26.1.1 | NeoForge, Fabric |
| 26.1 | NeoForge, Fabric |
| 1.21.11 | Forge, NeoForge, Fabric |
| 1.21.10 | Forge, NeoForge, Fabric |
| 1.21.9 | Forge, Fabric |
| 1.21.8 | Forge, NeoForge, Fabric |
| 1.21.7 | Fabric |
| 1.21.6 | Fabric |
| 1.21.5 | Forge, NeoForge, Fabric |
| 1.21.4 | Forge, NeoForge, Fabric |
| 1.21.3 | Forge, NeoForge, Fabric |
| 1.21.2 | Fabric |
| 1.21.1 | Forge, NeoForge, Fabric |
| 1.21 | NeoForge, Fabric |
| 1.20.6 | Forge, NeoForge, Fabric |
| 1.20.5 | Fabric |
| 1.20.4 | Forge, NeoForge, Fabric |
| 1.20.3 | Forge, Fabric |
| 1.20.2 | Forge, Fabric |
| 1.20.1 | Forge, NeoForge, Fabric |
| 1.20 | Forge, NeoForge, Fabric |
| 1.19.4 | Forge, Fabric |
| 1.19.3 | Forge, Fabric |
| 1.19.2 | Forge, Fabric |
| 1.19.1 | Forge, Fabric |
| 1.19 | Forge, Fabric |
| 1.18.2 | Forge, Fabric |
| 1.18.1 | Forge, Fabric |
| 1.18 | Forge, Fabric |
| 1.17.1 | Forge, Fabric |
| 1.17 | Fabric |
| 1.16.5 | Forge, Fabric |
| 1.16.4 | Forge, Fabric |
| 1.16.3 | Forge, Fabric |
| 1.16.2 | Fabric |
| 1.16.1 | Fabric |
| 1.16 | Fabric |
| 1.15.2 | Forge, Fabric |
| 1.15.1 | Forge, Fabric |
| 1.15 | Fabric |
| 1.14.4 | Forge, Fabric |
| 1.14.3 | Fabric |
| 1.14.2 | Fabric |
| 1.14.1 | Fabric |
| 1.14 | Fabric |
| 1.12.2 | Forge |
| 1.12.1 | Forge |
| 1.12 | Forge |
| 1.11.2 | Forge |
| 1.11 | Forge |
| 1.10.2 | Forge |
| 1.10 | Forge |
| 1.9.4 | Forge |
| 1.9 | Forge |
| 1.8.9 | Forge |
| 1.7.10 | Forge |

## Optional integrations

None of these are required. When one is installed, Inventory ToDo uses it automatically.

| Mod | What you get |
|---|---|
| NEI (original or the GTNH fork) | Modifier+click and drag & drop from the item list, recipes / usages on icon click, NEI keys (R / U) work over list items |
| JEI (1.18 and newer) | Hovered-item adding, drag & drop, recipes / usages on icon click |
| EMI | Hovered-item adding, drag & drop, recipes / usages on icon click |
| REI (1.17 and newer) | Hovered-item adding, drag & drop, recipes / usages on icon click |

See [Adding items](/guide/adding-items#from-a-recipe-viewer).

## Version differences

- **1.7.10:** settings are in *Mods → Inventory ToDo → Config* instead of the panel's settings page; no "HUD hides done rows" option. See [Settings](/reference/settings#minecraft-1-7-10).
- **Forge 1.14–1.17.1 and Fabric 1.14–1.16.1:** the `/invtodo` command works without tab completion.
- **1.12.2 and older:** item IDs can carry metadata, so search accepts `modid:name:meta`.
