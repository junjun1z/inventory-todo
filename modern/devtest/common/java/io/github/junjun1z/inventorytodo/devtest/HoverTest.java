package io.github.junjun1z.inventorytodo.devtest;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import io.github.junjun1z.inventorytodo.core.Core;
import io.github.junjun1z.inventorytodo.core.Log;
import io.github.junjun1z.inventorytodo.core.Mc;
import io.github.junjun1z.inventorytodo.core.Settings;
import io.github.junjun1z.inventorytodo.core.TodoEntry;
import io.github.junjun1z.inventorytodo.core.TodoPanel;
import io.github.junjun1z.inventorytodo.core.TodoStore;

/**
 * Development only (selftest.flag containing "hover"): hovers blocks and items in the inventory with the panel
 * open / minimized and the HUD on, at several GUI scales, and saves screenshots (GL state leak check, layout).
 */
final class HoverTest {

    private static final String[] ITEMS = { "minecraft:stone", "minecraft:chest", "minecraft:glass", "minecraft:iron_ingot",
        "minecraft:diamond_sword" };
    private static final String[] NAMES = { "stone", "chest", "glass", "iron", "sword" };
    private static final int[] SCALES = { 2, 3, 0 };

    private final DevPlatform dev;
    private final List<String> log = new ArrayList<>();
    private int step, wait, menuTicks, scaleIdx, hover, tint, origScale = -1, origWidth = 160;
    private Object screen;
    private Settings.HudSource origSource = Settings.HudSource.CURRENT;
    private List<Settings.Pin> origPins = new ArrayList<>();

    HoverTest(DevPlatform dev) {
        this.dev = dev;
    }

