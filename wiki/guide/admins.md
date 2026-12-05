---
description: Inventory ToDo for server admins and map makers. Give players their own server-managed to-do list, fill it from chests and command blocks, tick quests on boss kills, and lock the settings.
---

# For server admins & map makers <Badge type="tip" text="1.4.0+" />

With Inventory ToDo on the server, operators and command blocks can write into players' lists. Use it for:

- **Adventure and quest maps**: the list becomes the quest log. Give tasks when players enter an area, tick them when the boss dies.
- **Distribution / tutorial maps**: hand every player a shopping list of items to collect.
- **Servers**: announce event goals, give new players a starter checklist, or clean up lists.

Players need the mod on their client to see the list. You can make it required with [`requireMod`](/reference/server-config#all-settings). All commands are listed in the [command reference](/reference/commands#op-commands).

## Give every player their own list

You can write into a player's personal list directly, but a better home for your quests is a **list of their own that you manage**:

```
/invtodo opshare createfor @a Quest-
```

This creates one shared list per player, named `Quest-<player>`, and switches the player's panel to it. Such a list is **server-managed**:

- It belongs to the map, not to the player. The player can't leave it, rename it, invite others or delete it.
- Rows you add with a player as the target go to this list automatically, so the player's personal notes stay untouched.
- The player can still switch back to their personal list at any time in the panel header, and use it as they like.
- It is saved in the world (`<world>/data/inventorytodo/`) and is still there after a restart, even while the player is offline.

Running `createfor` again does nothing for players who already have their list, so it is safe in a repeating command block at spawn. Players who join for the first time get theirs when they pass it.

![The player's own server-managed list](/images/ops-createfor.webp)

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

Or open the settings screen with `/invtodo opconfig`: switches and number fields, changes apply at once.

### 2. Give each player a list at spawn

Repeating, always-active command block at spawn:

```
/invtodo opshare createfor @a[distance=..10] Quest- silent
```

### 3. Fill it from a chest

Put the quest into a chest somewhere players can't reach (for example under the spawn):

- **Items** become item goals. Stacks of the same item are added up: two stacks of 32 iron = one row "Iron Ingot 0/64".
- **Renamed paper** (rename it on an anvil) becomes a text row with that name, e.g. "Defeat the Wither" or "Find a stronghold".

![A quest chest: renamed papers become text rows, items become goals](/images/ops-chest.webp)

Then add it with a pressure plate or a button and an impulse command block:

```
/invtodo opadd @p chest 120 40 -300 once
```

`once` makes sure stepping on the plate again doesn't add the quest twice. Use `in minecraft:the_nether` after the coordinates if the chest is in another dimension. To take a whole chest's quest away again (for example when a chapter ends), use `opremove` with the same chest; it removes exactly what `opadd` added.

### 4. Tick the quest when the boss dies

Item rows tick themselves when the player holds the items. Text rows are ticked by you:

```
/invtodo opdone @a[distance=..64] text "Defeat the Wither"
```

![A command block that ticks the quest](/images/ops-cmdblock.webp)

Run it from wherever your map detects the kill: a command block that tests for the boss, a datapack function or an advancement reward. The success count is the number of rows ticked, so a comparator can trigger the next step only when it actually happened.

![The quest is done](/images/ops-quest-done.webp)

### 5. More command-block ideas

| Goal | Command |
|---|---|
| Add a task when entering an area | `/invtodo opadd @p text "Explore the ruins" once` |
| Ask for items | `/invtodo opadd @p item minecraft:ender_eye 12 once` |
| Remove a task that is no longer possible | `/invtodo opremove @a text "Explore the ruins"` |
| Undo a tick (repeatable quests) | `/invtodo opundone @a text "Daily: 64 wheat"` |
| Start a new chapter | `/invtodo opclear @p done silent`, then `opadd ... chest ...` |
| One list for a whole team | `/invtodo opshare create "Red team"` + `/invtodo opshare add "Red team" @a[team=red]`, then target `shared "Red team"` |
| Check what a player has | `/invtodo opview Steve` |

Options:

- `once` — add only if the same row is not there yet.
- `silent` — no chat message for the players (by default they see "An admin added 2 row(s) to ...").

### Admin rows in the panel

Rows you add are marked with a lock. With the default settings players can't delete, edit or tick them until they are finished:

![Admin rows with a lock, the player's own note without](/images/ops-locked.webp)

## Notes

- Targets must be online and have the mod. With a selector such as `@a` the command still works for everyone else and reports who was skipped.
- The commands need operator level 2 (or a command block). The server console works too.
- Feedback goes to the sender in their language when they have the mod; the console and command blocks get English.
- Players can also edit their own list with commands (`/invtodo add`, `remove`, `clear`) without being OP.
