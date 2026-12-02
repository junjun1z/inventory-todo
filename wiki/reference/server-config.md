---
description: Inventory ToDo server settings in config/inventorytodo/server.json. Turn shared lists on or off and limit lists per player and rows per list.
---

# Server config

The mod is optional on servers; it only adds [shared lists](/guide/sharing#shared-lists). When it is installed, it creates `config/inventorytodo/server.json` on the first start:

```json
{
  "enabled": true,
  "maxListsPerPlayer": 10,
  "maxRowsPerList": 200
}
```

| Key | Default | Range | Meaning |
|---|---|---|---|
| `enabled` | `true` | `true` / `false` | Turns shared lists on or off. When off, players see "Shared lists are turned off on this server" |
| `maxListsPerPlayer` | `10` | 1–1000 | How many shared lists one player can be in |
| `maxRowsPerList` | `200` | 1–10000 | Maximum rows in one shared list |

Restart the server after editing the file.

## Where shared lists are stored

Shared lists are saved in the world: `<world>/data/inventorytodo/`. They move with the world folder and are included in world backups. In singleplayer and on LAN the integrated server uses the same folder in your save.

## Things the server does not need

- Sending rows to a player and copying lists work without the mod on the server.
- Players without the mod can join a server that has it.
- The server never needs a client-side mod list or permission setup. The `/invtodo` command runs on each player's client.
