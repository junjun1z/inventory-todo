# Changelog

All notable changes to Inventory ToDo. The newest version is at the top.
The release workflow uses the section that matches the tag as the release notes.

## [1.4.2] - 2026-12-08

### Fixed
- With **IMBlocker** installed, Chinese, Japanese and Korean text could not be typed into the panel's text fields (+ Note, row text, search, list names, server settings): IMBlocker kept the input method in English mode because it did not see a focused text field. The panel now tells IMBlocker when one of its fields has focus, and the IME candidate window opens at the panel's cursor (Minecraft 1.16.5 and newer, the versions IMBlocker supports). Without IMBlocker nothing changes. ([#1](https://github.com/junjun1z/inventory-todo/issues/1))
- Servers with the mod are more robust against modified clients: oversized row-order and item-count messages no longer stall the server tick, and the copy of a player's personal list the server keeps for OP commands is capped at 20,000 rows (all versions, including 1.7.10).

## [1.4.1] - 2026-12-07

### Added
- Setting "HUD background": Translucent gray (default) or None (no box, only the text with its shadow). In the panel settings next to the other HUD options; on 1.7.10 in the mod's config screen.

### Fixed
- Minecraft 1.8.9 - 1.12.2: with the panel or HUD shown, the screen got darker or lighter (or slightly tinted) depending on what the mouse was over, so it flickered while moving the mouse over items and blocks. Recipe viewer items (JEI) were affected too. The panel now restores the render state the way the game expects.
- Minecraft 1.8.9 - 1.12.2: the panel's frame changed color slightly while an item tooltip was shown (the tooltip left lighting on).
- Minecraft 1.7.10 - 1.12.2: the line under the first row was missing (faint lines were dropped by the alpha test).
- The share button showed a tiny, hard to read arrow on old versions; it is now drawn as two arrows on every version.
- The Shared tab without any shared list showed a row count of the personal list (e.g. "1-0/4") at the bottom right.
- HUD "Pinned lists" menu: list names like "Shared: Team B" were cut off.
- Send message: "Sending 3 rows to Alex (1 chat lines, 1 per second)" now reads "Sending to Alex (rows: 3, chat lines: 1, 1 per second)" (all 10 languages).
- English messages with counts no longer say "1 rows": copy, import, received list, new shared list, added to a list, list full, OP clear/view (counts are shown as "rows: N"; Russian, German, French, Spanish and Portuguese follow the same pattern).

## [1.4.0] - 2026-12-06

### Added
- **Commands for server OPs and map makers** (OP level 2, the server console and **command blocks**; the server needs the mod):
  - `/invtodo opadd <target> item|text|chest ...` adds rows to players' lists. `chest <x> <y> <z> [in <dimension>]` reads a container: same items are merged into one goal, a **renamed paper** becomes a text row. Options `once` (skip rows that are already there) and `silent` (no chat notice).
  - `opremove` (with `chest` the exact opposite of `opadd chest`), `opclear [done]`, `opdone` / `opundone` (tick quests, e.g. when a boss dies), `opview`.
  - `opcheck <target> item|text ... [count] [done]` counts matching rows without changing anything: one list = number of rows, a selector with several players = number of players with a match. Made for comparators and quest chains.
  - `opswitch <players> personal|sharelist <name>|oplist <name>|oplistfor <prefix> [silent]` changes the list players see.
  - `oplist create|createfor|add|kick|rename|disband|list|members`: **server lists** have no owner and are managed by OPs; players can't leave or delete them. `createfor @a Quest-` gives every player their own server list (the prefix is required; one list per player and prefix). The `oplist` commands also work on players' shared lists.
  - Targets: a player or any selector (`@a`, `@p[...]`) = their **personal list**; `sharelist <name>`, `oplist <name>`, `oplistfor <prefix> <players>`. Selectors work for everyone they can and report the players who were skipped.
  - The result is the number of rows changed (for `opcheck` the count); a result of 0 makes the command fail, so a comparator behind a command block lights up only when something changed or matched. `/execute store result` gets the number; 1.8–1.12.2 also fill the `QueryResult` stat.
- **Three kinds of lists and panel tabs**: personal list (**Mine**), shared lists made by players (**Shared**) and server lists made by OPs (**Server**). Tabs appear on servers with the mod; click the shown tab again to pick another list of that kind. The Shared tab offers "+ New shared list" even before there is one. A red **!** marks a tab whose lists got new rows. OPs can manage server lists from the panel (add players without an invite, remove, rename, disband), act as owner on shared lists they are in, and show every server list of the server (lists they are not in are grey and can be edited without joining).
- **HUD**: a header names the list (`Mine`, `Shared: Base`, `Server: Quest-Steve`). New **pinned lists**: show several lists stacked, each with its own row count and hide-done setting (panel settings; on 1.7.10 the ⇄ menu).
- **OP rows**: rows added by OP commands show a lock. By default players can't delete, edit or tick them; item rows finish by holding the items, text rows by `opdone`. Finished OP rows can be deleted.
- **Server settings in game**: `/invtodo opconfig` opens a server settings screen (switches, number fields, descriptions on hover, reset to default; all versions including 1.7.10), or `/invtodo opconfig <setting> <value>`. Settings: `requireMod` (kick players without the mod), `playersCanEdit`, `playersCanDeleteOpRows`, `playersCanEditOpRows`, `opRowsManualDone`, `deleteDoneOpRows`, `autoRemoveDoneOpRows`, `allowSendRows`, `personalList` (turn personal lists off for maps), `sharedLists`, `maxListsPerPlayer`, `maxRowsPerList`, `maxChestRows`, `hudForceServerList` (keep the player's server list on top of the HUD), `tabNameMine` / `tabNameShared` / `tabNameServer` (rename the tabs; text fields in the settings screen). `opconfig <setting> default` resets a setting. Changed values are saved in the world (`<world>/data/inventorytodo/settings.json`) and override `config/inventorytodo/server.json`, so maps keep their settings.
- **Player commands** (no OP, work on any server): `/invtodo add item <id> [count]`, `add text "<text>"`, `add chest` (the container you look at), `remove item|text|chest`, `clear [done]`, `show` (print the list in chat). They edit the list that is shown. `/invtodo switch` also takes `personal`, `sharelist <name>`, `oplist <name>` and `oplistfor <prefix>`.
- Tab completion for the new commands (except Forge 1.14–1.17.1 and Fabric 1.14–1.16.1, as before).
- **`/invtodo help` in groups**: My list, Switching lists, Shared lists, Other, and for OPs only OP: rows, OP: list management, OP: settings. One line per command; hover shows the full usage, click puts the command into the chat. `/invtodo help <group>` (e.g. `help op`, `help sharelist`) shows one group.
- Wiki: new page "For server OPs & map makers" with a quest-map walkthrough, plus the full command and server settings reference.

### Changed
- `server.json`: `enabled` is now called `sharedLists` (the old name is still read).
- `/invtodo share ...` is now `/invtodo sharelist ...` (`share` still works).
- Menus only show what you can do: players don't see rename / disband / remove on server lists or on shared lists they don't own, and row actions the server settings forbid (edit, tick, delete, send) are left out instead of being refused. The hint under the members line names only what you can do there.
- Wording: "admin" is now "OP" everywhere (settings screen, notices, wiki).

## [1.3.0] - 2026-12-01

### Added
- **Send rows to another player** — works on any server, even without the mod on the server. Tick rows in the new selection mode (or right-click a row: "Send this row...") and pick an online player. Up to 10 rows per send, delivered as whispers; the recipient's chat shows **[Import]** / **[Block this player]** and nothing is added until they click Import. Blocked players can be managed in the settings or with `/invtodo unblock`.
- **Copy / import via the clipboard** — any number of rows ("Copy" in selection mode or the row menu, "Import from clipboard" in the panel); imported rows are added to your personal list.
- **Shared lists** (when the server also has the mod) — create one from your list, from selected rows or empty, and invite players. Everyone edits, item counts are summed over all online members, hovering a row shows each player's count, a members line shows who is online, and the owner can rename, remove members, hand over ownership or disband. Switch lists from the panel header.
- **Server config** `config/inventorytodo/server.json`: `enabled` (on/off), `maxListsPerPlayer` (default 10), `maxRowsPerList` (default 200). Shared lists are stored in the world (`<world>/data/inventorytodo/`).
- **Commands** `/invtodo` (alias `/itodo`): `help`, `share create/invite/accept/decline/leave/kick/disband/owner/list`, `switch <name|personal>`, `block/unblock <player>`. On Forge 1.14–1.17.1 and Fabric 1.14–1.16.1 the commands work without tab completion.
- **Movable HUD** — while an inventory is open, drag the HUD anywhere (new HUD position "Free").
- Mixed setups keep working: players without the mod can join servers that have it, and the mod works on servers without it. Still no required dependencies (Fabric builds use Fabric API as before).

### Changed
- The HUD is on by default for new installs.
- The mod can now also be installed on servers (optional; only needed for shared lists).

### Fixed
- Minecraft 1.11.x / 1.12.x showed raw translation keys instead of text (missing `pack.mcmeta`)
- Long shared-list names no longer hide the done/total counter in the header
- Small layout fixes in the panel footer

## [1.2.1]

### Fixed
- Drag & drop from recipe viewers did nothing:
  - JEI (1.18+), EMI and REI (1.17+): dragging an item from the viewer's list or bookmarks/favorites onto the panel now adds it (JEI ghost-ingredient handler, EMI drag-drop handler, REI draggable-stack visitor; all optional)
  - NEI 1.7.10 (original and GTNH fork): an item picked up in NEI is added when it is released or clicked over the panel, instead of the click starting to edit a note
- Minecraft 1.21.6+ and 26.x: the panel's own tooltips (buttons, rows, item tooltips) were never drawn
- EMI / REI no longer draw their side panels under the to-do panel (like JEI already did)
- REI on Fabric: the item under the mouse in REI's list can be added with the add key / modifier+click again

## [1.2.0]

### Added
- Every Minecraft release from 1.8.9 to 26.3 is now supported (60+ game versions):
  - Forge 1.8.9, 1.9.x, 1.10.x, 1.11.x, 1.12–1.12.1, 1.14.4, 1.15.x, 1.16.3–1.16.4, 1.17.1, 1.18–1.18.1, 1.19–1.19.4, 1.20–1.20.6, 1.21.1–1.21.5, 1.21.8–1.21.11, 26.1.2, 26.2
  - Fabric 1.14–1.14.4, 1.15–1.15.2, 1.16–1.16.4, 1.17–1.17.1, 1.18–1.18.1, 1.19–1.19.4, 1.20–1.20.6, 1.21–1.21.10
  - NeoForge 1.20.1, 1.20.4, 1.20.6, 1.21, 1.21.3–1.21.5, 1.21.8, 1.21.10
- See the "Supported versions" table for the full list

## [1.1.0]

### Added
- Minecraft 1.12.2 (Forge), 1.16.5 (Forge, Fabric), 1.21.11 (Fabric, NeoForge) and 26.3 (Forge)

### Fixed
- 26.x: left click opened the row menu and right click / header dragging did nothing (mouse button numbering)
- 26.x: typing into notes and goal amounts did not work
- All modern versions: releasing a click on the panel could reach the inventory screen and drop the held item

## [1.0.0]

First release.

- To-do panel next to every inventory screen: notes and item goals in one list
- Live counting of goal items with automatic check-off when the goal is reached
- Add items with modifier+click, by clicking the panel with a held item, by name/ID search (English names work in every language) or by drag & drop from a recipe viewer
- Quick goal editing: mouse wheel (Shift ×16, Ctrl ×64), typing, right-click to use the current amount
- Three positions (follow inventory, left edge, free) and minimize to an icon
- HUD showing unfinished tasks, Ctrl+click to add recipe ingredients, counting open containers, per-world or shared lists, key bindings
- Optional integration with NEI (original and GTNH fork), JEI, EMI and REI — none of them are required
- Works in any modpack with any combination of mods; client-side only
- 10 languages: English, Japanese, Simplified Chinese, Traditional Chinese, Korean, Russian, German, French, Spanish, Brazilian Portuguese
- Imports lists and settings from "GTNH ToDo" automatically
