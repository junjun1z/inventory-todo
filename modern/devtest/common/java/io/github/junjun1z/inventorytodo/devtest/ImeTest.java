package io.github.junjun1z.inventorytodo.devtest;

import java.awt.Rectangle;
import java.awt.Robot;
import java.awt.event.KeyEvent;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import io.github.junjun1z.inventorytodo.core.Core;
import io.github.junjun1z.inventorytodo.core.Keys;
import io.github.junjun1z.inventorytodo.core.Log;
import io.github.junjun1z.inventorytodo.core.Settings;
import io.github.junjun1z.inventorytodo.core.TextField;
import io.github.junjun1z.inventorytodo.core.TodoEntry;
import io.github.junjun1z.inventorytodo.core.TodoPanel;
import io.github.junjun1z.inventorytodo.core.TodoStore;

/**
 * IME test (selftest.flag = "ime"): focuses each panel text field, checks that the Windows IME of the game window is
 * enabled (IMBlocker's focus owner and ImmGetContext), types romaji with the real keyboard (java.awt.Robot) and checks
 * that kana arrive. Without IMBlocker the IME is switched on for the game window only and restored afterwards.
 */
final class ImeTest {

    private final DevPlatform dev;
    private final List<String> log = new ArrayList<>();
    private int fails, step, wait, waited, fieldNo;
    private Robot robot;
    private Object screen;
    private boolean imb;
    private Boolean savedOpen;
    private Integer savedConv;

    private static final String[] FIELDS = { "note", "row", "search", "prompt" };

    ImeTest(DevPlatform dev) {
        this.dev = dev;
    }

    private void check(String name, boolean ok, Object detail) {
        String s = (ok ? "[OK]   " : "[FAIL] ") + name + (detail == null ? "" : "  -> " + detail);
        log.add(s);
        Log.info("IMETEST " + s);
        if (!ok) fails++;
    }

    private void info(String s) {
        log.add("[INFO] " + s);
        Log.info("IMETEST [INFO] " + s);
    }

    private static TodoPanel panel() {
        return TodoPanel.INSTANCE;
    }

    private static Object getf(String f) throws Exception {
        Field fl = TodoPanel.class.getDeclaredField(f);
        fl.setAccessible(true);
        return fl.get(panel());
    }

    private static Object call(String name, Class<?>[] types, Object... args) throws Exception {
        Method m = TodoPanel.class.getDeclaredMethod(name, types);
        m.setAccessible(true);
        return m.invoke(panel(), args);
    }

    private TextField focused() throws Exception {
        Method m = TodoPanel.class.getDeclaredMethod("focusedField");
        m.setAccessible(true);
        return (TextField) m.invoke(panel());
    }

    // ------------------------------------------------------------ Windows IMM (in this process only)

    private static com.sun.jna.Pointer hwnd() {
        com.sun.jna.Pointer h = com.sun.jna.Function.getFunction("user32", "GetActiveWindow")
            .invokePointer(new Object[0]);
        if (h == null) h = com.sun.jna.Function.getFunction("user32", "GetForegroundWindow")
            .invokePointer(new Object[0]);
        return h;
    }

    private static boolean foreground() {
        com.sun.jna.Pointer a = com.sun.jna.Function.getFunction("user32", "GetActiveWindow")
            .invokePointer(new Object[0]);
        com.sun.jna.Pointer f = com.sun.jna.Function.getFunction("user32", "GetForegroundWindow")
            .invokePointer(new Object[0]);
        return a != null && a.equals(f);
    }

    /** [has context, open status, conversion mode] or null without a context */
    private static int[] imeState() {
        com.sun.jna.Pointer h = hwnd();
        com.sun.jna.Pointer himc = com.sun.jna.Function.getFunction("imm32", "ImmGetContext")
            .invokePointer(new Object[] { h });
        if (himc == null) return null;
        try {
            int open = com.sun.jna.Function.getFunction("imm32", "ImmGetOpenStatus")
                .invokeInt(new Object[] { himc });
            com.sun.jna.ptr.IntByReference conv = new com.sun.jna.ptr.IntByReference(), sent = new com.sun.jna.ptr.IntByReference();
            com.sun.jna.Function.getFunction("imm32", "ImmGetConversionStatus")
                .invokeInt(new Object[] { himc, conv, sent });
            return new int[] { 1, open, conv.getValue() };
        } finally {
            com.sun.jna.Function.getFunction("imm32", "ImmReleaseContext")
                .invokeInt(new Object[] { h, himc });
        }
    }

