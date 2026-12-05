package io.github.junjun1z.inventorytodo.core;

/** One row: a plain note, or an item with a goal amount. */
public final class TodoEntry {

    /** Internal row id (random, saved). Shared lists use it to address rows; never shown. */
    public String id;

    /** Note text. For item rows the item name is shown when this is empty. */
    public String text = "";
    /** Goal item (count 1), or null for a note */
    public Object item;
    /** Raw saved data of an item that no longer exists (kept so it is not lost) */
    public String missingItemData;
    /** Goal amount; 0 = only show how many you have */
    public int target;
    public boolean manualDone;
    /** Added by an OP command (the server settings may protect it) */
    public boolean op;

    /** Current amount (recounted regularly, not saved). On a shared list: all online members together. */
    public transient int have;
    /** My own amount (inventory + open container), not saved */
    public transient int mine;

    public static TodoEntry note(String text) {
        TodoEntry e = new TodoEntry();
        e.text = text == null ? "" : text;
        return e;
    }

    public static TodoEntry item(Object stack, int target) {
        TodoEntry e = new TodoEntry();
        e.item = Core.mc()
            .copyOne(stack);
        e.target = Math.max(0, target);
        return e;
    }

    /** The id, created on first use */
    public String id() {
        if (id == null) id = io.github.junjun1z.inventorytodo.share.Proto.newId();
        return id;
    }

    public boolean isDone() {
        if (manualDone) return true;
        return item != null && target > 0 && have >= target;
    }

    public String displayText() {
        if (text != null && !text.isEmpty()) return text;
        if (item != null) {
            try {
                return Core.mc()
                    .displayName(item);
            } catch (Throwable t) {
                return "???";
            }
        }
        if (missingItemData != null) return Core.mc()
            .tr("inventorytodo.unknown_item") + " " + missingItemData;
        return "";
    }
}
