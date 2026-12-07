package io.github.junjun1z.inventorytodo.devtest;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;

import io.github.junjun1z.inventorytodo.core.Core;
import io.github.junjun1z.inventorytodo.core.Keys;
import io.github.junjun1z.inventorytodo.core.Log;
import io.github.junjun1z.inventorytodo.core.Mc;
import io.github.junjun1z.inventorytodo.core.Settings;
import io.github.junjun1z.inventorytodo.core.TodoEntry;
import io.github.junjun1z.inventorytodo.core.TodoPanel;
import io.github.junjun1z.inventorytodo.core.TodoStore;

/**
 * Development only: the screenshots of the wiki and the mod pages, one per view, from one example list
 * (selftest.flag containing "wikishots"). Saves screenshots/wiki_*.png.
 */
final class WikiShots {

    private final DevPlatform dev;
    private int step, wait, menuTicks;
    private Object screen;
    private java.util.List<TodoEntry> saved = new java.util.ArrayList<>();

    WikiShots(DevPlatform dev) {
        this.dev = dev;
    }

    private static Mc mc() {
        return Core.mc();
    }

    private static TodoPanel panel() {
        return TodoPanel.INSTANCE;
    }

    private int geti(String f) throws Exception {
        panel().isOverPanel(screen, -1, -1);
        Field fl = TodoPanel.class.getDeclaredField(f);
        fl.setAccessible(true);
        return (Integer) fl.get(panel());
    }

    private void shot(String name) {
        dev.clearOverlays();
        dev.screenshot("wiki_" + name);
    }

    private void add(String id, int goal) {
        panel().addItem(mc().stackById(id), goal);
    }

    void tick() {
        if (wait > 0) {
            wait--;
            return;
        }
        screen = dev.screen();
        try {
            run();
        } catch (Throwable t) {
            Log.error("WIKISHOTS failed at step " + step, t);
            finish();
        }
    }

    private int rowOf(String id) {
        TodoStore st = Core.store();
        for (int i = 0; i < st.entries.size(); i++) {
            TodoEntry e = st.entries.get(i);
            if (e.item != null && id.equals(mc().registryId(e.item))) return i;
        }
        return -1;
    }

    private void run() throws Exception {
        Settings cfg = Core.settings();
        TodoStore store = Core.store();
        switch (step) {
            case 0:
                if (!dev.inWorld()) {
                    if (screen != null && ++menuTicks == 100) dev.loadWorld("invtodo_gif");
                    return;
                }
                if (screen != null) dev.closeScreen();
                dev.prepareShowcase();
                dev.setGuiScale(2);
                cfg.mode = Settings.Mode.FOLLOW;
                cfg.minimized = false;
                cfg.hudEnabled = false;
                cfg.hudPos = Settings.HudPos.TOP_RIGHT;
                cfg.hudSource = Settings.HudSource.CURRENT;
                cfg.hudBackground = Settings.HudBg.GRAY;
                cfg.hudMaxRows = 6;
                cfg.hudHideDone = true;
                cfg.save();
                store.ensureLoaded();
                store.entries.clear();
                store.save();
                step++;
                wait = 40;
                return;
            case 1:
                dev.clearInventory();
                dev.give("minecraft:cherry_log", 40);
                dev.give("minecraft:glass", 7);
                dev.give("minecraft:iron_ingot", 21);
                dev.give("minecraft:diamond", 3);
                dev.give("minecraft:torch", 16);
                dev.give("minecraft:oak_planks", 12);
                step++;
                wait = 220; // let the advancement / recipe toasts fade
                return;
            case 2:
                dev.openInventory();
                step++;
                wait = 10;
                return;
            case 3:
                store.entries.add(TodoEntry.note("Build a cherry cabin"));
                store.save();
                add("minecraft:cherry_log", 32);
                add("minecraft:glass", 24);
                add("minecraft:iron_ingot", 32);
                add("minecraft:lantern", 6);
                add("minecraft:bookshelf", 4);
                add("minecraft:diamond", 5);
                store.entries.add(TodoEntry.note("Find a librarian villager"));
                store.save();
                Core.recount(screen);
                step++;
                wait = 30;
                return;
            case 4:
                shot("panel");
                panel().mouseClicked(screen, geti("px") + 70, geti("listTop") + rowOf("minecraft:lantern") * 18 + 8, 1);
                step++;
                wait = 4;
                return;
            case 5:
                shot("row_menu");
                panel().keyPressed(screen, Keys.ESCAPE);
                panel().mouseClicked(screen, geti("px") + geti("pw") - 47 + 3, geti("py") + 4, 0); // settings
                step++;
                wait = 4;
                return;
            case 6:
                shot("settings");
                panel().keyPressed(screen, Keys.ESCAPE);
                panel().mouseClicked(screen, geti("px") + 56 + 5, geti("py") + geti("ph") - 14 + 5, 0); // + Item
                for (char c : "lantern".toCharArray()) panel().charTyped(screen, c);
                step++;
                wait = 15;
                return;
            case 7: {
                shot("item_search");
                panel().keyPressed(screen, Keys.ESCAPE);
                saved = new java.util.ArrayList<>(store.entries);
                Method ing = TodoPanel.class.getDeclaredMethod("addIngredients", int.class);
                ing.setAccessible(true);
                ing.invoke(panel(), rowOf("minecraft:lantern"));
                step++;
                wait = 6;
                return;
            }
            case 8: {
                shot("recipe_ingredients");
                // the ingredient rows are not part of the other views
                store.entries.clear();
                store.entries.addAll(saved);
                store.save();
                dev.closeScreen();
                Map<String, Integer> chest = new LinkedHashMap<>();
                chest.put("minecraft:glass", 10);
                chest.put("minecraft:bookshelf", 2);
                chest.put("minecraft:iron_ingot", 11);
                chest.put("minecraft:lantern", 3);
                chest.put("minecraft:cobblestone", 64);
                chest.put("minecraft:oak_sapling", 5);
                dev.openChest(chest);
                step++;
                wait = 80; // the ingredients message fades
                return;
            }
            case 9:
                Core.recount(screen);
                step++;
                wait = 4;
                return;
            case 10:
                shot("chest_counting");
                dev.closeScreen();
                step++;
                wait = 10;
                return;
            case 11:
                dev.openInventory();
                cfg.minimized = true;
                cfg.save();
                step++;
                wait = 10;
                return;
            case 12:
                shot("minimized");
                cfg.minimized = false;
                cfg.hudEnabled = true;
                cfg.save();
                dev.closeScreen();
                step++;
                wait = 25;
                return;
            case 13:
                shot("hud");
                dev.openInventory();
                step++;
                wait = 10;
                return;
            case 14:
                shot("hud_drag");
                dev.closeScreen();
                cfg.hudBackground = Settings.HudBg.NONE;
                step++;
                wait = 10;
                return;
            case 15:
                shot("hud_none");
                cfg.hudBackground = Settings.HudBg.GRAY;
                cfg.hudEnabled = false;
                cfg.save();
                finish();
                return;
            default:
                return;
        }
    }

    private void finish() {
        Core.devTick = null;
        try {
            Files.write(dev.gameDir()
                .resolve("selftest_result.txt"), java.util.Collections.singletonList("WIKISHOTS DONE step=" + step));
            Files.deleteIfExists(mc().configDir()
                .resolve("selftest.flag"));
        } catch (Exception e) {
            Log.error("WIKISHOTS could not write result", e);
        }
        dev.stop();
    }
}
