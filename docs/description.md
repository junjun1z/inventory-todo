# Inventory ToDo

**A to-do list right next to your inventory — share it with your friends.** Write notes, set item goals ("64 Iron Ingots", "4 Diamonds") and watch them count up automatically as you collect things. Play together on one shared list: everyone's items count toward the same goal.

> **Works in any modpack, with any combination of mods — no required dependencies.**
> Drop it into a huge kitchen-sink pack, a tech pack, a vanilla-plus pack or plain Minecraft: it just works. Recipe viewers are optional extras, never requirements. (On Fabric it uses Fabric API, like most Fabric mods.)

![Inventory ToDo in action: add an item goal, change the goal with the mouse wheel, the HUD counts while you play, rows tick off](https://raw.githubusercontent.com/junjun1z/inventory-todo/main/docs/hero-v2.gif)

![Two players on one shared list: Alex puts iron ingots in a chest and the shared goal counts up on the HUD; hovering the row shows who brought how many](https://raw.githubusercontent.com/junjun1z/inventory-todo/main/docs/share-v2.gif)

**Video:** [Watch the intro on YouTube](https://youtu.be/wbStnT5S_GQ) · [More videos on the junjun Lab channel](https://www.youtube.com/@junjun_lab)

## Features

- **Share your list with friends** — keep a shared team list where everyone's items count toward the same goal (hover a row to see who brought how many), invite friends with one click, or send rows to any player. Sending and copying work on any server; shared lists need the mod on the server too.
- **Notes and item goals in one list** — click "+ Note" to write anything, or add an item and set how many you need.
- **Live counting** — the list counts what is in your inventory and shows `[32/64]`. Rows tick themselves off (with strikethrough) when the goal is reached.
- **Add items in seconds**
  - Alt+click any item in your inventory (modifier key configurable)
  - Click the panel while holding an item (the held amount becomes the goal; nothing is used up)
  - Search by name or ID (`modid:name[:meta]`). English names always work, even when you play in another language — handy when following an English wiki or guide.
  - Drag & drop from your recipe viewer
- **Change goals quickly** — mouse wheel over the count (Shift ×16, Ctrl ×64), click to type a number, right-click to use what you have now.
- **Stays out of your way** — follows the inventory, pins to the left edge, or goes anywhere you drag it. Minimize it to a small icon that shows how many tasks are left.
- **HUD** — your unfinished tasks on screen while playing (on by default, toggled with a key). Drag it anywhere while the inventory is open; translucent or no background.
- **Recipe ingredients** — Ctrl+click an item's icon to add the ingredients of its crafting recipe, multiplied by what you still need.
- **Counts open containers too** — with a chest open, the counts include what is inside it (can be turned off).
- **Per-world or global lists** — every world and server has its own list by default; switch to one list for all worlds if you prefer.
- **For server OPs & map makers** — OPs and command blocks can put quests into players' lists (text, items or a whole chest), tick them when the boss dies, and lock the settings. *New in 1.4*
- **Key bindings** — add the hovered item with a key, toggle the HUD, and more.
- **Remembers exact items** — metadata and NBT are kept, so specific machines, circuits or named items are counted correctly. Lists are saved per world/server and survive mods being added or removed.
- **10 languages** — English, 日本語, 简体中文, 繁體中文, 한국어, Русский, Deutsch, Français, Español, Português (Brasil).

## Sharing with other players (new in 1.3)

![Selection mode: tick rows, then Send, Copy or add them to a shared list](https://raw.githubusercontent.com/junjun1z/inventory-todo/main/docs/share-select.png)

**Works on any server — even without the mod on the server:**
- **Send rows to a player** — tick rows in selection mode (or right-click a row) and pick an online player. Up to 10 rows per send; the list travels as whisper messages. The other player gets a chat message with **[Import]** — nothing is added unless they click it. Players can be blocked.
- **Copy / import via the clipboard** — copy any number of rows as text and paste them into another game, a Discord message or a guide; "Import from clipboard" adds them to your personal list.

**Shared lists — when the server also has Inventory ToDo:**
- Create a shared list from your list, from selected rows or empty, and **invite** players. Everyone in it can edit.
- Item counts are **added up over all online members**, so a team goal like "512 Iron Ingots" fills up as everyone collects. Hover a row to see who has how many.
- A members line shows who is online; the owner can rename, remove members, hand over ownership or disband the list.
- Tabs in the panel: **Mine**, **Shared** and **Server** (lists made by OPs). A red **!** shows where new rows arrived. `/invtodo switch` works too.

![A shared list: the hover shows how many each player has](https://raw.githubusercontent.com/junjun1z/inventory-todo/main/docs/share-shared-list.png)

**Commands:** `/invtodo` (alias `/itodo`) — `help`, `sharelist create | invite | accept | decline | leave | kick | disband | owner | list`, `switch personal | sharelist <name> | oplist <name> | <name>`, `block` / `unblock <player>`, `add` / `remove` / `clear` / `show`, and the OP commands below. Everything is also available with the mouse. On Forge 1.14–1.17.1 and Fabric 1.14–1.16.1 the commands work but have no tab completion.

## For server OPs & map makers (new in 1.4)

With the mod on the server, operators, the console and **command blocks** can write into players' lists:

- `/invtodo opadd <target> item|text|chest ...` — add rows. A chest is read as a quest: items become goals (same items merged), **renamed paper** becomes a text row. `once` skips rows that are already there, `silent` hides the chat notice.
- `/invtodo opdone` / `opundone` — tick quests, e.g. when a boss dies. `opremove`, `opclear`, `opview` for the rest.
- `/invtodo oplist createfor @a Quest-` — give every player **their own server list**: they can't leave or delete it, it has its own **Server** tab, and their personal list stays theirs. Write into it with the target `oplistfor Quest- @p`.
- `/invtodo opcheck ... done` — count finished rows for a comparator (quest chains); `opswitch` — change the list players see.
- `/invtodo opconfig` — server settings screen: require the mod, read-only lists, personal lists off, whether players may delete/edit/tick OP rows, auto-remove finished rows, keep the server list on the HUD, rename the tabs, limits. Saved in the world, so a map keeps them.
- Rows added by OPs show a lock; in command blocks a command that changed nothing fails, so comparators react only to real changes.

Players get commands too, no OP needed: `/invtodo add item|text|chest`, `remove`, `clear [done]`, `show`. The HUD can show several **pinned lists** at once, each with a header.

Full guide with a quest-map walkthrough: https://junjun-lab.vercel.app/inventory-todo/guide/admins

## Supported languages

The mod follows your Minecraft language setting. 10 languages are included:

| Language | In game |
|---|---|
| English (default) | English |
| Japanese | 日本語 |
| Simplified Chinese | 简体中文 |
| Traditional Chinese | 繁體中文 |
| Korean | 한국어 |
| Russian | Русский |
| German | Deutsch |
| French | Français |
| Spanish | Español |
| Brazilian Portuguese | Português (Brasil) |

## Optional integrations

None of these are required. When installed, Inventory ToDo uses them automatically:

| Mod | What you get |
| --- | --- |
| NEI (original or GTNH fork) | Modifier+click and drag & drop from the item list, recipe/usage on icon click, NEI keys (R / U) work over list items |
| JEI (1.18 and newer) | Hovered-item adding, drag & drop, recipes/usages on icon click |
| EMI | Hovered-item adding, drag & drop, recipes/usages on icon click |
| REI (1.17 and newer) | Hovered-item adding, drag & drop, recipes/usages on icon click |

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

## Client and server

- **Client:** required — this is where the panel, the HUD, sending and copying live.
- **Server:** **optional.** Without it, everything works except shared lists and the OP commands (the panel says that the server needs the mod). Install the same jar on the server to enable them.
- Mixed setups are fine: players without the mod can join a server that has it (unless you turn on `requireMod`), and players with the mod can join servers without it. No required dependencies on either side.

**For modpack makers:** you can ship it client-only as before. If your pack has a server pack, adding the jar there turns on shared lists. Server settings can be changed in game with `/invtodo opconfig` or in `config/inventorytodo/server.json`; shared lists and in-game settings are saved in the world (`<world>/data/inventorytodo/`).

## FAQ

**Do I need to install it on the server?**
No. On the server it adds shared lists and the OP / command-block commands; everything else (including sending rows to other players) works without it.

**Can I use it in my modpack?**
Yes. It is MIT licensed — include it in any modpack, public or private, no permission needed.

**Will it conflict with my other mods?**
It is designed to work with any mod setup: it only draws on top of inventory screens and doesn't change any game logic, items or recipes. On a server it only stores shared lists and its settings. If you ever find a conflict, please open an issue and it will be fixed.

**Where is my list saved?**
In `config/inventorytodo/` inside your game folder — one file per world or server, plus a global list if you use that option. Shared lists are stored on the server, in the world folder.

**I used "GTNH ToDo" before.** Your lists and settings are imported automatically on first start.

## Links

- Source code & issues: https://github.com/junjun1z/inventory-todo
- License: MIT
