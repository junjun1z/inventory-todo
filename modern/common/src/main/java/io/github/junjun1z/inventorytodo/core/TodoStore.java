package io.github.junjun1z.inventorytodo.core;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Loads and saves the list. Lists are stored per world/server in config/inventorytodo/lists/, or in
 * lists/global.json when the "all worlds" scope is selected.
 */
public final class TodoStore {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting()
        .create();

    /** The personal list of the current world / server */
    public final List<TodoEntry> personal = new ArrayList<>();
    /** Rows shown by the panel and the HUD: the personal list or a shared list (see {@link #showShared}) */
    public List<TodoEntry> entries = personal;
    /** Id of the shared list shown, or null for the personal list */
    private String sharedId;
    private String currentKey;

    private static String keyFor(Settings s) {
        return s.scope == Settings.Scope.GLOBAL ? "global"
            : Core.mc()
                .worldKey();
    }

    /** Reloads when the world or the scope changed */
    public void ensureLoaded() {
        if (!Core.mc()
            .hasPlayer()) return;
        String key = keyFor(Core.settings());
        if (key.equals(currentKey)) return;
        currentKey = key;
        load();
    }

    /** Forces a reload on the next {@link #ensureLoaded()} */
    public void invalidate() {
        currentKey = null;
    }

    private Path file() {
        return Core.mc()
            .configDir()
            .resolve("lists")
            .resolve(currentKey + ".json");
    }

    /** Shows the personal list */
    public void showPersonal() {
        entries = personal;
        sharedId = null;
    }

    /** Shows a shared list (its rows are kept up to date by the share client) */
    public void showShared(String id, List<TodoEntry> rows) {
        entries = rows;
        sharedId = id;
    }

    /** Id of the shared list shown, or null */
    public String sharedId() {
        return sharedId;
    }

    /** Appends rows to the personal list, whatever list is shown */
    public void appendPersonal(List<TodoEntry> rows) {
        ensureLoaded();
        personal.addAll(rows);
        savePersonal();
    }

    private void load() {
        showPersonal();
        personal.clear();
        Path f = file();
        if (!Files.exists(f)) return;
        try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
            @SuppressWarnings("deprecation") JsonObject root = new JsonParser().parse(r)
                .getAsJsonObject();
            for (JsonElement el : root.getAsJsonArray("entries")) {
                JsonObject o = el.getAsJsonObject();
                TodoEntry e = new TodoEntry();
                if (o.has("id")) e.id = o.get("id")
                    .getAsString();
                e.text = o.has("text") ? o.get("text")
                    .getAsString() : "";
                e.target = o.has("target") ? o.get("target")
                    .getAsInt() : 0;
                e.manualDone = o.has("done") && o.get("done")
                    .getAsBoolean();
                e.op = o.has("op") && o.get("op")
                    .getAsBoolean();
                if (o.has("item")) {
                    String data = o.get("item")
                        .getAsString();
                    try {
                        e.item = Core.mc()
                            .deserialize(data);
                    } catch (Throwable t) {
                        Log.warn("Could not read item " + data + ": " + t);
                    }
                    if (e.item == null) e.missingItemData = data;
                }
                personal.add(e);
            }
        } catch (Exception ex) {
            Log.error("Failed to load the list: " + f, ex);
        }
    }

    /** Saves the list shown: the personal list to its file, a shared list to the server */
    public void save() {
        if (sharedId != null) {
            io.github.junjun1z.inventorytodo.share.ShareClient.INSTANCE.localEdit(sharedId);
            return;
        }
        savePersonal();
    }

    public void savePersonal() {
        if (currentKey == null) return;
        JsonArray arr = new JsonArray();
        for (TodoEntry e : personal) {
            JsonObject o = new JsonObject();
            o.addProperty("id", e.id());
            o.addProperty("text", e.text == null ? "" : e.text);
            o.addProperty("target", e.target);
            o.addProperty("done", e.manualDone);
            if (e.op) o.addProperty("op", true);
            String data = e.item != null ? Core.mc()
                .serialize(e.item) : e.missingItemData;
            if (data != null) o.addProperty("item", data);
            arr.add(o);
        }
        JsonObject root = new JsonObject();
        root.addProperty("format", 1);
        root.add("entries", arr);
        Path f = file();
        try {
            Files.createDirectories(f.getParent());
            Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
            try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                GSON.toJson(root, w);
            }
            Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception ex) {
            Log.error("Failed to save the list: " + f, ex);
        }
    }
}
