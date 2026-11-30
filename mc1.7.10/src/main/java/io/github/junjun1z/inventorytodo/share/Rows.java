package io.github.junjun1z.inventorytodo.share;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import io.github.junjun1z.inventorytodo.TodoEntry;
import io.github.junjun1z.inventorytodo.core.Core;
import io.github.junjun1z.inventorytodo.core.Log;
import io.github.junjun1z.inventorytodo.core.Mc;

/** Converts rows to and from JSON (client side: needs the game to read and write items). */
public final class Rows {

    private Rows() {}

    /** Serialized item data of a row, or null */
    static String itemData(TodoEntry e) {
        if (e.item != null) {
            try {
                return Core.mc()
                    .serialize(e.item);
            } catch (Throwable t) {
                Log.warn("Could not serialize item: " + t);
            }
        }
        return e.missingItemData;
    }

    static String itemId(TodoEntry e) {
        if (e.item != null) {
            try {
                return Core.mc()
                    .registryId(e.item);
            } catch (Throwable ignored) {}
        }
        return null;
    }

    /**
     * One row as JSON: text, goal, item data and item id (so another Minecraft version can still find the item).
     *
     * @param shared also the id and the manual done flag (shared lists); copies and sends carry neither
     */
    public static JsonObject toJson(TodoEntry e, boolean shared) {
        JsonObject o = new JsonObject();
        if (shared) o.addProperty("id", e.id());
        o.addProperty("text", e.text == null ? "" : e.text);
        o.addProperty("target", e.target);
        if (shared) o.addProperty("done", e.manualDone);
        String data = itemData(e);
        if (data != null) o.addProperty("item", data);
        String iid = itemId(e);
        if (iid != null) o.addProperty("iid", iid);
        return o;
    }

    public static JsonArray toJson(List<TodoEntry> rows, boolean shared) {
        JsonArray a = new JsonArray();
        for (TodoEntry e : rows) a.add(toJson(e, shared));
        return a;
    }

    /** New row from JSON: full item data, else the item id only, else a "missing item" row */
    public static TodoEntry fromJson(JsonObject o) {
        TodoEntry e = new TodoEntry();
        e.text = Proto.cleanText(Proto.str(o, "text", ""));
        e.target = Math.max(0, Math.min(Proto.MAX_TARGET, Proto.num(o, "target", 0)));
        readItem(e, Proto.str(o, "item", null), Proto.str(o, "iid", null));
        return e;
    }

    /** Sets the item of a row from its data / id */
    static void readItem(TodoEntry e, String data, String iid) {
        e.item = null;
        e.missingItemData = null;
        if (data == null && iid == null) return;
        Mc mc = Core.mc();
        if (data != null) {
            try {
                e.item = mc.deserialize(data);
            } catch (Throwable t) {
                e.item = null;
            }
        }
        if (e.item == null && iid != null) {
            try {
                Object s = mc.stackById(iid);
                if (s != null) e.item = mc.copyOne(s);
            } catch (Throwable ignored) {}
        }
        if (e.item == null) e.missingItemData = data != null ? data : iid;
    }

    public static List<TodoEntry> fromJson(JsonArray rows) {
        List<TodoEntry> out = new ArrayList<>();
        for (JsonElement el : rows) {
            if (el != null && el.isJsonObject()) out.add(fromJson(el.getAsJsonObject()));
        }
        return out;
    }

    /** Copies of rows without ids, done flags and counts (what a recipient gets) */
    public static List<TodoEntry> fresh(List<TodoEntry> rows) {
        List<TodoEntry> out = new ArrayList<>();
        for (TodoEntry e : rows) {
            TodoEntry c = new TodoEntry();
            c.text = e.text;
            c.target = e.target;
            c.item = e.item == null ? null
                : Core.mc()
                    .copyOne(e.item);
            c.missingItemData = e.missingItemData;
            out.add(c);
        }
        return out;
    }
}
