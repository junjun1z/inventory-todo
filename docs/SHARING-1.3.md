# Inventory ToDo 1.3.0 — sharing (spec + design)

Agreed with the user on 2026-11-29/30. Branch: `feature-1.3`. Do not push, tag or publish until the user says so.

## Spec (agreed, do not change without asking)

General
- No required dependencies stays the rule. Server without the mod: personal list + "send" work, shared-list UI says
  "the server needs Inventory ToDo" and is disabled. Server with the mod: players without the mod can still join.
- Compatibility by a protocol number (PROTO = 1), not the mod version. Mismatch -> "the other side's Inventory ToDo is
  older/newer" message.

(A) Send / copy / import (works without the server mod)
- Panel button "Send / Copy" enters selection mode: checkbox per row (NO row numbers anywhere), select all / none,
  footer shows "3 / 10" and buttons [Send...] [Copy] [Add to shared list...] [Cancel].
- Row right-click menu gets "Send this row..." and "Copy this row" (and "Add to shared list ..." when available).
- Send: max 10 rows per send. With 11+ selected [Send...] is disabled with a hint "max 10, use Copy".
  Recipient picked from the tab list (online players, not yourself), one player at a time.
- Transport: `/msg <player> <payload>` whispers, split into lines, 1 line per second, hard cap 20 lines.
  Each line starts with a readable English marker so players without the mod understand it, e.g.
  `[Inventory ToDo list - needs the mod] ITD1 <msgId> <i>/<n> <base64>`.
- Recipient's mod hides those lines (also the sender's own echo), and when complete shows a local chat message:
  "<name> sent you a ToDo list (N rows): [Import] [Block this player]". Import = append to the PERSONAL list
  (even if a shared list is shown). Nothing is added automatically.
- Copy: no row limit, to the clipboard as one `ITD1:...` string. Panel button "Import from clipboard" shows a confirm
  "Add N rows to your personal list?" -> append only (no replace option).
- Cross-version: each row carries the item registry id plus the full serialized data. On import: full data, else the
  id only, else a "missing item" row (existing missingItemData).
- Manual done flags are not carried over (fresh list for the recipient).
- Block list: client setting (player names), editable from the settings page (click to unblock). Blocked players'
  lists and shared-list invites are ignored silently.

(B) Shared lists (server must have the mod)
- Invite-based. Anyone can create one from all of the personal list, from selected rows, or empty. The personal
  list is kept (copy). Later, rows can be added from the personal list via selection mode / right-click (copy).
- Name: max 32 chars, unique on the server (case-insensitive), owner can rename.
- Panel header gets a list switcher: "Personal" + every shared list the player is in. The HUD shows the same list.
- When a shared list is shown, a members line under the header: "Members: junjun1z ●, Steve ○" (● online, ○ offline).
  Click -> menu: Invite..., Remove... (owner), Leave, Rename (owner), Transfer owner... (owner), Disband (owner).
- Invite: any member can invite an online player who has the mod (the picker lists only those). Invitee gets a chat
  message "<name> invited you to the shared list '<list>': [Join] [Decline]". Expires after 5 minutes.
- Everyone can edit, manual done checks are shared. Concurrent edits: applied in arrival order on the server, last one
  wins; rows have internal ids so a reorder and a delete never hit the wrong row.
- Owner leaves -> ownership passes to another member. Last member leaves -> list deleted.
- Counting: each client counts its own inventory (+ open container, same rules as the personal list) for every row
  of every shared list it is in and sends counts only when they change (throttled). The server sums ONLINE members
  only (counts dropped on logout). Done when total >= goal; going below the goal makes it undone again (same as the
  personal list). Manual done stays.
- Hover tooltip on a shared row: "junjun1z: 50 / Steve: 50 (100 / 100)", largest first, players with 0 omitted.
- Shared lists are only shown while connected to that server (no local copy). Changes made while offline arrive on join.
- Storage: `<world>/data/inventorytodo/` on the server (works on LAN / singleplayer integrated server too).
- Server config file: feature on/off, max shared lists per player (default 10), max rows per list (default 200).
- Completion notification: default none (panel/HUD only); client setting "chat message when a shared row is done",
  default off.