    private static Mc mc() {
        return Core.mc();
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
            Log.error("HOVERTEST failed at step " + step, t);
            log.add("EXCEPTION at step " + step + ": " + t);
            finish();
        }
    }

    private String prefix() {
        int s = SCALES[scaleIdx];
        return "hover_s" + (s == 0 ? "auto" : String.valueOf(s)) + "_";
    }

    private void shot(String name) {
        dev.clearOverlays();
        dev.screenshot(name);
        log.add("shot " + name + " mouse=" + (int) mc().mouseX() + "," + (int) mc().mouseY());
    }

    /** Moves the mouse onto hotbar slot i (GUI coordinates of the inventory screen) */
    private void hoverSlot(int i) {
        int x = mc().guiLeft(screen) + 8 + i * 18 + 8;
        int y = mc().guiTop(screen) + 142 + 8;
        dev.moveMouse(x, y);
    }

    private void run() throws Exception {
        Settings cfg = Core.settings();
        TodoStore store = Core.store();
        switch (step) {
            case 0:
                if (!dev.inWorld()) {
                    if (screen != null && ++menuTicks == 100) dev.loadWorld("invtodo_selftest");
                    return;
                }
                if (screen != null) dev.closeScreen();
                dev.prepareShowcase();
                origScale = dev.guiScale();
                cfg.mode = Settings.Mode.FOLLOW;
                cfg.minimized = false;
                cfg.hudEnabled = false;
                cfg.save();
                store.ensureLoaded();
                store.entries.clear();
                store.entries.add(TodoEntry.note("Build a base"));
                store.save();
                step++;
                wait = 40;
                return;
            case 1:
                dev.clearInventory();
                for (String id : ITEMS) dev.give(id, 1);
                dev.give("minecraft:stone", 20);
                step++;
                wait = 60;
                return;
            case 2:
                for (String id : ITEMS) TodoPanel.INSTANCE.addItem(mc().stackById(id), 64);
                TodoEntry done = TodoEntry.note("Done note");
                done.manualDone = true;
                store.entries.add(done);
                store.save();
                step = 10;
                return;
            // ---- per GUI scale
            case 10:
                if (screen != null) dev.closeScreen();
                dev.setGuiScale(SCALES[scaleIdx]);
                cfg.minimized = false;
                cfg.hudEnabled = false;
                cfg.save();
                step++;
                wait = 10;
                return;
            case 11:
                dev.openInventory();
                hover = -1;
                step++;
                wait = 10;
                return;
            case 12: // hover each item with the panel open (-1: nothing hovered)
                if (hover < 0) dev.parkMouse();
                else hoverSlot(hover);
                step++;
                wait = 6;
                return;
            case 13:
                Core.recount(screen);
                shot(prefix() + "open_" + (hover < 0 ? "none" : NAMES[hover]));
                if (++hover < ITEMS.length) step = 12;
                else step++;
                wait = 2;
                return;
            case 14:
                dev.parkMouse();
                cfg.minimized = true;
                cfg.save();
                step++;
                wait = 6;
                return;
            case 15:
                shot(prefix() + "min_none");
                hoverSlot(0);
                step++;
                wait = 6;
                return;
            case 16:
                shot(prefix() + "min_stone");
                hoverSlot(1);
                step++;
                wait = 6;
                return;
            case 17:
                shot(prefix() + "min_chest");
                cfg.minimized = false;
                cfg.save();
                dev.parkMouse();
                dev.closeScreen();
                cfg.hudEnabled = true;
                cfg.save();
                step++;
                wait = 20;
                return;
            case 18:
                shot(prefix() + "hud_on");
                cfg.hudBackground = Settings.HudBg.NONE;
                step = 60;
                wait = 10;
                return;
            case 60:
                shot(prefix() + "hud_none");
                cfg.hudBackground = Settings.HudBg.GRAY;
                cfg.hudEnabled = false;
                cfg.save();
                step = 19;
                wait = 10;
                return;
            case 19:
                shot(prefix() + "hud_off");
                if (scaleIdx == 0) {
                    step = 20;
                    return;
                }
                if (++scaleIdx < SCALES.length) step = 10;
                else step = 30;
                return;
            // ---- vanilla baseline: the panel is inactive, nothing of ours is drawn
            case 20:
                dev.openInventory();
                step++;
                wait = 10;
                return;
            case 21:
                setPanelHidden(true);
                hover = -1;
                step++;
                return;
            case 22:
                if (hover < 0) dev.parkMouse();
                else hoverSlot(hover);
                step++;
                wait = 6;
                return;
            case 23:
                shot(prefix() + "vanilla_" + (hover < 0 ? "none" : NAMES[hover]));
                if (++hover < ITEMS.length) step = 22;
                else {
                    setPanelHidden(false);
                    scaleIdx++;
                    step = 10;
                }
                wait = 2;
                return;
            // ---- layout views at GUI scale 2 (settings, scrolling, empty shared tab, pins menu, send message, containers)
            case 30:
                scaleIdx = 0;
                dev.setGuiScale(2);
                dev.openInventory();
                step = 50;
                wait = 10;
                return;
            // ---- tint check: panel open / minimized / not drawn, back to back in the same screen
            case 50:
                // tint variants: 0 = HUD off, mouse parked; 1 = HUD on, mouse parked; 2 = HUD on, mouse on an empty slot
                if (tint == 0) dev.parkMouse();
                cfg.hudEnabled = tint > 0;
                if (tint == 1) dev.parkMouse();
                if (tint == 2) hoverSlot(7);
                cfg.minimized = false;
                step++;
                wait = 6;
                return;
            case 51:
                shot("hover_tint" + tint + "_1_open");
                cfg.minimized = true;
                step++;
                wait = 6;
                return;
            case 52:
                shot("hover_tint" + tint + "_2_min");
                cfg.minimized = false;
                setPanelHidden(true);
                step++;
                wait = 6;
                return;
            case 53:
                shot("hover_tint" + tint + "_3_vanilla");
                setPanelHidden(false);
                step++;
                wait = 6;
                return;
            case 54:
                shot("hover_tint" + tint + "_4_open");
                if (++tint < 3) {
                    step = 50;
                    return;
                }
                cfg.hudEnabled = false;
                cfg.save();
                dev.parkMouse();
                step = 31;
                return;
            case 31:
                dev.parkMouse();
                setf("settingsOpen", true);
                step++;
                wait = 4;
                return;
            case 32:
                shot("hover_layout_settings");
                setf("settingsOpen", false);
                for (int i = 0; i < 8; i++) store.entries.add(TodoEntry.note("Extra note " + (i + 1)));
                store.save();
                step++;
                wait = 4;
                return;
            case 33:
                shot("hover_layout_scroll");
                while (store.entries.size() > 7) store.entries.remove(store.entries.size() - 1);
                store.save();
                for (io.github.junjun1z.inventorytodo.share.ShareClient.SharedList l : new ArrayList<>(sc().lists())) sc().leave(l.id);
                step++;
                wait = 20;
                return;
            case 34:
                origWidth = cfg.panelWidth;
                cfg.panelWidth = 200; // the width where the old row count showed up
                call("showTab", new Class<?>[] { int.class }, io.github.junjun1z.inventorytodo.share.ShareClient.TAB_SHARED);
                step++;
                wait = 6;
                return;
            case 35: {
                shot("hover_shared_empty");
                List<TodoEntry> rows = new ArrayList<>();
                rows.add(TodoEntry.note("Shared row"));
                sc().create("Team B", rows);
                step++;
                wait = 60;
                return;
            }
            case 36:
                call("showTab", new Class<?>[] { int.class }, io.github.junjun1z.inventorytodo.share.ShareClient.TAB_MINE);
                origSource = cfg.hudSource;
                cfg.hudSource = Settings.HudSource.PINNED; // no hint line: the list names decide the width
                call("pinsMenu", new Class<?>[] { int.class, int.class }, 40, 40);
                step++;
                wait = 4;
                return;
            case 37: {
                shot("hover_pins_menu");
                cfg.panelWidth = origWidth;
                cfg.hudSource = origSource;
                setf("menu", null);
                List<TodoEntry> rows = new ArrayList<>(store.entries.subList(0, 1)); // one row: singular wording
                log.add("sendTo: " + sc().sendTo("Alex", rows));
                call("copyRows", new Class<?>[] { List.class }, rows);
                log.add("copy message: " + getf("message"));
                dev.closeScreen();
                step++;
                wait = 10;
                return;
            }
            case 38:
                dev.openChat();
                step++;
                wait = 6;
                return;
            case 39:
                dev.screenshot("hover_send_chat");
                log.add("chat: " + dev.chatLines());
                dev.closeScreen();
                // pinned lists on the HUD, gray and no background
                origPins = new ArrayList<>(cfg.hudPins);
                origSource = cfg.hudSource;
                cfg.hudPins.clear();
                cfg.hudPins.add(new Settings.Pin("personal", ""));
                for (io.github.junjun1z.inventorytodo.share.ShareClient.SharedList l : sc().lists()) cfg.hudPins.add(new Settings.Pin(l.id, l.name));
                cfg.hudSource = Settings.HudSource.PINNED;
                cfg.hudEnabled = true;
                step = 61;
                wait = 10;
                return;
            case 61:
                shot("hover_hud_pinned_gray");
                cfg.hudBackground = Settings.HudBg.NONE;
                step = 62;
                wait = 10;
                return;
            case 62:
                shot("hover_hud_pinned_none");
                cfg.hudBackground = Settings.HudBg.GRAY;
                cfg.hudPins.clear();
                cfg.hudPins.addAll(origPins);
                cfg.hudSource = origSource;
                cfg.hudEnabled = false;
                cfg.save();
                hover = 0;
                step = 40;
                wait = 10;
                return;
            case 40: { // containers
                String[] kinds = { "chest", "crafting", "furnace" };
                if (hover >= kinds.length || !dev.openContainer(kinds[hover])) {
                    step = 42;
                    return;
                }
                step++;
                wait = 15;
                return;
            }
            case 41: {
                String[] kinds = { "chest", "crafting", "furnace" };
                dev.parkMouse();
                shot("hover_container_" + kinds[hover] + (screen == null ? "_closed" : ""));
                dev.closeScreen();
                hover++;
                step = 40;
                wait = 10;
                return;
            }
            case 42:
                for (io.github.junjun1z.inventorytodo.share.ShareClient.SharedList l : new ArrayList<>(sc().lists())) sc().leave(l.id);
                step++;
                wait = 20;
                return;
            case 43:
                finish();
                return;
            default:
                return;
        }
    }

    private static io.github.junjun1z.inventorytodo.share.ShareClient sc() {
        return io.github.junjun1z.inventorytodo.share.ShareClient.INSTANCE;
    }

    private static void setf(String name, Object v) throws Exception {
        java.lang.reflect.Field f = TodoPanel.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(TodoPanel.INSTANCE, v);
    }

    private static Object getf(String name) throws Exception {
        java.lang.reflect.Field f = TodoPanel.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(TodoPanel.INSTANCE);
    }

    private static Object call(String name, Class<?>[] types, Object... args) throws Exception {
        java.lang.reflect.Method m = TodoPanel.class.getDeclaredMethod(name, types);
        m.setAccessible(true);
        return m.invoke(TodoPanel.INSTANCE, args);
    }

    private static Mc realMc;

    /** Baseline: Core.mc() reports no player, so the panel draws nothing (the draw event still runs) */
    private static void setPanelHidden(boolean hidden) throws Exception {
        java.lang.reflect.Field f = Core.class.getDeclaredField("mc");
        f.setAccessible(true);
        if (hidden) {
            realMc = (Mc) f.get(null);
            final Mc real = realMc;
            f.set(null, java.lang.reflect.Proxy.newProxyInstance(Mc.class.getClassLoader(), new Class<?>[] { Mc.class },
                (proxy, m, args) -> {
                    if (m.getName().equals("hasPlayer")) return false;
                    try {
                        return m.invoke(real, args);
                    } catch (java.lang.reflect.InvocationTargetException e) {
                        throw e.getCause();
                    }
                }));
        } else if (realMc != null) {
            f.set(null, realMc);
            realMc = null;
        }
    }

    private void finish() {
        Core.devTick = null;
        try {
            setPanelHidden(false);
            if (origScale >= 0) dev.setGuiScale(origScale);
            Core.settings().minimized = false;
            Core.settings().hudEnabled = false;
            Core.settings().save();
            log.add(0, "HOVERTEST DONE step=" + step + " version=" + dev.versionName());
            Files.write(dev.gameDir()
                .resolve("selftest_result.txt"), log);
            Files.deleteIfExists(mc().configDir()
                .resolve("selftest.flag"));
        } catch (Exception e) {
            Log.error("HOVERTEST could not write result", e);
        }
        dev.stop();
    }
}