    private static void setIme(boolean open, int conv) {
        com.sun.jna.Pointer h = hwnd();
        com.sun.jna.Pointer himc = com.sun.jna.Function.getFunction("imm32", "ImmGetContext")
            .invokePointer(new Object[] { h });
        if (himc == null) return;
        try {
            com.sun.jna.Function.getFunction("imm32", "ImmSetOpenStatus")
                .invokeInt(new Object[] { himc, open ? 1 : 0 });
            if (conv >= 0) com.sun.jna.Function.getFunction("imm32", "ImmSetConversionStatus")
                .invokeInt(new Object[] { himc, conv, 0 });
        } finally {
            com.sun.jna.Function.getFunction("imm32", "ImmReleaseContext")
                .invokeInt(new Object[] { h, himc });
        }
    }

    private static String fmt(int[] s) {
        return s == null ? "no IME context (IME blocked)" : "context, open=" + s[1] + ", conversion=0x" + Integer.toHexString(s[2]);
    }

    private static Class<?> imbClass(String n) {
        try {
            return Class.forName(n);
        } catch (Throwable t) {
            try {
                return Class.forName(n, false, Thread.currentThread()
                    .getContextClassLoader());
            } catch (Throwable t2) {
                return null;
            }
        }
    }

    private static String focusOwner() {
        try {
            Class<?> fm = imbClass("io.github.reserveword.imblocker.common.gui.FocusManager");
            Object o = fm.getMethod("getFocusOwner")
                .invoke(null);
            if (o == null) return "null";
            Object pref = o.getClass()
                .getMethod("getPreferredState")
                .invoke(o);
            return o.getClass()
                .getName() + " preferredState=" + pref;
        } catch (Throwable t) {
            return "? " + t;
        }
    }

    /** Screenshot of the game window including OS windows (IME candidates): Robot, or an external helper */
    private void desktopShot(String name) {
        try {
            com.sun.jna.Pointer h = hwnd();
            int[] r = new int[4];
            com.sun.jna.Memory m = new com.sun.jna.Memory(16);
            com.sun.jna.Function.getFunction("user32", "GetWindowRect")
                .invokeInt(new Object[] { h, m });
            for (int i = 0; i < 4; i++) r[i] = m.getInt(i * 4);
            if (robot != null) {
                double dpi = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment()
                    .getDefaultScreenDevice()
                    .getDefaultConfiguration()
                    .getDefaultTransform()
                    .getScaleX();
                java.awt.image.BufferedImage img = robot.createScreenCapture(new Rectangle((int) (r[0] / dpi), (int) (r[1] / dpi), (int) ((r[2] - r[0]) / dpi), (int) ((r[3] - r[1]) / dpi)));
                javax.imageio.ImageIO.write(img, "png", dev.gameDir()
                    .resolve(name + ".png")
                    .toFile());
            } else {
                // headless AWT (Forge): ask the helper script started with the test to capture the screen
                Files.write(dev.gameDir()
                    .resolve("ime_shot_request.txt"), (name + " " + r[0] + " " + r[1] + " " + (r[2] - r[0]) + " " + (r[3] - r[1])).getBytes(StandardCharsets.UTF_8));
            }
        } catch (Throwable t) {
            info("desktop shot failed: " + t);
        }
    }

    private void press(int vk, boolean down) {
        if (robot != null) {
            if (down) robot.keyPress(vk);
            else robot.keyRelease(vk);
            return;
        }
        int win = vk == KeyEvent.VK_ENTER ? 0x0D : vk; // other used codes match Windows virtual keys
        com.sun.jna.Function.getFunction("user32", "keybd_event")
            .invokeVoid(new Object[] { (byte) win, (byte) 0, down ? 0 : 2, null });
        try {
            Thread.sleep(30);
        } catch (InterruptedException ignored) {}
    }

    private void tapAltAndFocus() {
        press(KeyEvent.VK_ALT, true);
        dev.focusWindow();
        press(KeyEvent.VK_ALT, false);
    }

    private void key(int vk) {
        // never type into another window
        if (!foreground()) {
            info("game window not in front: key " + vk + " not sent");
            return;
        }
        if (vk == KeyEvent.VK_KANJI && robot != null) {
            robot.keyPress(vk); // may throw: caller falls back
            robot.keyRelease(vk);
            return;
        }
        press(vk, true);
        press(vk, false);
    }

