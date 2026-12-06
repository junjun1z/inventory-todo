---
description: The Inventory ToDo panel explained. Header buttons, note rows and item rows, checking rows off, deleting, reordering and the right-click row menu.
---

# The panel

The panel opens next to every inventory screen: your inventory, chests, furnaces, crafting tables and the GUIs of other mods.

![The ToDo panel: header with buttons, note and item rows with counters, + Note and + Item at the bottom](/images/panel.webp)

## Header

The header shows the list name and `done/total` (for example `ToDo 1/8`). The buttons on the right:

| Button | What it does |
|---|---|
| `?` | Hover for a short how-to |
| `≡` | Opens the [settings page](/reference/settings) inside the panel (click again or **Close** to go back) |
| `H` | Turns the [HUD](./hud) on or off |
| `F` / `L` / `M` | Panel position: **F**ollow inventory, pinned to the **L**eft edge, or free (**M**oved). Click to cycle. See [Panel position](./positions) |
| `_` | Minimizes the panel to a small icon |

Drag the header to move the panel. Click the list name (without dragging) to open the list switcher for [shared lists](./sharing#shared-lists).

::: info 1.7.10
On Minecraft 1.7.10 the header has no `≡` button: the settings are in **Mods → Inventory ToDo → Config**. See [Settings](/reference/settings#minecraft-1-7-10).
:::

## Rows

There are two kinds of rows:

- **Note rows** hold any text. Click **+ Note**, type, and press **Enter** to save (**Esc** cancels). Click the text later to edit it.
- **Item rows** show the item's icon, its name and a counter `[have/goal]`. Add them with **+ Item** or one of the other ways in [Adding items](./adding-items).

The counter colour tells you how far along you are: red for nothing yet, yellow for partly there, green when the goal is reached.

Every row has:

- a **checkbox** on the left. Item rows tick themselves when the goal is reached; you can also tick any row by hand. Done rows are struck through.
- a **×** on the right that deletes the row.

**Shift + mouse wheel** over a row moves it up or down. When the list is longer than the panel, the normal mouse wheel scrolls (unless the mouse is over a counter, where it [changes the goal](./goals)).

## Row menu

Right-click a row for more actions:

![Right-click menu of an item row: Add ingredients, Goal = amount I have, Toggle done, Edit text, Move up, Move down, Delete](/images/row-menu.webp)

| Action | |
|---|---|
| Add ingredients | Item rows: adds the crafting ingredients of this item. See [Recipe ingredients](./recipe-ingredients) |
| Show recipes / Show usages | Opens the recipe viewer for this item (only with a recipe viewer installed) |
| Goal = amount I have | Item rows: sets the goal to what you have now |
| Toggle done | Ticks or unticks the row |
| Edit text | Edits the note. On an item row this sets your own label instead of the item name |
| Move up / Move down | Reorders the row |
| Send this row... / Copy this row | Sends or copies just this row. See [Sharing](./sharing) <Badge type="tip" text="1.3.0+" /> |
| Add to shared list... | Copies the row into one of your shared lists (only when the server has the mod) <Badge type="tip" text="1.3.0+" /> |

The menu only lists what you can do with that row <Badge type="tip" text="1.4.0+" />. On a server with Inventory ToDo, actions the [server settings](/reference/server-config) don't allow are left out instead of being refused after a click. For example, a locked row added by an OP has no Edit text, Toggle done or Delete:

![Menu of a locked OP row: Add ingredients, Move down, Send this row..., Copy this row, Add to shared list...](/images/ops-menu-locked.webp)
| Delete | Removes the row |

## Footer

- **+ Note** adds a note row and starts editing it.
- **+ Item** opens the [item search](./adding-items#search-by-name-or-id).
- **⇄** <Badge type="tip" text="1.3.0+" /> opens the sharing menu: **Send / Copy...**, **Import from clipboard** and **Switch list / shared lists...**. See [Sharing](./sharing).

Short messages (for example "Added ingredients for Lantern") appear just above the footer.

## Which list is shown

By default every world and every server has its own list. You can switch to one list for all worlds with the **List scope** setting. See [Settings](/reference/settings).
