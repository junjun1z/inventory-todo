---
description: Frequently asked questions about Inventory ToDo. Server install, modpacks, conflicts, where lists are saved, GTNH ToDo, and what to do when something does not work.
---

# FAQ

## Do I need to install it on the server?

No. On the server it adds [shared lists](/guide/sharing#shared-lists) and the [OP / command-block commands](/guide/admins). Everything else, including [sending rows](/guide/sharing#send-rows-to-a-player) to other players and copying lists, works without it.

## Can I join servers with it, or let players without it join my server?

Yes, both. Players with the mod can join servers without it, and players without the mod can join servers that have it (unless the server turns on `requireMod`).

## Can I use it in my modpack?

Yes. It is MIT licensed: include it in any modpack, public or private, no permission needed. Client-only is fine; add it to the server pack too if you want shared lists or the OP commands.

## Will it conflict with my other mods?

It is designed to work with any mod setup: it only draws on top of inventory screens and does not change game logic, items or recipes. On a server it only stores shared lists and its own settings. If you find a conflict, please [open an issue](https://github.com/junjun1z/inventory-todo/issues).

## Where is my list saved?

In `config/inventorytodo/lists/` inside your game folder: one file per world or server, plus `global.json` for the *All worlds* scope. Shared lists are stored on the server, in the world folder. See [Installation](/guide/getting-started#where-your-lists-are-saved).

## My list is empty after joining a server / opening another world

Every world and server has its own list by default. Switch **List scope** to *All worlds* in the [settings](/reference/settings) if you want the same list everywhere.

## I used "GTNH ToDo" before

Your lists and settings are imported automatically on the first start.

## The panel covers part of the screen

Switch the position with the `F` / `L` / `M` button, drag the header somewhere else, make it narrower in the settings, or minimize it with `_`. See [Panel position & minimize](/guide/positions).

## Alt+click does nothing

Some systems use Alt for their own shortcuts. Change **Add-item modifier key** to Ctrl or Shift in the [settings](/reference/settings), or set the **Add hovered item to ToDo** key binding.

## The HUD is gone

Click `H` in the panel header, or check **Show HUD while playing** in the settings. With **HUD hides done rows** on, the HUD disappears when every row is done.

## Shared lists say "the server needs Inventory ToDo"

Shared lists need the mod on the server. Ask the server owner to put the same jar in the server's `mods` folder (Fabric servers also need Fabric API). Sending and copying rows work in the meantime.

## The other player did not get my list

- They need Inventory ToDo to see the **[Import]** button; without it they only see the raw chat lines.
- The server must allow `/msg` (whispers).
- They may have blocked you. Blocked players get no message about it.
- Up to 10 rows per send. For more, use **Copy** and send the text another way.

## Which languages are supported?

English, 日本語, 简体中文, 繁體中文, 한국어, Русский, Deutsch, Français, Español and Português (Brasil). The mod follows your Minecraft language setting. Translation fixes and new languages are welcome on [GitHub](https://github.com/junjun1z/inventory-todo).