    // ------------------------------------------------------------ steps

    void tick() {
        if (wait > 0) {
            wait--;
            return;
        }
        screen = dev.screen();
        try {
            run();
        } catch (Throwable t) {
            check("Exception at step " + step, false, t);
            Log.error("IMETEST exception", t);
            finish();
        }
    }

    private void openField(String kind) throws Exception {
        TodoStore store = Core.store();
        if (kind.equals("note")) {
            // the "+ Note" button through the normal click path
            panel().isOverPanel(screen, -1, -1);
            int px = (Integer) getf("px"), py = (Integer) getf("py"), ph = (Integer) getf("ph");
            panel().mouseClicked(screen, px + 8, py + ph - 14 + 5, 0);
            panel().mouseReleased(screen, px + 8, py + ph - 14 + 5, 0);
        } else if (kind.equals("row")) {
            int idx = store.entries.size() - 1;
            call("startEdit", new Class<?>[] { int.class, boolean.class }, idx, false);
            TextField f = focused();
            if (f != null) f.keyPressed(Keys.END);
        } else if (kind.equals("search")) {
            call("openSearch", new Class<?>[0]);
        } else {
            Consumer<String> ok = v -> {};
            call("askName", new Class<?>[] { String.class, String.class, Consumer.class }, "IME test name", "", ok);
        }
    }

