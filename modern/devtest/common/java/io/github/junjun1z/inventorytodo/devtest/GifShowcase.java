package io.github.junjun1z.inventorytodo.devtest;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import io.github.junjun1z.inventorytodo.core.Core;
import io.github.junjun1z.inventorytodo.core.Log;
import io.github.junjun1z.inventorytodo.core.Mc;
import io.github.junjun1z.inventorytodo.core.Settings;
import io.github.junjun1z.inventorytodo.core.TodoEntry;
import io.github.junjun1z.inventorytodo.core.TodoPanel;
import io.github.junjun1z.inventorytodo.core.TodoStore;

/**
 * Development only: scripted scene for the README GIF (selftest.flag containing "gif"). Saves one screenshot per
 * client tick (screenshots/gif_NNNNN.png) while the panel is used like a player would.
 */
final class GifShowcase {

    private interface Step {
        /** @return true when done */
        boolean run() throws Exception;
    }

    private final DevPlatform dev;
    private final Deque<Step> steps = new ArrayDeque<Step>();
    private boolean recording;
    private int frame;
    private final List<String> marks = new ArrayList<String>();
    private int menuTicks;

    // fake cursor (GUI coordinates)
    private boolean cursor;
    private double cx, cy, fromX, fromY, toX, toY;
    private int moveLeft, moveTotal;

    GifShowcase(DevPlatform dev) {
        this.dev = dev;
        plan();
    }

    private static Mc mc() {
        return Core.mc();
    }

    private static TodoPanel panel() {
        return TodoPanel.INSTANCE;
    }

    private int geti(String f) throws Exception {
        panel().isOverPanel(dev.screen(), -1, -1);
        Field fl = TodoPanel.class.getDeclaredField(f);
        fl.setAccessible(true);
        return (Integer) fl.get(panel());
    }

    // ------------------------------------------------------------------ engine

    private void then(Step s) {
        steps.addLast(s);
    }

    private void act(final Runnable r) {
        then(new Step() {
            public boolean run() {
                r.run();
                return true;
            }
        });
    }

    private void sleep(final int t) {
        final int[] left = {t};
        then(new Step() {
            public boolean run() {
                return --left[0] <= 0;
            }
        });
    }

    private void mark(final String label) {
        act(new Runnable() {
            public void run() {
                marks.add(frame + " " + label);
            }
        });
    }

    void tick() {
        try {
            if (moveLeft > 0) {
                moveLeft--;
                double k = 1.0 - moveLeft / (double) moveTotal;
                k = k * k * (3 - 2 * k);
                cx = fromX + (toX - fromX) * k;
                cy = fromY + (toY - fromY) * k;
            }
            while (!steps.isEmpty()) {
                if (!steps.peekFirst().run()) break;
                steps.removeFirst();
            }
            dev.gifCursor(cursor, cx, cy);
            if (recording) dev.screenshot(String.format("gif_%05d", frame++));
            dev.clearOverlays();
            if (steps.isEmpty()) finish();
        } catch (Throwable t) {
            Log.error("GIF scene failed", t);
            steps.clear();
            finish();
        }
    }

    private void moveTo(double x, double y, int ticks) {
        fromX = cx;
        fromY = cy;
        toX = x;
        toY = y;
        moveTotal = moveLeft = Math.max(1, ticks);
    }

    // ------------------------------------------------------------------ positions (GUI coordinates)

    private double rowY(int row) throws Exception {
        return geti("listTop") + row * 18 + 9;
    }

    private double checkX() throws Exception {
        return geti("px") + 7;
    }

    private double countX() throws Exception {
        return geti("px") + geti("pw") - 22;
    }

    /** Centre of a hotbar slot of the player inventory screen (176 x 166, centred) */
    private double[] hotbar(int col) {
        int left = (mc().screenWidth() - 176) / 2;
        int top = (mc().screenHeight() - 166) / 2;
        return new double[] {left + 8 + col * 18 + 8, top + 142 + 8};
    }

    // ------------------------------------------------------------------ script

