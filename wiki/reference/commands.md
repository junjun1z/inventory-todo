---
description: Inventory ToDo chat commands. /invtodo (alias /itodo) for players, and OP / command-block commands for server admins and map makers.
---

# Commands

Inventory ToDo has one command, **`/invtodo`**, with the short alias **`/itodo`**. There are three groups:

- [Player commands](#player-commands): edit the list you see. Client-side, no OP needed, work on any server.
- [Sharing commands](#sharing-commands): shared lists, switching lists, blocking players.
- [OP commands](#op-commands): change other players' lists and the server settings. For operators and command blocks; the server needs the mod.

Tab completion works on every version except Forge 1.14–1.17.1 and Fabric 1.14–1.16.1, where the commands work without it.

## Player commands

These act on the list shown in your panel (your personal list or the shared list you switched to).

| Command | What it does |
|---|---|
| `/invtodo add item <id> [count]` | Adds an item row. `count` is the goal (default 1) |
| `/invtodo add text "<text>"` | Adds a text row |
| `/invtodo add chest` | Adds the contents of the container you are looking at (see below) |
| `/invtodo remove item <id> [count]` | Removes matching item rows (`count` = at most this many rows, from the bottom) |
| `/invtodo remove text "<text>" [count]` | Removes matching text rows |
| `/invtodo remove chest` | Removes exactly the rows `add chest` would add for that container |
| `/invtodo clear` | Removes all rows |
| `/invtodo clear done` | Removes only the finished rows |

Item ids use the `/give` syntax of your Minecraft version, data included:

```
/invtodo add item minecraft:iron_ingot 64
/invtodo add item minecraft:diamond_sword{Damage:0}        (1.13 – 1.20.4)
/invtodo add item minecraft:paper[custom_name="Map"]       (1.20.5 and newer)
/invtodo add item minecraft:wool:14 16                     (1.7.10 – 1.12.2: id:meta)
```

`remove item minecraft:diamond_sword` without data removes every diamond sword row; with data only the rows with exactly that data.

**`add chest`**: same items are merged into one row with the total as the goal, and a **renamed paper** becomes a text row with the paper's name. With the mod on the server, the server reads the container you look at (up to 10 blocks away). Without it, open the container once first: the mod remembers what was inside.

If the server turned off editing (`playersCanEdit`), these commands are refused on your personal list. Rows added by an OP are protected; see [Server settings](/reference/server-config).

## Sharing commands

| Command | What it does |
|---|---|
| `/invtodo help` | Lists the commands (also `/invtodo` alone) |
| `/invtodo share create <name>` | New shared list from your whole personal list |
| `/invtodo share invite <player>` | Invites a player to the shared list that is shown |
| `/invtodo share accept` | Accepts the latest invite |
| `/invtodo share decline` | Declines the latest invite |
| `/invtodo share leave` | Leaves the shared list that is shown |
| `/invtodo share kick <player>` | Removes a member (owner only) |
| `/invtodo share disband` | Deletes the shared list that is shown, for everyone (owner only) |
| `/invtodo share owner <player>` | Makes another member the owner (owner only) |
| `/invtodo share list` | Your shared lists and their members (`*` = owner, green = online) |
| `/invtodo switch <name>` | Shows another list in the panel and HUD. `personal` = your personal list |
| `/invtodo block <player>` | Ignores lists and invites from a player |
| `/invtodo unblock <player>` | Stops ignoring a player |

- The `share` and `switch` commands need the mod on the server. Without it they are hidden from the help.
- Put names that contain spaces in quotes: `/invtodo switch "Team Base"`.
- `invite`, `leave`, `kick`, `disband` and `owner` act on the shared list that is currently shown.
- There are no commands for sending or copying rows; use the panel for those.

## OP commands

For operators (permission level 2), the server console and **command blocks**. The server needs Inventory ToDo. For a step-by-step example, see [For server admins & map makers](/guide/admins).

| Command | What it does |
|---|---|
| `/invtodo opadd <target> item <id> [count] [once] [silent]` | Adds an item row (`count` = goal, default 1) |
| `/invtodo opadd <target> text "<text>" [once] [silent]` | Adds a text row |
| `/invtodo opadd <target> chest <x> <y> <z> [in <dimension>] [once] [silent]` | Adds the contents of a container (merged like `add chest`, renamed paper = text row) |
| `/invtodo opremove <target> item\|text ... [count] [silent]` | Removes matching rows |
| `/invtodo opremove <target> chest <x> <y> <z> [in <dimension>] [silent]` | Exact opposite of `opadd ... chest` with the same container |
| `/invtodo opclear <target> [done] [silent]` | Removes all rows, or only the finished ones |
| `/invtodo opdone <target> item\|text ... [silent]` | Marks matching rows as done (quests) |
| `/invtodo opundone <target> item\|text ... [silent]` | Marks them as not done again |
| `/invtodo opview <target>` | Shows the list in chat |
| `/invtodo opshare create <name> [owner]` | New shared list. Without an owner it is **server-managed** (members can't leave or invite) |
| `/invtodo opshare createfor <players> [prefix]` | One server-managed list per player, named `<prefix><player>` (default prefix `ToDo-`) |
| `/invtodo opshare add <name> <players> [silent]` | Adds players to a shared list |
| `/invtodo opshare kick <name> <players>` | Removes players from a shared list |
| `/invtodo opshare owner <name> <player>` | Gives the list an owner (a server-managed list becomes a normal list) |
| `/invtodo opshare disband <name>` | Deletes a shared list |
| `/invtodo opshare list` | All shared lists on the server |
| `/invtodo opshare members <name>` | Members of a list |
| `/invtodo opconfig` | Opens the server settings page in the panel (1.7.10: settings in chat with buttons) |
| `/invtodo opconfig <setting> [value]` | Shows or changes one setting, see [Server settings](/reference/server-config) |

### Targets

`<target>` is one of:

- a player name: `Steve`
- a selector: `@a`, `@p`, `@a[team=red]`, `@r` …
- `shared <list name>`: a shared list, e.g. `shared "Team Base"`

For a player, the rows go to their **own list made by `opshare createfor`** if they have one, otherwise to their personal list. Players must be online and have the mod; with a selector the command still works for the others and reports the players it skipped.

### Options

| Option | Meaning |
|---|---|
| `once` | Adds nothing if the same row is already in the list. Safe for repeating command blocks and re-entering an area |
| `silent` | No chat message for the players. Feedback for the sender is still shown |
| `in <dimension>` | Container in another dimension, e.g. `in minecraft:the_nether`. Default: the sender's dimension |
| `done` (opclear) | Only finished rows |

Coordinates can be relative to the sender (`~ ~-1 ~`), like in vanilla commands.

### Rows added by OP commands

Rows added with `opadd` are **admin rows** and show a lock. By default players can't delete, edit or tick them: item rows finish when the player holds the items, text rows when you run `opdone`. Finished admin rows can be deleted. All of this can be changed in the [server settings](/reference/server-config).

### Command blocks

Every OP command works in command blocks. The **success count** is the number of rows that changed (0 = nothing happened), so a comparator behind the block lights up only when something was added, removed or ticked. On 1.8–1.12.2 the number is also available as the `QueryResult` stat.

```
/invtodo opadd @p text "Find the hidden library" once
/invtodo opdone @a[distance=..30] text "Defeat the Wither"
/invtodo opadd @p chest ~ ~-2 ~ once
```
