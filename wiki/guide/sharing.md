---
description: Share Inventory ToDo lists in multiplayer. Send rows to a player on any server, copy and import lists via the clipboard, and keep shared team lists when the server has the mod.
---

# Sharing <Badge type="tip" text="1.3.0+" />

Inventory ToDo 1.3.0 adds three ways to share rows with other players:

| | Needs the mod on the server? | Limit |
|---|---|---|
| [Send rows to a player](#send-rows-to-a-player) | No, works on any server | 10 rows per send |
| [Copy / import via the clipboard](#copy-and-import) | No | None |
| [Shared lists](#shared-lists) | **Yes** | Set by the server (default 200 rows per list) |

Everything can be done with the mouse. The same actions are also available as [commands](/reference/commands).

## Selection mode

Click **⇄** in the footer and choose **Send / Copy...**. Each row gets a checkbox:

![Selection mode: rows ticked, footer with All, Send..., Copy, + Shared and Cancel](/images/share-select.webp)

- Click rows to tick them. **All** / **None** selects or clears everything. The footer shows how many rows are selected.
- **Send...** whispers the rows to a player (up to 10).
- **Copy** copies them to the clipboard (no limit).
- **+ Shared** copies them into a shared list, or starts a new shared list from them.
- **Cancel** (or **Esc**) leaves selection mode.

For a single row you can skip selection mode: right-click the row and pick **Send this row...** or **Copy this row**.

## Send rows to a player

Pick **Send...** and choose an online player from the list. The rows travel as whisper messages (`/msg`), so this works on **any server, even without the mod on the server**.

- Up to **10 rows** per send. With more rows selected, **Send...** is greyed out; use **Copy** instead.
  ![More than 10 rows selected: "Max 10 rows per send - use Copy"](/images/share-select-max.webp)
- The list is sent one chat line per second; a short list takes 1 or 2 lines.
- The other player's mod hides those lines and shows one message instead:

  ![Chat: "_junjun1z sent you a ToDo list (rows: 3): [Import] [Block this player]"](/images/share-received.webp)

- **Nothing is added automatically.** Clicking **[Import]** adds the rows to the recipient's personal list (even if a shared list is shown at that moment).
- Players without the mod see the raw lines, starting with a readable note that they need Inventory ToDo.
- Done ticks are not sent: the recipient starts with a fresh list.

### Blocking players

**[Block this player]** ignores lists and shared-list invites from that player from then on, without any message to them. To unblock, open the [settings](/reference/settings) and click **Blocked players**, then the name. You can also use `/invtodo block <player>` and `/invtodo unblock <player>`.

## Copy and import

**Copy** puts the selected rows on the clipboard as one line of text. Paste it anywhere: into another game, a Discord message or a guide.

To add a copied list, click **⇄ → Import from clipboard**. The panel asks for confirmation:

![Prompt: "Add to your personal list (rows: 12)?" with Add and Cancel](/images/share-import-prompt.webp)

Imported rows are always **added** to your personal list; nothing is replaced.

Items from mods you do not have, or from a different Minecraft version, are matched by their ID when possible; otherwise they show as `[Unknown item]` rows.

## Shared lists

A shared list is one list that several players see and edit together. **The server needs Inventory ToDo for this** (singleplayer and LAN worlds work too). Without it, the menus say so:

![List switcher on a server without the mod: "Shared lists: the server needs Inventory ToDo"](/images/share-no-server-mod.webp)

### Create a shared list

Click the list name in the panel header (or **⇄ → Switch list / shared lists...**) to open the list switcher, then **+ New shared list...**:

![List switcher: Personal and "+ New shared list..."](/images/share-list-menu.webp)

- **From the whole personal list** copies all your rows into the new list.
- **Empty list** starts with no rows.
- Or tick rows in selection mode and click **+ Shared** to start from just those rows.

Then enter a name (up to 32 characters, unique on the server):

![Name prompt for the new shared list](/images/share-name-prompt.webp)

Your personal list stays as it was; rows are copied. Add more rows later with **+ Shared** in selection mode or **Add to shared list...** in the row menu.

### Switch between lists

On a server with the mod, the panel has **tabs** under the header <Badge type="tip" text="1.4.0+" />: **Mine** (your personal list), **Shared** (lists you share with friends) and **Server** (lists made by the server's OPs, only when you are in one). Click a tab to show it. Click the shown Shared or Server tab again (or right-click the title) to pick another list of that kind; the tab remembers the list you used last. A red **!** on a tab means a list there got new rows. The Shared tab is there even before you have a shared list: it shows **+ New shared list...** and your open invites.

![Panel tabs: Mine, Shared, Server](/images/ops-tabs.webp)

The list switcher (title right-click on the Mine tab, or **⇄ → Switch list / shared lists...**) still shows every list. The panel and the HUD show the selected list. `/invtodo switch personal`, `switch sharelist <name>`, `switch oplist <name>` or `switch <name>` do the same.

Shared lists are only shown while you are connected to that server. Changes made while you were offline arrive when you join.

### Members and invites

A shared list has a members line under the header: `●` online, `○` offline.

![Hovering the members line: the list name, members with the owner marked](/images/share-members-tip.webp)

Click it for the members menu:

![Members menu: Invite..., Remove..., Leave..., Rename..., Transfer owner..., Disband...](/images/share-members-menu.webp)

| Action | Who |
|---|---|
| Invite... | Any member. The picker lists online players who have Inventory ToDo |
| Leave... | Any member |
| Remove..., Rename..., Transfer owner..., Disband... | The owner (and server OPs) |

The menu only shows what you can do <Badge type="tip" text="1.4.0+" />: a member who is not the owner sees **Invite...** and **Leave...**. On a [server list](/guide/admins#three-kinds-of-lists) (made by OPs) players only see the line "Server list: only OPs can change its members"; OPs get **Add player...**, **Remove...**, **Rename...**, **Leave...** and **Disband...**.

The invited player gets a chat message with **[Join]** and **[Decline]**. An invite expires after 5 minutes. Open invites also appear in the list switcher.

![Chat: "Bot invited you to the shared list 'Mine Run': [Join] [Decline]"](/images/share-invite.webp)

When the owner leaves, another member becomes the owner. When the last member leaves, the list is deleted.

### Counting together

Everyone can add, edit, tick and delete rows. Item counts are **added up over all online members**: a team goal like "512 Iron Ingots" fills up as everyone collects. Hover a row to see who has how many:

![Tooltip on a shared row: "_junjun1z: 32 / Bot: 32 (64 / 64)"](/images/share-tooltip.webp)

Each player's count includes their open container, the same as for the personal list. Players who log out stop counting until they are back.

By default nobody gets a chat message when a shared row is done. Turn on **Chat message when a shared row is done** in the [settings](/reference/settings) if you want one.

### Limits

The server decides how many shared lists each player can be in (default 10) and how many rows a list can have (default 200). See [Server settings](/reference/server-config). Server OPs can also create lists for players; see [For server OPs & map makers](/guide/admins).

## Version compatibility

Sending, copying and shared lists check a protocol number, not the mod version, so versions that speak the same protocol work together. If the server's Inventory ToDo is too old or too new for yours, the panel tells you which side to update.