    private void plan() {
        then(new Step() {
            public boolean run() {
                if (dev.inWorld()) return true;
                if (dev.screen() != null && ++menuTicks == 100) dev.loadWorld("invtodo_gif");
                return false;
            }
        });
        act(new Runnable() {
            public void run() {
                if (dev.screen() != null) dev.closeScreen();
                dev.prepareShowcase();
                dev.gifPlace();
                Settings cfg = Core.settings();
                cfg.mode = Settings.Mode.FOLLOW;
                cfg.minimized = false;
                cfg.hudEnabled = true;
                cfg.hudHideDone = false;
                cfg.hudPos = Settings.HudPos.RIGHT_CENTER;
                cfg.save();
                TodoStore store = Core.store();
                store.ensureLoaded();
                store.entries.clear();
                store.save();
            }
        });
        sleep(60);
        act(new Runnable() {
            public void run() {
                dev.clearInventory();
            }
        });
        sleep(5);
        act(new Runnable() {
            public void run() {
                // hotbar order: pickaxe (held), obsidian, iron, diamond, gold, ...
                dev.give("minecraft:iron_pickaxe", 1);
                dev.give("minecraft:obsidian", 4);
                dev.give("minecraft:iron_ingot", 21);
                dev.give("minecraft:diamond", 3);
                dev.give("minecraft:gold_ingot", 9);
                dev.give("minecraft:cobblestone", 64);
                dev.give("minecraft:oak_planks", 32);
                dev.give("minecraft:torch", 16);
                dev.give("minecraft:bread", 12);
            }
        });
        sleep(200); // advancement / recipe toasts
        act(new Runnable() {
            public void run() {
                TodoStore store = Core.store();
                store.entries.add(TodoEntry.note("Build a nether portal"));
                store.entries.add(TodoEntry.item(mc().stackById("minecraft:obsidian"), 10));
                store.entries.add(TodoEntry.item(mc().stackById("minecraft:flint_and_steel"), 1));
                store.entries.add(TodoEntry.item(mc().stackById("minecraft:iron_ingot"), 32));
                store.entries.add(TodoEntry.item(mc().stackById("minecraft:diamond"), 5));
                store.save();
                Core.recount(null);
                dev.openInventory();
            }
        });
        sleep(10);
        act(new Runnable() {
            public void run() {
                Core.recount(dev.screen());
                cx = mc().screenWidth() / 2.0 + 60;
                cy = mc().screenHeight() / 2.0 - 30;
                moveTo(cx, cy, 1);
                cursor = true;
                recording = true;
                frame = 0;
            }
        });
        mark("start");
        sleep(22);
        // Alt+click the gold ingots in the hotbar
        act(new Runnable() {
            public void run() {
                double[] p = hotbar(4);
                moveTo(p[0], p[1], 16);
            }
        });
        sleep(20);
        mark("add");
        act(new Runnable() {
            public void run() {
                panel().addItem(mc().stackById("minecraft:gold_ingot"), 0);
            }
        });
        sleep(14);
        // mouse wheel on the new row's counter
        then(new Step() {
            public boolean run() throws Exception {
                moveTo(countX(), rowY(5), 12);
                return true;
            }
        });
        sleep(16);
        mark("wheel");
        for (int i = 0; i < 5; i++) {
            then(new Step() {
                public boolean run() throws Exception {
                    TodoEntry e = Core.store().entries.get(5);
                    e.target = e.target == 64 ? 48 : e.target == 48 ? 32 : e.target - 2;
                    Core.store().save();
                    return true;
                }
            });
            sleep(4);
        }
        act(new Runnable() {
            public void run() {
                moveTo(mc().screenWidth() / 2.0 + 60, mc().screenHeight() / 2.0 - 40, 10);
            }
        });
        sleep(14);
        // close the inventory: the HUD keeps counting while playing
        mark("hud");
        act(new Runnable() {
            public void run() {
                cursor = false;
                dev.closeScreen();
            }
        });
        sleep(14);
        for (int i = 0; i < 6; i++) {
            act(new Runnable() {
                public void run() {
                    dev.give("minecraft:obsidian", 1);
                }
            });
            sleep(6);
        }
        act(new Runnable() {
            public void run() {
                dev.give("minecraft:flint_and_steel", 1);
            }
        });
        sleep(26);
        // open the inventory again and tick off the note
        mark("reopen");
        act(new Runnable() {
            public void run() {
                dev.openInventory();
            }
        });
        sleep(2);
        then(new Step() {
            public boolean run() throws Exception {
                Core.recount(dev.screen());
                cx = mc().screenWidth() / 2.0 + 40;
                cy = mc().screenHeight() / 2.0 + 10;
                moveTo(cx, cy, 1);
                cursor = true;
                return true;
            }
        });
        sleep(10);
        then(new Step() {
            public boolean run() throws Exception {
                moveTo(checkX(), rowY(0), 16);
                return true;
            }
        });
        sleep(20);
        mark("check");
        then(new Step() {
            public boolean run() throws Exception {
                panel().mouseClicked(dev.screen(), checkX(), rowY(0), 0);
                panel().mouseReleased(dev.screen(), checkX(), rowY(0), 0);
                return true;
            }
        });
        sleep(8);
        act(new Runnable() {
            public void run() {
                moveTo(mc().screenWidth() / 2.0 + 50, mc().screenHeight() / 2.0 - 50, 14);
            }
        });
        sleep(30);
        mark("end");
        act(new Runnable() {
            public void run() {
                recording = false;
            }
        });
        sleep(40); // let the last screenshots be written
    }

    private void finish() {
        Core.devTick = null;
        try {
            Path dir = dev.gameDir();
            Files.write(dir.resolve("screenshots").resolve("gif_marks.txt"), marks);
            Files.write(dir.resolve("selftest_result.txt"), java.util.Collections.singletonList("GIF DONE frames=" + frame));
        } catch (Exception e) {
            Log.error("GIF could not write result", e);
        }
        dev.stop();
    }
}
