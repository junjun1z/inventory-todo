---
description: Inventory ToDo chat commands. /invtodo (alias /itodo) for shared lists, switching lists and blocking players.
---

# Commands

Inventory ToDo has one client-side command, **`/invtodo`**, with the short alias **`/itodo`**. Everything it does is also possible with the mouse; see [Sharing](/guide/sharing).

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

Notes:

- The `share` and `switch` commands need the mod on the server. Without it they are hidden from the help.
- Put names that contain spaces in quotes: `/invtodo switch "Team Base"`.
- `invite`, `leave`, `kick`, `disband` and `owner` act on the shared list that is currently shown. Switch to it first with `/invtodo switch <name>`.
- Commands are client-side: they work for every player who has the mod, and need no operator permission.
- On Forge 1.14–1.17.1 and Fabric 1.14–1.16.1 the commands work but have no tab completion.

There are no commands for sending, copying or importing rows; use the panel for those.
