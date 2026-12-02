---
description: Change item goals in Inventory ToDo with the mouse wheel, typing or right-click, and how live counting, auto check-off and open-container counting work.
---

# Goals and counting

## Changing a goal

Point at a row's counter `[have/goal]`:

| Input | Effect |
|---|---|
| Mouse wheel | Goal ±1 |
| Shift + mouse wheel | Goal ±16 |
| Ctrl + mouse wheel | Goal ±64 |
| Left-click | Type a number, then **Enter** (or **Esc** to cancel) |
| Right-click | Goal = the amount you have now |

The row menu (right-click the row) also has **Goal = amount I have**.

## Live counting

Item rows count what is in your inventory and update while you play: `[21/32]` means you have 21 of 32.

- **Done automatically:** when you have at least the goal, the row is ticked and struck through. If the count drops below the goal again, the tick goes away.
- **Done by hand:** click the checkbox to tick any row yourself. A row ticked by hand stays ticked.
- The header shows `done/total` for the whole list.

## Open containers count too

With a chest, barrel, backpack or machine open, its contents are added to the count. Gather everything in a chest and see at a glance what is still missing.

![A chest is open: the counts include its contents](/images/chest-counting.webp)

Turn this off with **Also count the open container** in the [settings](/reference/settings).

## NBT and metadata

Rows match items exactly (metadata and NBT). One exception, on by default: if the goal item itself has **no** NBT, items with NBT (enchanted, renamed, damaged...) count too. Switch **Ignore NBT when counting** off to count only items without NBT.

## Shared lists

In a [shared list](./sharing#shared-lists) the count is the **sum over all online members**. Hover a row to see who has how many.
