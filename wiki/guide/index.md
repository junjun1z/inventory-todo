---
description: Inventory ToDo adds a to-do panel next to every inventory screen in Minecraft. Notes and item goals in one list, counted live from your inventory.
---

# What is Inventory ToDo?

Inventory ToDo puts a small to-do list next to every inventory screen: your own inventory, chests, furnaces, crafting tables, machines from other mods. Write notes ("Build a cherry cabin"), add item goals ("32 Cherry Logs") and watch the goals count up as you collect things.

![The ToDo panel next to the player inventory, with notes and item goals](/images/panel.webp)

## What it does

- **Notes and item goals in one list.** Click **+ Note** to write anything, or add an item and set how many you need.
- **Live counting.** Item rows show `[have/goal]`, counted from your inventory. With a chest open, its contents count too. Rows tick themselves off when the goal is reached.
- **Fast item adding.** Alt+click an item, click the panel while holding a stack, search by name or ID, or drag & drop from a recipe viewer. See [Adding items](./adding-items).
- **Quick goal editing.** Mouse wheel over the count (Shift ×16, Ctrl ×64), click to type, right-click to use what you have now. See [Goals and counting](./goals).
- **Recipe ingredients.** Ctrl+click an item's icon to add the ingredients of its crafting recipe. See [Recipe ingredients](./recipe-ingredients).
- **HUD.** Your unfinished rows on screen while you play. See [HUD](./hud).
- **Stays out of your way.** Follow the inventory, pin to the left edge, or drag anywhere; minimize it to an icon. See [Panel position & minimize](./positions).
- **Sharing** <Badge type="tip" text="1.3.0+" />. Send rows to another player, copy and paste lists, or keep a shared list with your team. See [Sharing](./sharing).
- **For servers and maps** <Badge type="tip" text="1.4.0+" />. OPs and command blocks can add quests to players' lists and tick them. See [For server admins & map makers](./admins).
- **Per-world or global lists**, **key bindings**, exact item matching (metadata / NBT) and **10 languages**.

## Works with anything

Inventory ToDo has **no required dependencies** (the Fabric builds use Fabric API, like most Fabric mods). It only draws on top of inventory screens and does not change game logic, items or recipes, so it fits into kitchen-sink packs, tech packs, vanilla-plus packs and plain Minecraft alike.

Recipe viewers are optional extras: with NEI, JEI, EMI or REI installed you can drag items from them and open recipes from the list. See [Supported versions](/reference/versions#optional-integrations).

## Languages

The mod follows your Minecraft language: English, 日本語, 简体中文, 繁體中文, 한국어, Русский, Deutsch, Français, Español and Português (Brasil).

Item search always accepts English names too, even when you play in another language. That is handy when you follow an English guide.

## Next steps

- [Installation](./getting-started)
- [The panel](./panel)
