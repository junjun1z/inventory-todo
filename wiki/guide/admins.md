---
description: Inventory ToDo for server OPs and map makers. Give players their own server list, fill it from chests and command blocks, tick quests on boss kills, and lock the settings.
---

# For server OPs & map makers <Badge type="tip" text="1.4.0+" />

With Inventory ToDo on the server, operators and command blocks can write into players' lists. Use it for:

- **Adventure and quest maps**: the list becomes the quest log. Give tasks when players enter an area, tick them when the boss dies.
- **Distribution / tutorial maps**: hand every player a shopping list of items to collect.
- **Servers**: announce event goals, give new players a starter checklist, or clean up lists.

Players need the mod on their client to see the list. You can make it required with [`requireMod`](/reference/server-config#all-settings). All commands are listed in the [command reference](/reference/commands#op-commands).

## Three kinds of lists

| Kind | Made by | Panel tab |
|---|---|---|
| **Personal list** | everyone has one | Mine |
| **Shared list** | players, to share with friends | Shared |
| **Server list** | OPs, with `/invtodo oplist` | Server |

The panel shows a tab for each kind that is in use. The Shared tab appears when shared lists are on (also before the player has one), the Server tab when the player is in at least one server list. Click a tab to show it; click the shown Shared or Server tab again to pick another list of that kind. A red **!** on a tab means a list there got new rows. You can rename the tabs for your map (`tabNameMine`, `tabNameShared`, `tabNameServer`, e.g. `Quests`), turn the personal list off (`personalList false`) or shared lists off (`sharedLists false`); see [Server settings](/reference/server-config).

![The panel with its three tabs](/images/ops-tabs.webp)

![Members menu of a server list for an OP: Add player..., Remove..., Rename..., Leave..., Disband...](/images/ops-members-oplist.webp)

OPs can manage server lists from the panel, too: when an OP is a member, the members line offers **Add player...** (no invite needed), **Remove...**, **Rename...**, **Leave...** and **Disband...**. Players who are not OP only see an info line there; menus never show actions a player can't use. On shared lists an OP member can do everything the owner can. In the Server tab's list picker an OP can tick **Show all server lists** to see and edit every server list without joining it (lists they are not in are grey).

## Give every player their own list

You can write into a player's personal list directly, but a better home for your quests is a **server list of their own**:

```
/invtodo oplist createfor @a Quest-
```

This creates one server list per player, named `Quest-<player>`, and switches the player's panel to it. The prefix (`Quest-`) is required: it tells the lists apart, so you can give every player several lists (`Quest-`, `Daily-` …). A server list:

- belongs to the map, not to the player. The player can't leave it, rename it, invite others or delete it.
- is reached with the target `oplistfor <prefix> <players>`: `/invtodo opadd oplistfor Quest- @p text "Find the library"`. A player name or selector alone always means the **personal list**.
- leaves the player's personal notes untouched. The player can switch tabs at any time.
- is saved in the world (`<world>/data/inventorytodo/`) and is still there after a restart, even while the player is offline.

Running `createfor` again with the same prefix does nothing for players who already have their list (a player who left it is added back), so it is safe in a repeating command block at spawn. Players who join for the first time get theirs when they pass it.

![The player's own server list](/images/ops-createfor.webp)

## Walkthrough: a quest map

This example builds a small quest line: collect supplies, explore, kill the Wither.

### 1. Lock the settings

Run these once (they are saved in the world, so they come with the map when you share it):

```
/invtodo opconfig requireMod true
/invtodo opconfig playersCanEdit false
/invtodo opconfig deleteDoneOpRows true
```

- `requireMod`: players without the mod are told to install it.
- `playersCanEdit false`: players can't change the lists. Your rows are already protected by default (`playersCanDeleteOpRows`, `playersCanEditOpRows` and `opRowsManualDone` are off), this also keeps the personal list read-only.
- `deleteDoneOpRows`: finished quests can be cleaned up by the player. Use `autoRemoveDoneOpRows true` if they should disappear by themselves.
- Optional: `personalList false` if players should only see your lists, `hudForceServerList true` to keep the quest list on the HUD, `tabNameServer Quests` to name the tab.

Or open the settings screen with `/invtodo opconfig`: switches and number fields, changes apply at once.

### 2. Give each player a list at spawn

Repeating, always-active command block at spawn:

```
/invtodo oplist createfor @a[distance=..10] Quest- silent
```

### 3. Fill it from a chest

Put the quest into a chest somewhere players can't reach (for example under the spawn):

- **Items** become item goals. Stacks of the same item are added up: two stacks of 32 iron = one row "Iron Ingot 0/64".
- **Renamed paper** (rename it on an anvil) becomes a text row with that name, e.g. "Defeat the Wither" or "Find a stronghold".

![A quest chest: renamed papers become text rows, items become goals](/images/ops-chest.webp)

Then add it with a pressure plate or a button and an impulse command block:

```
/invtodo opadd oplistfor Quest- @p chest 120 40 -300 once
```

`once` makes sure stepping on the plate again doesn't add the quest twice. Use `in minecraft:the_nether` after the coordinates if the chest is in another dimension. To take a whole chest's quest away again (for example when a chapter ends), use `opremove` with the same chest; it removes exactly what `opadd` added.

### 4. Tick the quest when the boss dies

Item rows tick themselves when the player holds the items. Text rows are ticked by you:

```
/invtodo opdone oplistfor Quest- @a[distance=..64] text "Defeat the Wither"
```

![A command block that ticks the quest](/images/ops-cmdblock.webp)

Run it from wherever your map detects the kill: a command block that tests for the boss, a datapack function or an advancement reward. It fails when no row was ticked, so a comparator can trigger the next step only when it actually happened.

![The quest is done](/images/ops-quest-done.webp)

### 5. Unlock the next step when the quest is done

`opcheck` counts matching rows without changing anything, and its result drives a comparator. Put an impulse or repeating command block with this command, a comparator behind it, and the next chapter's command block behind that:

```
/invtodo opcheck oplistfor Quest- @p text "Defeat the Wither" done
```

The comparator lights up when the nearest player has finished the row. With a selector that finds several players (`@a`), the result is the number of players who have it, so you can check "everyone is done" by comparing it with the player count (for example with `execute if score`).

A quest chain then looks like this:

1. Chapter 1: `opadd oplistfor Quest- @p chest ...` (impulse, at the start)
2. Checker: `opcheck oplistfor Quest- @p text "Find the stronghold" done` → comparator
3. Chapter 2: `opadd oplistfor Quest- @p chest ... once`, and `opclear oplistfor Quest- @p done silent` to clean up.

### 6. Chapters as separate lists

Instead of one long list you can give each chapter its own server list and move the player's panel with `opswitch`:

```
/invtodo oplist createfor @p Ch2- silent
/invtodo opadd oplistfor Ch2- @p chest 120 40 -310 once silent
/invtodo opswitch @p oplistfor Ch2-
```

The player sees "Now showing: Ch2-Steve". With `hudForceServerList` on, the HUD follows to the new chapter too. `opswitch @p personal` switches back to the personal list.

### 7. More command-block ideas

| Goal | Command |
|---|---|
| Add a task when entering an area | `/invtodo opadd oplistfor Quest- @p text "Explore the ruins" once` |
| Ask for items | `/invtodo opadd oplistfor Quest- @p item minecraft:ender_eye 12 once` |
| Remove a task that is no longer possible | `/invtodo opremove oplistfor Quest- @a text "Explore the ruins"` |
| Undo a tick (repeatable quests) | `/invtodo opundone oplistfor Quest- @a text "Daily: 64 wheat"` |
| Start a new chapter | `/invtodo opclear oplistfor Quest- @p done silent`, then `opadd ... chest ...` |
| One list for a whole team | `/invtodo oplist create "Red team"` + `/invtodo oplist add "Red team" @a[team=red]`, then target `oplist "Red team"` |
| A note in a player's personal list | `/invtodo opadd Steve text "Talk to an OP"` |
| Check what a player has | `/invtodo opview Steve` |

Options:

- `once` — add only if the same row is not there yet.
- `silent` — no chat message for the players (by default they see "An OP added 2 row(s) to ...").

### OP rows in the panel

Rows you add are marked with a lock. With the default settings players can't delete, edit or tick them until they are finished. Hovering the lock shows **Locked** with what is not allowed ("Can't delete", "Can't edit"), and the row's right-click menu leaves those actions out:

![OP rows with a lock, the player's own note without](/images/ops-locked.webp)

## Notes

- Personal-list targets must be online and have the mod. With a selector such as `@a` the command still works for everyone else and reports who was skipped.
- The commands need operator level 2 (or a command block). The server console works too.
- Feedback goes to the sender in their language when they have the mod; the console and command blocks get English.
- Players can also edit their own list with commands (`/invtodo add`, `remove`, `clear`) without being OP.
- `/invtodo help op` lists all OP commands in chat; hover a line for the full usage, click it to put the command into the chat field. See [Help in chat](/reference/commands#help-in-chat).