Commands (client-side commands; `/invtodo`, alias `/itodo`)
- `help`
- `share create <name>` (from the whole personal list), `share invite <player>`, `share accept`, `share decline`,
  `share leave`, `share kick <player>`, `share disband`, `share owner <player>`, `share list`
- `switch <name>` (`personal` = personal list)
- `block <player>`, `unblock <player>`
- No send/copy/import commands and no row-number arguments.
- Names with spaces in quotes. Without the server mod, share/switch are hidden from help and completion.
- Chat buttons ([Import], [Block], [Join], [Decline]) run hidden internal subcommands (e.g. `_import <id>`), never in
  help or completion.
- Versions where a client-only command cannot be made: buttons only, documented in README.

Rollout
1. Build everything on 1.20.1 Forge first; the user tests it in game.
2. Then all versions (1.7.10 copy in mc1.7.10/ + modern 63 jars).
3. 10 languages, README, store descriptions, CHANGELOG, 1.3.0 update videos (horizontal + Short).

## Design (proposed by the main session; adjust if the code says otherwise, note deviations)

Layering stays: common/ has no Minecraft imports.

Common, new package `io.github.junjun1z.inventorytodo.share`:
- `Proto`: PROTO=1, JSON message helpers (Gson ships with Minecraft), row codec (text, target, item data, item id),
  gzip+base64url for chat/clipboard payloads.
- `ShareClient`: client state (serverHasMod, server config, modded online players, my shared lists with members,
  rows and per-player counts, pending invites), handling of server messages, sending ops/counts.
- `ShareServer`: server logic, NO dependency on Core.mc(). Talks to the loader through a small interface
  (`send(UUID, String)`, `name(UUID)`, online players, data dir, config dir). Holds lists, members, invites,
  counts; persists to `<world>/data/inventorytodo/shared.json`; reads/writes the server config file.
  The server never parses items: rows keep the serialized item string from the clients (same MC version on one server).
- `ChatShare`: whisper chunking, rate-limited send queue (1 line/s), receive buffer by sender+msgId, hidden echo.
- `Commands`: text-based dispatcher + suggestions (the loader registers a brigadier literal with a greedy string and
  forwards), help text.

Messages are JSON strings over one custom payload channel `inventorytodo:share`.
C->S: hello{p}, create{name, rows}, addRows{list, rows} (chunked: client->server payloads are small, ~32 KB),
ops{list, ops[]} with add{row, after}, del{id}, set{id, text, target, done}, order{ids}; counts{counts{rowId:n}},
invite, reply, leave, kick, disband, owner, rename.
S->C: hello{p, cfg}, players{names}, lists{full state of the player's lists} on any change, counts{list, per row per
player}, invite{...}, msg{key, args} (translated on the client), removed{list, reason}.

Client store: `TodoEntry` gets an `id` (random string, saved). `TodoStore.entries` points at the active list
(personal or a shared mirror). `save()` on a shared list diffs against the last server state and sends ops (so the
panel code keeps working unchanged). Server updates are applied in place by id so the row being edited stays the
same object. `have` on shared rows = others' counts from the server + my live count; `mine` kept separately.

`Mc` gets new methods as DEFAULT methods (so the other 23 version adapters still compile until they are done):
currentScreen(), playerName(), onlinePlayerNames(), sendCommand(String) (for /msg), chat(String),
chatButtons(text, buttons{label, command, hover}), sendToServer(String) -> boolean.

Panel: generalize the context menu to label + action items (reused for list switcher, members menu, player picker,
share menu); a small prompt view (text field for names, confirm for import); selection mode; members line; tooltip
breakdown. Header/footer must still fit at the minimum panel width (100 px) in all 10 languages.

Loader glue for 1.20.1 Forge: SimpleChannel that accepts a missing channel on both sides; ClientChatReceivedEvent to
hide/parse whisper lines; RegisterClientCommandsEvent; server events (login/logout/start/stop) on both the dedicated
and the integrated server; mods.toml dependency sides BOTH, displayTest IGNORE_ALL_VERSION stays.

Translations: new keys in a new `tools/translations_share.py` (same structure), merged by translations.py.
