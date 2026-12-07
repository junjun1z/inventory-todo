---
description: Every Inventory ToDo setting with its default and choices, the settings.json and 1.7.10 config file keys, and the key bindings.
---

# Settings & key bindings

## The settings page

Click **`≡`** in the panel header. The panel turns into the settings page; **click** a value to change it, **right-click** to step backwards. Click **Close** (or `≡` again) to go back to the list. Changes are saved immediately.

![The settings page inside the panel](/images/settings.webp)

| Setting | Default | Choices | What it does |
|---|---|---|---|
| Show HUD while playing | ON | ON / OFF | Shows unfinished rows on screen while the inventory is closed. See [HUD](/guide/hud) |
| HUD position | Bottom right | Bottom right, Right, Top right, Top left, Bottom left, Free (dragged) | Where the HUD is drawn. Dragging the HUD sets Free |
| HUD hides done rows | ON | ON / OFF | Leaves finished rows out of the HUD |
| HUD rows | 6 | 3, 4, 5, 6, 8, 10, 15 | Rows on the HUD; the rest shows as "+N more" |
| HUD shows | Current list | Current list, Pinned lists | What the HUD shows <Badge type="tip" text="1.4.0+" /> |
| Pinned lists... | none | | Lists shown stacked on the HUD, with lines and hide done per list ([HUD](/guide/hud#pinned-lists)) |
| HUD background | Translucent gray | Translucent gray, None | Box behind the HUD; None shows only the text with its shadow <Badge type="tip" text="1.4.1+" /> |
| Also count the open container | ON | ON / OFF | Adds the contents of the open chest, barrel, machine... to the counts |
| List scope | This world | This world, All worlds | One list per world / server, or one list for everything |
| Add-item modifier key | Alt | Alt, Ctrl, Shift | Modifier for [modifier+click adding](/guide/adding-items#alt-click-in-your-inventory) |
| Rows shown at once | 10 | 5, 8, 10, 12, 15, 20 | Panel height in rows; longer lists scroll |
| Panel width | 160 | 120, 140, 160, 200, 240, 320 | Panel width in GUI pixels |
| Ignore NBT when counting | ON | ON / OFF | When the goal item has no NBT, items with NBT count too. See [NBT and metadata](/guide/goals#nbt-and-metadata) |
| Chat message when a shared row is done | OFF | ON / OFF | A chat line when a row of a [shared list](/guide/sharing#shared-lists) is completed <Badge type="tip" text="1.3.0+" /> |
| Blocked players | (none) | | Shows how many players are blocked. Click to open the list; click a name to unblock it <Badge type="tip" text="1.3.0+" /> |

::: tip List scope
Switching between *This world* and *All worlds* does not merge or delete anything. Each scope keeps its own list, and switching back shows the old one again.
:::

## settings.json

On Minecraft 1.8.9 and newer the settings are stored in `config/inventorytodo/settings.json`. Besides the options above it holds the panel state. You normally never need to edit it; if you do, close the game first.

| Key | Default | Meaning |
|---|---|---|
| `addModifier` | `"ALT"` | `ALT`, `CTRL` or `SHIFT` |
| `maxVisibleRows` | `10` | 3–40 |
| `panelWidth` | `160` | 120–320 |
| `ignoreDataWhenTargetHasNone` | `true` | Ignore NBT when counting |
| `countOpenContainer` | `true` | Also count the open container |
| `scope` | `"WORLD"` | `WORLD` or `GLOBAL` |
| `hudEnabled` | `true` | Show HUD while playing |
| `hudPos` | `"BOTTOM_RIGHT"` | `BOTTOM_RIGHT`, `RIGHT_CENTER`, `TOP_RIGHT`, `TOP_LEFT`, `BOTTOM_LEFT`, `FREE` |
| `hudFreeX`, `hudFreeY` | `1.0`, `0.75` | Free HUD position as a fraction (0–1) of the free space left of / above the HUD |
| `hudMaxRows` | `6` | 1–20 |
| `hudHideDone` | `true` | HUD hides done rows |
| `hudSource` | `"CURRENT"` | `CURRENT` or `PINNED` |
| `hudBackground` | `"GRAY"` | `GRAY` or `NONE` <Badge type="tip" text="1.4.1+" /> |
| `hudPins` | `[]` | Pinned lists: `id` (`personal` or a list id), `name`, `maxRows`, `hideDone` |
| `chatOnSharedDone` | `false` | Chat message when a shared row is done |
| `blocked` | `[]` | Blocked player names |
| `mode` | `"FOLLOW"` | Panel position: `FOLLOW`, `LEFT` or `FREE` |
| `freeX`, `freeY` | `4`, `30` | Panel position in free mode |
| `minimized` | `false` | Panel minimized to an icon |

## Minecraft 1.7.10

On 1.7.10 the settings live in the Forge config file `config/inventorytodo/inventorytodo.cfg` and can be edited in game under **Mods → Inventory ToDo → Config**. The panel has no `≡` button there.

| Key | Default | Meaning |
|---|---|---|
| `addModifier` | `ALT` | `ALT`, `CTRL` or `SHIFT` |
| `maxVisibleRows` | `10` | 3–40 |
| `panelWidth` | `160` | 120–320 |
| `ignoreNbtWhenTargetHasNone` | `true` | Ignore NBT when counting |
| `hudEnabled` | `true` | Show HUD while playing |
| `hudAnchor` | `BOTTOM_RIGHT` | `TOP_LEFT`, `TOP_RIGHT`, `BOTTOM_LEFT`, `BOTTOM_RIGHT` or `FREE` |
| `hudFreeX`, `hudFreeY` | `1.0`, `0.75` | Free HUD position (0 = left / top edge, 1 = right / bottom edge) |
| `hudOffsetX`, `hudOffsetY` | `4`, `4` | HUD distance from the screen edge |
| `hudMaxRows` | `6` | 1–30 |
| `hudSource` | `CURRENT` | `CURRENT` or `PINNED` (also in the ⇄ menu) |
| `hudBackground` | `GRAY` | `GRAY` or `NONE` <Badge type="tip" text="1.4.1+" /> |
| `hudPins` | (empty) | Pinned lists, set in the ⇄ menu → Pinned lists... |
| `countOpenContainer` | `true` | Also count the open container |
| `listScope` | `WORLD` | `WORLD` or `GLOBAL` |
| `chatOnSharedDone` | `false` | Chat message when a shared row is done |
| `blockedPlayers` | (empty) | Blocked player names |

## Key bindings

Both key bindings are unbound by default. Set them in **Options → Controls → Key Binds**, category *Inventory ToDo*.

| Key binding | What it does |
|---|---|
| Toggle ToDo HUD | Turns the [HUD](/guide/hud) on or off |
| Add hovered item to ToDo | Adds the item under the mouse (inventory or recipe viewer list) |

Inside the panel:

| Key | Where | |
|---|---|---|
| Enter / Esc | While editing a note, a goal or a name | Save / cancel |
| Esc | Selection mode | Leave selection mode |
| Shift + mouse wheel | Over a row | Move the row up or down |
| Mouse wheel (+ Shift / Ctrl) | Over a counter | Change the goal by 1 (16 / 64) |
| Ctrl + click | On an item icon | Add its [recipe ingredients](/guide/recipe-ingredients) |
