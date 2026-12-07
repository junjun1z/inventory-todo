<p align="center"><img src="docs/icon_128.png" alt="Inventory ToDo icon" width="128"></p>

<h1 align="center">Inventory ToDo</h1>

<p align="center">
A to-do list right next to your inventory — notes and item goals that count up as you collect. Share it with your friends.<br>
<a href="https://modrinth.com/mod/inventory-todo">Modrinth</a> ·
<a href="https://www.curseforge.com/minecraft/mc-mods/inventory-todo">CurseForge</a> ·
<a href="README.ja.md">日本語</a>
</p>

> **Works in any modpack, with any combination of mods — no required dependencies.**
> Forge, Fabric and NeoForge, from 1.7.10 to the latest versions. Recipe viewers (NEI / JEI / EMI / REI) are optional extras. (Fabric builds use Fabric API, like most Fabric mods.)

<p align="center"><img src="https://raw.githubusercontent.com/junjun1z/inventory-todo/main/docs/hero-v2.gif" alt="Inventory ToDo in action: add an item goal, change the goal with the mouse wheel, the HUD counts while you play, rows tick off" width="800"></p>

<p align="center"><img src="https://raw.githubusercontent.com/junjun1z/inventory-todo/main/docs/share-v2.gif" alt="Two players on one shared list: Alex puts iron ingots in a chest and the shared goal counts up on the HUD; hovering the row shows who brought how many" width="800"></p>

**Video:** [Watch the intro on YouTube](https://youtu.be/wbStnT5S_GQ) · [More videos on the junjun Lab channel](https://www.youtube.com/@junjun_lab)

## Features

- **Share your list with friends** — keep a shared team list ([details](#sharing-new-in-13)) where everyone's items count toward the same goal (hover a row to see who brought how many), invite friends with one click, or send rows to any player. Sending and copying work on any server; shared lists need the mod on the server too.
- **Notes and item goals in one list** — write anything, or add an item and set how many you need.
- **Live counting** — shows `[32/64]` from your inventory and ticks rows off automatically when the goal is reached.
- **Add items in seconds** — Alt+click in your inventory, click the panel while holding an item, search by name or ID (English names work in every language), or drag & drop from your recipe viewer.
- **Quick goal editing** — mouse wheel (Shift ×16, Ctrl ×64), click to type, right-click to use your current amount.
- **Out of your way** — follow the inventory, pin to the left edge, or drag anywhere; minimize to an icon with the number of open tasks.
- **HUD** — unfinished tasks on screen while you play (on by default, toggle key); drag it anywhere while the inventory is open; translucent or no background.
- **Recipe ingredients** — Ctrl+click an item's icon to add its crafting ingredients, multiplied by what you still need.
- **Counts open containers** — with a chest open, its contents count too (optional).
- **Per-world or global lists**, **key bindings**, exact item matching (metadata/NBT), **10 languages**.

### Sharing (new in 1.3)

<p align="center"><img src="docs/share-select.png" alt="Selection mode: tick rows, then Send, Copy or add them to a shared list" width="640"></p>

- **Send rows to a player** — on any server, even without the mod there. Tick rows in selection mode (or right-click a row) and pick an online player: up to 10 rows per send, delivered as whispers. The recipient clicks **[Import]** to add them (nothing is added automatically). Players can be blocked.
- **Copy / import via the clipboard** — any number of rows, as text you can paste anywhere.
- **Shared lists** — when the server also has the mod: invite players, everyone edits, item counts are summed over all online members, and hovering a row shows who has how many. Members line with online status; the owner can rename, remove members, hand over ownership or disband.
- **Commands** — `/invtodo` (alias `/itodo`): `help`, `sharelist create | invite | accept | decline | leave | kick | disband | owner | list`, `switch personal | sharelist <name> | oplist <name> | <name>`, `block` / `unblock <player>`, `show`. On Forge 1.14–1.17.1 and Fabric 1.14–1.16.1 the commands work but have no tab completion.

<p align="center"><img src="docs/share-shared-list.png" alt="A shared list: the hover shows how many each player has" width="640"></p>

### For server OPs & map makers (new in 1.4)

- **OP / command-block commands** (the server needs the mod): `/invtodo opadd <target> item|text|chest ...` adds rows (a chest's items become goals, renamed paper becomes a text row; `once`, `silent`), `opremove`, `opclear`, `opdone` / `opundone` (tick quests), `opview`, `opcheck` (count rows for comparators), `opswitch`, `oplist ...` (server lists without an owner; `createfor @a Quest-` = one server list per player, target `oplistfor Quest- @p`). Targets: a player or selector = their personal list, `sharelist <name>`, `oplist <name>`, `oplistfor <prefix> <players>`. In command blocks a command that changed nothing fails, so comparators react only to real changes.
- **Panel tabs** Mine / Shared / Server, and HUD headers with **pinned lists** (several lists stacked).
- **OP rows** show a lock; by default players can't delete, edit or tick them until they are finished.
- **Server settings in game**: `/invtodo opconfig` opens a settings screen (require the mod, read-only lists, personal lists off, OP-row rules, server list always on the HUD, tab names, limits). Saved in the world, so maps keep them.
- **Player commands** (no OP): `/invtodo add item|text|chest`, `remove`, `clear [done]`.
- Guide with a quest-map walkthrough: [For server OPs & map makers](https://junjun-lab.vercel.app/inventory-todo/guide/admins).

### Client and server

- **Client: required. Server: optional.** Without the mod on the server everything works except shared lists and the OP commands; put the same jar on the server to enable them.
- Players without the mod can join a server that has it (unless it turns on `requireMod`), and players with it can join servers without it.
- Server settings: `/invtodo opconfig` in game, or `config/inventorytodo/server.json` (12 settings, see the [wiki](https://junjun-lab.vercel.app/inventory-todo/reference/server-config)). Shared lists and in-game settings are saved in the world (`<world>/data/inventorytodo/`).

## Supported versions

<!-- support-table:start -->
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
<!-- support-table:end -->

## Optional integrations

| Mod | What you get |
| --- | --- |
| NEI (original or GTNH fork) | Modifier+click / drag & drop from the item list, recipes/usages on icon click, NEI keys over list items |
| JEI (1.18+) / EMI / REI (1.17+) | Hovered-item adding, drag & drop, recipes/usages on icon click |

## FAQ

- **Server?** Optional — only needed for shared lists. Everything else, including sending rows, works without it.
- **Modpacks?** MIT licensed: include it in any modpack, no permission needed.
- **Where is my list?** `config/inventorytodo/` (one file per world/server, plus the global list). Shared lists live on the server, in the world folder.
- **Coming from "GTNH ToDo"?** Lists and settings are imported automatically.

## For developers

| Folder | Contents |
| --- | --- |
| `mc1.7.10/` | Forge 1.7.10 (GTNH buildscript). `./gradlew build` with JDK 17+ |
| `modern/` | Forge / Fabric / NeoForge for modern versions. See `modern/BUILD.md` |
| `tools/` | Translations, icon, publishing scripts |
| `publish.json` | Which jar goes to which loader / Minecraft version |

**Releasing:** update `CHANGELOG.md`, then push a tag like `1.2.3`. GitHub Actions builds every target and publishes to GitHub Releases, Modrinth and CurseForge (`.github/workflows/release.yml`). You can also run the Release workflow by hand as a dry run.

Translations live in `tools/translations.py` — pull requests for new languages or fixes are welcome.

## License

[MIT](LICENSE)
