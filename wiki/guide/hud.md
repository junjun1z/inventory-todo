---
description: The Inventory ToDo HUD shows your unfinished rows on screen while you play. Turn it on or off, move it by dragging, and choose position and row count.
---

# HUD

The HUD shows your unfinished rows in a corner of the screen while you play, so you can see what is still missing without opening the inventory.

![The HUD in the top right corner while playing: Glass 7/24, Iron Ingot 21/32 and more](/images/hud.webp)

- **On by default** <Badge type="tip" text="1.3.0+" /> (before 1.3.0 it started off).
- Turn it on or off with the **`H`** button in the panel header, the **Show HUD while playing** setting, or the key binding **Toggle ToDo HUD** (no key by default; set one in *Options → Controls → Key Binds*).
- When there is nothing left to show (every row done and **HUD hides done rows** on), the HUD disappears.
- The HUD shows the same list as the panel, including a [shared list](./sharing#shared-lists) when one is selected.
- A small header names the list <Badge type="tip" text="1.4.0+" />: `Mine`, `Shared: Base` or `Server: Quest-Steve` (the tab names follow the server's [tab name settings](/reference/server-config#all-settings)), with the number of finished rows.

## Pinned lists <Badge type="tip" text="1.4.0+" />

Instead of the list shown in the panel, the HUD can show **several lists at once**, stacked, each with its own header:

1. Open the panel settings (on 1.7.10: the **⇄** button).
2. Click **Pinned lists...** and tick the lists you want: your personal list, shared lists, server lists.
3. Each pinned list has its own **lines** (how many rows) and **hide done** setting; click them in the same menu.
4. **HUD shows** switches between **Current list** (the default) and **Pinned lists**. Pinning a list switches it to Pinned lists.

Lists you leave, or that the server turns off, drop out of the HUD by themselves.

![The HUD with a server list on top and two pinned lists](/images/hud-pinned.webp)

On quest maps the server can keep the player's server list on top of the HUD (`hudForceServerList`); your pinned lists are then shown below it.

## Moving the HUD <Badge type="tip" text="1.3.0+" />

While an inventory is open, the HUD is drawn as a dotted frame labelled **HUD - drag to move**. Drag the frame anywhere. The position is saved as **Free (dragged)** and keeps its place relative to the screen edges when the window size changes.

![The HUD frame "HUD - drag to move" while the inventory is open](/images/hud-drag.webp)

To put it back into a corner, pick another **HUD position** in the settings.

## HUD settings

| Setting | Default | Choices |
|---|---|---|
| Show HUD while playing | ON | ON / OFF |
| HUD position | Bottom right | Bottom right, Right, Top right, Top left, Bottom left, Free (dragged) |
| HUD hides done rows | ON | ON / OFF |
| HUD rows | 6 | 3, 4, 5, 6, 8, 10, 15. More rows show as "+N more" |
| HUD shows | Current list | Current list / Pinned lists |
| Pinned lists... | none | Lists to show, with lines and hide done per list |
| HUD background <Badge type="tip" text="1.4.1+" /> | Translucent gray | Translucent gray / None (no box, only the text with its shadow) |

See [Settings](/reference/settings) for all options. On 1.7.10 the positions are the four corners and Free, and there is no "hides done rows" option. The HUD background is `hudBackground` in the mod's config screen.
