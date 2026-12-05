package io.github.junjun1z.inventorytodo;

import net.minecraft.item.ItemStack;

/** One row of the list: a plain note, or an item with a goal amount. */
public class TodoEntry {

    /** Internal row id (random, saved). Shared lists use it to address rows; never shown. */
    public String id;

    /** Note text. For item rows, the item name is shown when this is empty. */
    public String text = "";
    /** Goal item (stack size normalised to 1; damage value and NBT are kept) */
    public ItemStack item;
    /** Goal amount. 0 = only show how many you have */
    public int target;
    /** Raw data of an item that does not exist here (rows received from other versions); kept so it is not lost */
    public String missingItemData;
    /** Checked by hand */
    public boolean manualDone;
    /** Added by an OP command (the server settings may protect it) */
    public boolean op;

    /** Current amount (recounted regularly, not saved). On a shared list: all online members together. */
    public transient int have;
    /** My own amount (inventory + open container), not saved */
    public transient int mine;

    /** The id, created on first use */
    public String id() {
        if (id == null) id = io.github.junjun1z.inventorytodo.share.Proto.newId();
        return id;
    }

    public static TodoEntry text(String text) {
        TodoEntry e = new TodoEntry();
        e.text = text == null ? "" : text;
        return e;
    }

    /** Same as {@link #text} (the modern name, used by the shared code) */
    public static TodoEntry note(String text) {
        return text(text);
    }

    /** Item row from a stack passed as Object (the shared code) */
    public static TodoEntry item(Object stack, int target) {
        return item((ItemStack) stack, target);
    }

    public static TodoEntry item(ItemStack stack, int target) {
        TodoEntry e = new TodoEntry();
        ItemStack copy = stack.copy();
        copy.stackSize = 1;
        e.item = copy;
        e.target = Math.max(0, target);
        return e;
    }

    public boolean isDone() {
        if (manualDone) return true;
        return item != null && target > 0 && have >= target;
    }

    /** Wildcard damage (32767, "any") cannot be drawn or named: use damage 0 for display only */
    public static ItemStack renderable(ItemStack stack) {
        if (stack == null || stack.getItemDamage() != 32767) return stack;
        ItemStack copy = stack.copy();
        copy.setItemDamage(0);
        return copy;
    }

    public String displayText() {
        if (text != null && !text.isEmpty()) return text;
        if (item != null) {
            try {
                return renderable(item).getDisplayName();
            } catch (Throwable t) {
                return "???";
            }
        }
        if (missingItemData != null)
            return net.minecraft.util.StatCollector.translateToLocal("inventorytodo.unknown_item") + " "
                + missingItemData;
        return "";
    }
}
