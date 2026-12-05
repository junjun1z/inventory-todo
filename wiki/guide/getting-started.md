---
description: How to install Inventory ToDo on the client and, optionally, on a server. Which file to download, what Fabric needs, and where lists are saved.
---

# Installation

## Client (required)

1. Download the file for your Minecraft version and loader from [Modrinth](https://modrinth.com/mod/inventory-todo) or [CurseForge](https://www.curseforge.com/minecraft/mc-mods/inventory-todo). The [supported versions](/reference/versions) page lists every version and loader.
2. Put the jar into the `mods` folder of your game instance.
3. On **Fabric**, also install [Fabric API](https://modrinth.com/mod/fabric-api) (most Fabric packs already have it). Forge and NeoForge need nothing else.
4. Start the game and open your inventory. The ToDo panel appears on the left.

That is all. Recipe viewers (NEI / JEI / EMI / REI) are optional; when one is installed, Inventory ToDo uses it automatically.

::: tip Forge jar on NeoForge
For Minecraft 1.20 and 1.20.1 the Forge jar also works on NeoForge (the store pages list it for both loaders). For newer versions there are separate NeoForge jars.
:::

## Server (optional)

Everything works **without** the mod on the server, including [sending rows to other players](./sharing#send-rows-to-a-player) and copying lists. The server only needs the mod for [shared lists](./sharing#shared-lists).

To enable shared lists, put the **same jar** into the server's `mods` folder (Fabric servers also need Fabric API). Shared lists also work in singleplayer and on LAN worlds, where the integrated server runs the mod for you.

Mixed setups are fine:

| Server | Client | What works |
|---|---|---|
| without the mod | with the mod | Everything except shared lists |
| with the mod | with the mod | Everything, including shared lists |
| with the mod | without the mod | The player can join and play normally (no panel, of course), unless the server turns on `requireMod` |

Server settings can be changed in game with `/invtodo opconfig` or in `config/inventorytodo/server.json`. See [Server settings](/reference/server-config) and [For server admins & map makers](/guide/admins).

## Modpacks

Inventory ToDo is MIT licensed: include it in any modpack, public or private, no permission needed. You can ship it client-only. If your pack has a server pack, adding the jar there turns on shared lists.

## Where your lists are saved

| What | Where |
|---|---|
| Your lists | `config/inventorytodo/lists/`, one file per world or server, plus `global.json` for the "All worlds" scope |
| Settings (1.8.9 and newer) | `config/inventorytodo/settings.json` |
| Settings (1.7.10) | `config/inventorytodo/inventorytodo.cfg` |
| Shared lists | On the server, in `<world>/data/inventorytodo/` |

Lists survive mods being added or removed: an item whose mod is gone shows as `[Unknown item]` instead of breaking the list.

::: info Coming from "GTNH ToDo"?
Inventory ToDo is the successor of GTNH ToDo. Your lists and settings are imported automatically on the first start.
:::

## Next steps

- [The panel](./panel): what every button does
- [Adding items](./adding-items)
