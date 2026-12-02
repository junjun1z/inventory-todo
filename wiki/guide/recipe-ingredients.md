---
description: Ctrl+click an item's icon in Inventory ToDo to add the ingredients of its crafting recipe, scaled to what you still need.
---

# Recipe ingredients

**Ctrl+click an item row's icon** (or pick **Add ingredients** in the row menu) to add the ingredients of its crafting recipe to the list.

![After Ctrl+clicking the Lantern row: Iron Nugget and Torch rows were added below it](/images/recipe-ingredients.webp)

How it works:

- The amounts are **multiplied by what you still need**. With `[0/6]` Lanterns you get 48 Iron Nuggets and 6 Torches; with `[4/6]` you get only what is needed for the last 2.
- Ingredients go right below the row. An ingredient that is already in the list gets its goal raised instead of a second row.
- One level only: Ctrl+click an ingredient's icon to break it down further.
- It uses the crafting table recipe. Items without one show "No crafting recipe found".

This works with or without a recipe viewer installed.
