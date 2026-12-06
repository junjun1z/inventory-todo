---
description: Inventory ToDo server settings. Change them in game with /invtodo opconfig or in config/inventorytodo/server.json; per-world values in <world>/data/inventorytodo/settings.json.
---

# Server settings

The mod is optional on servers. When it is installed, it adds [shared lists](/guide/sharing#shared-lists), the [OP commands](/reference/commands#op-commands) and the settings below.

## Changing settings

**In game (OP):** run `/invtodo opconfig`, or click "Server settings (OP)..." at the bottom of the panel settings. The server settings screen opens:

- Click a box to switch a setting on or off.
- Click a number or a name field, type and press Enter. An empty tab name means the translated default.
- Hover a name to see what it does and its default. The ↺ button sets the default again.

Changes apply to all players at once, no restart needed. They are saved in the world (`<world>/data/inventorytodo/settings.json`, see [In files](#changing-settings) below). Press Done or Esc to close. Players who are not OP cannot change anything (the server checks it).

![The server settings screen](/images/ops-settings.webp)

**With a command** (OPs, console, command blocks):

```
/invtodo opconfig                          shows all settings (the screen for players with the mod)
/invtodo opconfig playersCanEdit           shows one setting
/invtodo opconfig playersCanEdit false     changes it
/invtodo opconfig tabNameServer "Quests"   text settings: quotes for spaces, "" = translated default
/invtodo opconfig playersCanEdit default   any setting back to its default
```

**In files:**

| File | Meaning |
|---|---|
| `config/inventorytodo/server.json` | Defaults for every world on this server. Edit while the server is stopped |
| `<world>/data/inventorytodo/settings.json` | Values changed with `opconfig`. They override `server.json` and travel with the world, so a **map** keeps its settings when you share it |

Only the settings you change in game are written to the world file; everything else still comes from `server.json`.

::: warning Which file wins
`/invtodo opconfig` (the command and the settings screen) **always writes to `<world>/data/inventorytodo/settings.json`**, never to `server.json`. A setting in the world file **overrides** the same setting in `config/inventorytodo/server.json`, so editing `server.json` later has no effect on a setting that was changed in game. `opconfig <setting> default` also writes the mod's default into the world file. To let `server.json` decide again, stop the server and remove that setting (or the whole `settings.json`) from the world folder.
:::

## All settings

| Setting | Default | What it does |
|---|---|---|
| `requireMod` | `false` | Players without Inventory ToDo are kicked 15 seconds after joining, with a message that tells them to install it |
| `playersCanEdit` | `true` | `false`: personal lists are read-only. Players can't add, delete, edit, reorder or import rows; text rows can still be ticked. Good for maps where the list is the quest log |
| `playersCanDeleteOpRows` | `false` | Players may delete rows added by OP commands |
| `playersCanEditOpRows` | `false` | Players may change the text and goal of rows added by OP commands |
| `opRowsManualDone` | `false` | Players may tick rows added by OP commands by hand. When off, OP item rows finish only by holding the items, OP text rows only by `/invtodo opdone` |
| `deleteDoneOpRows` | `true` | Finished OP rows can always be deleted (even when the settings above say no) |
| `autoRemoveDoneOpRows` | `false` | Finished OP rows disappear by themselves |
| `allowSendRows` | `true` | Players may send rows to each other in chat |
| `personalList` | `true` | `false`: players have no personal list. The Mine tab is hidden, player commands and import refuse the personal list, OP commands with a player target fail, the HUD skips it. The rows are kept and come back when it is on again. For maps that only use server lists |
| `sharedLists` | `true` | Players can make shared lists (the Shared tab). Server lists made by OPs always work |
| `maxListsPerPlayer` | `10` | How many shared lists one player can be in (1–1000). OP commands ignore it |
| `maxRowsPerList` | `200` | How many rows a shared list can have (1–10000). OP commands ignore it |
| `maxChestRows` | `30` | Most rows one container may give after merging (1–1000). If a container has more, nothing is added |
| `hudForceServerList` | `false` | Each player's server list (the one last chosen in their Server tab, changeable with `opswitch`) is always shown at the top of the HUD, whatever the player chose. For quest maps |
| `tabNameMine` | empty | Name of the Mine tab. Empty = the translated name; text (max 12 characters) is shown to everyone as it is |
| `tabNameShared` | empty | Name of the Shared tab, the same way |
| `tabNameServer` | empty | Name of the Server tab, e.g. `Quests` (also used in the HUD header) |

If no tab is left (personal and shared lists off and the player is in no server list), the panel says "No lists on this server".

`server.json` from 1.3 used `"enabled"` for shared lists; it is still read and means the same as `sharedLists`.

## OP rows

Rows added with `/invtodo opadd` are **OP rows**. They show a small lock in the panel and follow the `...OpRows` settings above. With the defaults, a player can't remove a quest you gave them, but can clean it up once it is finished. Rows players add themselves are never affected by these settings (except `playersCanEdit`).

## Where data is stored

Shared lists and the world settings are saved in the world: `<world>/data/inventorytodo/`. They move with the world folder and are included in world backups. In singleplayer and on LAN the integrated server uses the same folder in your save.

## Things the server does not need

- Sending rows to a player and copying lists work without the mod on the server.
- Players without the mod can join a server that has it (unless you turn on `requireMod`).
- No permission plugin is needed: the OP commands use the normal operator level 2, and player commands run on each player's client.