    private void run() throws Exception {
        Settings cfg = Core.settings();
        TodoStore store = Core.store();
        switch (step) {
            case 0:
                if (!dev.inWorld()) {
                    if (++waited % 100 == 1) Log.info("IMETEST waiting for world");
                    if (screen != null && waited == 100) dev.loadWorld("invtodo_selftest");
                    return;
                }
                if (screen != null && ++waited < 200) {
                    dev.closeScreen();
                    return;
                }
                imb = imbClass("io.github.reserveword.imblocker.common.gui.FocusManager") != null;
                info("version=" + dev.versionName() + ", IMBlocker " + (imb ? "installed" : "not installed"));
                dev.prepareShowcase();
                cfg.mode = Settings.Mode.FOLLOW;
                cfg.minimized = false;
                cfg.hudEnabled = false;
                cfg.save();
                store.ensureLoaded();
                store.entries.clear();
                store.save();
                System.setProperty("java.awt.headless", "false");
                try {
                    robot = new Robot();
                    robot.setAutoDelay(30);
                } catch (Throwable t) {
                    robot = null;
                    info("Robot unavailable (" + t + "): keys through keybd_event");
                }
                tapAltAndFocus();
                dev.openInventory();
                step++;
                wait = 30;
                return;
            case 1: {
                check("Inventory open", screen != null, screen);
                int[] s = imeState();
                info("no field focused: " + fmt(s) + (imb ? ", IMBlocker focus owner " + focusOwner() : ""));
                if (imb) check("IMBlocker blocks the IME while no field is focused", s == null, fmt(s));
                else if (s != null) {
                    savedOpen = s[1] != 0;
                    savedConv = s[2];
                }
                fieldNo = 0;
                waited = 0;
                step = 10;
                return;
            }
            // ---- one round per field: open, check IME, type romaji, commit composition, check text
            case 10: {
                if (fieldNo >= FIELDS.length) {
                    step = 30;
                    return;
                }
                if (!foreground() && ++waited < 400) {
                    if (waited % 40 == 0) {
                        info("game window not in front, retrying");
                        tapAltAndFocus();
                    }
                    return;
                }
                waited = 0;
                openField(FIELDS[fieldNo]);
                step++;
                wait = 10;
                return;
            }
            case 11: {
                String kind = FIELDS[fieldNo];
                TextField f = focused();
                check(kind + ": text field focused", f != null, null);
                if (f == null) {
                    fieldNo++;
                    step = 10;
                    return;
                }
                if (!kind.equals("row")) f.setText("");
                int[] s = imeState();
                if (imb) {
                    String owner = focusOwner();
                    check(kind + ": IMBlocker focus owner is a vanilla text field wanting the IME", owner.contains("preferredState=true"), owner);
                    check(kind + ": IME enabled for the game window", s != null, fmt(s));
                } else info(kind + ": " + fmt(s));
                step++;
                wait = 6;
                return;
            }
            case 12: {
                // the player turns the Japanese input on (Hankaku/Zenkaku key) if it is off
                int[] s = imeState();
                if (s != null && s[1] == 0) {
                    try {
                        key(KeyEvent.VK_KANJI);
                    } catch (IllegalArgumentException e) {
                        info("Robot cannot press Hankaku/Zenkaku");
                    }
                    step = 120;
                    wait = 6;
                    return;
                }
                step = 121;
                return;
            }
            case 120: {
                int[] s = imeState();
                info(FIELDS[fieldNo] + ": after the Hankaku/Zenkaku key: " + fmt(s));
                if (s != null && s[1] == 0) {
                    // key not delivered: open the IME of the game window directly (game process only)
                    setIme(true, imb ? -1 : 0x19);
                    info(FIELDS[fieldNo] + ": IME opened through ImmSetOpenStatus: " + fmt(imeState()));
                }
                step = 121;
                return;
            }
            case 121: {
                key(KeyEvent.VK_K);
                key(KeyEvent.VK_A);
                key(KeyEvent.VK_N);
                key(KeyEvent.VK_A);
                step = 13;
                wait = 15;
                return;
            }
            case 13: {
                String kind = FIELDS[fieldNo];
                info(kind + " while composing: " + fmt(imeState()) + ", field text '" + focused().getText() + "'");
                desktopShot("ime_" + kind + "_composing" + (imb ? "_imb" : "_noimb"));
                waited = 0;
                step = 131;
                return;
            }
            case 131: {
                // wait for the helper's screenshot (if one was requested)
                if (Files.exists(dev.gameDir()
                    .resolve("ime_shot_request.txt")) && ++waited < 60) return;
                waited = 0;
                key(KeyEvent.VK_ENTER); // commits the composition only
                step = 14;
                wait = 15;
                return;
            }
            case 14: {
                String kind = FIELDS[fieldNo];
                TextField f = focused();
                String t = f == null ? null : f.getText();
                boolean kana = false;
                if (t != null) for (char c : t.toCharArray())
                    if ((c >= 0x3040 && c <= 0x30FF) || (c >= 0xFF61 && c <= 0xFF9F) || (c >= 0x4E00 && c <= 0x9FFF)) kana = true;
                check(kind + ": Japanese text typed with the IME arrives in the field", kana, t);
                dev.screenshot("ime_" + kind + "_typed" + (imb ? "_imb" : "_noimb"));
                if (f != null) {
                    // panel keeps swallowing keys while typing: E must not close the inventory (IME off for this)
                    setIme(false, -1);
                    key(KeyEvent.VK_E);
                }
                step++;
                wait = 10;
                return;
            }
            case 15: {
                String kind = FIELDS[fieldNo];
                check(kind + ": inventory key swallowed while typing", dev.screen() != null && focused() != null, dev.screen());
                if (kind.equals("note") || kind.equals("row")) panel().keyPressed(screen, Keys.ENTER);
                else panel().keyPressed(screen, Keys.ESCAPE);
                step++;
                wait = 10;
                return;
            }
            case 16: {
                String kind = FIELDS[fieldNo];
                check(kind + ": field closed", focused() == null, null);
                if (kind.equals("note") || kind.equals("row")) {
                    TodoEntry last = store.entries.isEmpty() ? null : store.entries.get(store.entries.size() - 1);
                    check(kind + ": row saved with the Japanese text", last != null && last.text != null && !last.text.matches("[ -~]*"), last == null ? null : last.text);
                }
                int[] s = imeState();
                if (imb) check(kind + ": IME blocked again after leaving the field", s == null, fmt(s) + ", owner " + focusOwner());
                fieldNo++;
                step = 10;
                return;
            }
            case 30:
                dev.screenshot("ime_rows" + (imb ? "_imb" : "_noimb"));
                if (!imb && savedOpen != null) setIme(savedOpen, savedConv);
                finish();
                return;
            default:
                finish();
        }
    }

    private void finish() {
        Core.devTick = null;
        try {
            if (!imb && savedOpen != null) setIme(savedOpen, savedConv);
        } catch (Throwable ignored) {}
        try {
            List<String> out = new ArrayList<>(log);
            out.add(fails == 0 ? "ALL PASSED" : "FAILED: " + fails);
            Files.write(dev.gameDir()
                .resolve("selftest_result.txt"), out, StandardCharsets.UTF_8);
            Files.deleteIfExists(Core.mc()
                .configDir()
                .resolve("selftest.flag"));
        } catch (Exception e) {
            Log.error("IMETEST could not write results", e);
        }
        dev.stop();
    }
}
