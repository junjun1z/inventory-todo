---
description: All the ways to add item goals in Inventory ToDo. Alt+click, clicking the panel with a held stack, search by name or ID, a key binding, and drag & drop from JEI, EMI, REI or NEI.
---

# Adding items

There are several ways to add an item goal. Use whichever is closest at hand.

A new item row starts with a goal of one full stack (64 for most items, 16 for ender pearls, 1 for tools). If the item is already in the list, that row lights up instead of a second row being added.

## Alt+click in your inventory

Hold **Alt** and click any item in your inventory, a chest or any other open container. It is added to the list; the click does not move the item.

The modifier key can be changed to **Ctrl** or **Shift** with the **Add-item modifier key** [setting](/reference/settings). With Shift, shift-click adds items instead of moving them while the panel is shown.

## Click the panel while holding a stack

Pick up a stack with the mouse and click anywhere on the panel. The item is added and **the held amount becomes the goal** (holding 24 Glass gives a goal of 24). The stack stays in your hand; nothing is used up.

## Search by name or ID

Click **+ Item** in the footer. Type part of a name and click a result to add it.

![Item search: typing "lantern" shows matching items](/images/item-search.webp)

- **Shift+click** a result to keep the search open and add more items.
- **Enter** adds the item when there is exactly one result.
- **Right-click** the search field to clear it. **Esc** or **Close** closes the search.
- Search by ID: `modid:name`, for example `minecraft:lantern`. On versions with metadata (1.12.2 and older) add it: `modid:name:meta`.
- **English names always work**, even when you play in another language. This helps when you follow an English wiki or guide.

## Key binding

The key binding **Add hovered item to ToDo** adds the item under the mouse cursor, in your inventory or in a recipe viewer's list. It has no key by default; set one in **Options → Controls → Key Binds** under *Inventory ToDo*.

## From a recipe viewer

With a recipe viewer installed you can:

- **drag & drop** an item from its item list (or bookmarks / favorites) onto the panel,
- **Alt+click** an item in its list (the same modifier as in your inventory),
- use the **Add hovered item** key over its list.

![JEI next to the panel: an item from the JEI list was added](/images/jei.webp)

| Recipe viewer | Supported |
|---|---|
| NEI (original and the GTNH fork), 1.7.10 | Modifier+click, drag & drop, R / U keys work over list items |
| JEI 1.18 and newer | Hovered-item adding, drag & drop |
| EMI | Hovered-item adding, drag & drop |
| REI 1.17 and newer | Hovered-item adding, drag & drop |

The panel also works the other way round: **left-click** an item row's icon to open its recipes, **right-click** it for its usages (with a recipe viewer installed).

![NEI on GregTech: New Horizons with the ToDo panel](/images/nei-gtnh.webp)

## Exact items

Rows remember the exact item, including metadata and NBT. A specific machine, circuit or named item is counted correctly. When the goal item has no NBT, items with NBT still count by default; see **Ignore NBT when counting** in the [settings](/reference/settings).
