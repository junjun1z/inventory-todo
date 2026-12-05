package io.github.junjun1z.inventorytodo.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.junjun1z.inventorytodo.share.ShareClient;
import io.github.junjun1z.inventorytodo.share.ShareServer;

/**
 * /invtodo opconfig: the server settings on their own screen (same look as What Hit Me?'s /whm config). Groups, one
 * row per setting with a checkbox or a number field and a reset to the default; the description on hover. Every
 * change is sent as an opconfig command (the server checks the permission) and shows up when the server sends the new
 * values back. Hosted by a plain GuiScreen ({@link Mc#openSettingsScreen}).
 */
public final class ServerSettingsScreen {

    /** Groups and their settings in display order */
    static final String[][] GROUPS = {
        { "general", "requireMod", "playersCanEdit", "personalList", "sharedLists", "allowSendRows", "maxChestRows" },
        { "oprows", "playersCanDeleteOpRows", "playersCanEditOpRows", "opRowsManualDone", "deleteDoneOpRows",
            "autoRemoveDoneOpRows" },
        { "shared", "maxListsPerPlayer", "maxRowsPerList" },
        { "display", "hudForceServerList", "tabNameMine", "tabNameShared", "tabNameServer" } };

    private static final int M = 4;
    private static final int MAX_W = 420;
    private static final int BH = 13;
    private static final int SROW = 14;
    private static final long WAIT_MS = 4000;
    private static final ShareServer.Config DEFAULTS = new ShareServer.Config();

    /** The screen drawn last and not closed (self-test), null when none */
    public static volatile ServerSettingsScreen current;
    private static boolean openNextTick;
    private static Object openParent;

    private final Map<String, int[]> areas = new LinkedHashMap<>();
    private final Map<String, Runnable> actions = new HashMap<>();
    private final Map<String, TextField> fields = new HashMap<>();
    /** Sent values not yet confirmed by the server: key -> {value, time} */
    private final Map<String, Object[]> pending = new HashMap<>();
    private TextField focused;
    private boolean close;
    private int scroll, maxScroll, frames;
    private Gfx g;
    private int mx, my, w;
    private List<String> tip;
    private String status = "";
    private boolean statusOk = true;
    private long statusAt;

    private static String tr(String key, Object... args) {
        return Core.mc()
            .tr(key, args);
    }

    private static ShareClient share() {
        return ShareClient.INSTANCE;
    }

    // ------------------------------------------------------------ opening

    /** Opens the screen on the next client tick (parent = screen to return to, null = none) */
    public static void openLater(Object parent) {
        // only the own inventory can be shown again (other containers are closed on the server)
        openParent = parent != null && Core.mc()
            .isPlayerInventory(parent) ? parent : null;
        openNextTick = true;
    }

    /** Called every client tick; false when this version has no host screen (the caller falls back) */
    public static boolean tick() {
        if (!openNextTick) return true;
        openNextTick = false;
        Object p = openParent;
        openParent = null;
        try {
            return Core.mc()
                .openSettingsScreen(new ServerSettingsScreen(), p);
        } catch (Throwable t) {
            Log.warn("Settings screen could not open", t);
            return false;
        }
    }

    /** The settings can be changed from here: the server has the mod and says I am an OP */
    public static boolean canEdit() {
        return share().hasServerMod() && share().isOp();
    }

    // ------------------------------------------------------------ values

    /** Value shown for a key: the sent one until the server answers */
    public String value(String key) {
        Object[] p = pending.get(key);
        return p != null ? (String) p[0]
            : share().serverConfig()
                .get(key);
    }

    /** Sends a change (like the controls); false when refused here */
    public boolean setValue(String key, String v) {
        if (ShareServer.Config.key(key) == null) return false;
        if (!canEdit()) {
            flash(tr("inventorytodo.op.settings.noop"), false);
            return false;
        }
        if (ShareServer.Config.isText(key)) {
            v = ShareServer.Config.cleanText(v);
            if (v.codePointCount(0, v.length()) > ShareServer.Config.MAX_TAB) {
                flash(tr("inventorytodo.op.config.too_long", ShareServer.Config.MAX_TAB), false);
                return false;
            }
        } else if (!ShareServer.Config.isBool(key)) {
            int n;
            try {
                n = Integer.parseInt(v.trim());
            } catch (NumberFormatException e) {
                n = -1;
            }
            int[] r = ShareServer.Config.range(key);
            if (n < r[0] || n > r[1]) {
                flash(tr("inventorytodo.op.settings.range", r[0], r[1]), false);
                return false;
            }
            v = String.valueOf(n);
        }
        if (v.equals(value(key))) return true;
        pending.put(key, new Object[] { v, System.currentTimeMillis() });
        String arg = ShareServer.Config.isText(key) ? "\"" + v.replace("\\", "\\\\")
            .replace("\"", "\\\"") + "\"" : v;
        share().sendCommand("opconfig " + key + " " + arg);
        return true;
    }

    /** Back to the built-in default */
    public boolean reset(String key) {
        return setValue(key, DEFAULTS.get(key));
    }

    private void checkPending() {
        long now = System.currentTimeMillis();
        for (String k : new ArrayList<>(pending.keySet())) {
            Object[] p = pending.get(k);
            String server = share().serverConfig()
                .get(k);
            if (p[0].equals(server)) {
                pending.remove(k);
                flash(tr("inventorytodo.op.settings.saved", label(k), shown(k, server)), true);
            } else if (now - (Long) p[1] > WAIT_MS) {
                pending.remove(k);
                TextField f = fields.get(k);
                if (f != null && f != focused) f.setText(server);
                flash(tr("inventorytodo.op.settings.failed", label(k)), false);
            }
        }
    }

    private void flash(String text, boolean ok) {
        status = text;
        statusOk = ok;
        statusAt = System.currentTimeMillis();
    }

    private static String label(String key) {
        return tr("inventorytodo.op.setting." + key);
    }

    private static String shown(String key, String v) {
        if (ShareServer.Config.isText(key))
            return v == null || v.isEmpty() ? tr("inventorytodo.op.settings.default_name") : v;
        return ShareServer.Config.isBool(key)
            ? tr(Boolean.parseBoolean(v) ? "inventorytodo.state.on" : "inventorytodo.state.off")
            : v;
    }

    // ------------------------------------------------------------ focus

    private void setFocus(TextField f) {
        if (focused == f) return;
        if (focused != null) {
            applyField(focused);
            focused.setFocused(false);
        }
        focused = f;
        if (f != null) f.setFocused(true);
        Core.mc()
            .setTextInputActive(this, f != null);
    }

    private void applyField(TextField f) {
        for (Map.Entry<String, TextField> e : fields.entrySet()) {
            if (e.getValue() != f) continue;
            String t = f.getText()
                .trim();
            if (ShareServer.Config.isText(e.getKey())) {
                if (!setValue(e.getKey(), t)) f.setText(value(e.getKey()));
            } else if (t.isEmpty()) f.setText(value(e.getKey()));
            else if (!setValue(e.getKey(), t)) f.setText(value(e.getKey()));
            return;
        }
    }

    // ------------------------------------------------------------ host calls

    public boolean wantsClose() {
        return close;
    }

    public void closed() {
        setFocus(null);
        if (current == this) current = null;
    }

    public boolean mouseDown(int button, double x, double y) {
        if (button != 0) return false;
        List<String> ids = new ArrayList<>(areas.keySet());
        for (int i = ids.size() - 1; i >= 0; i--) {
            int[] r = areas.get(ids.get(i));
            if (x >= r[0] && x < r[2] && y >= r[1] && y < r[3]) {
                Runnable a = actions.get(ids.get(i));
                if (a != null) a.run();
                return true;
            }
        }
        setFocus(null);
        return false;
    }

    public boolean scroll(double x, double y, double delta) {
        if (delta == 0) return false;
        scroll = Math.max(0, Math.min(maxScroll, scroll + (delta > 0 ? -1 : 1)));
        return true;
    }

    public boolean key(int key) {
        if (key == Keys.ESCAPE) {
            if (focused != null) setFocus(null);
            else close = true;
            return true;
        }
        if (key == Keys.ENTER || key == Keys.KP_ENTER) {
            setFocus(null);
            return true;
        }
        return focused != null && focused.keyPressed(key);
    }

    public boolean typed(char c) {
        return focused != null && focused.charTyped(c);
    }

    // ------------------------------------------------------------ self-test

    public int frames() {
        return frames;
    }

    public String status() {
        return status.replaceAll("§.", "");
    }

    public int[] area(String id) {
        return areas.get(id);
    }

    public List<String> areaIds() {
        return new ArrayList<>(areas.keySet());
    }

    /** Clicks an element of the last frame by id; false when it was not shown */
    public boolean press(String id) {
        Runnable a = actions.get(id);
        if (a == null) return false;
        a.run();
        return true;
    }

    public TextField field(String key) {
        return fields.get(key);
    }

    /** Scrolls so that a setting is the first row shown (self-test, screenshots) */
    public void scrollTo(String key) {
        int i = 0;
        for (String[] grp : GROUPS) {
            i++;
            for (int k = 1; k < grp.length; k++, i++) if (grp[k].equals(key)) {
                scroll = Math.max(0, i - 1);
                return;
            }
        }
    }

    public void focusField(String key) {
        TextField f = fields.get(key);
        if (f != null) setFocus(f);
    }

    // ------------------------------------------------------------ drawing

    private boolean hover(int x0, int y0, int x1, int y1) {
        return mx >= x0 && mx < x1 && my >= y0 && my < y1;
    }

    private void onClick(String id, int x0, int y0, int x1, int y1, Runnable r) {
        areas.remove(id);
        areas.put(id, new int[] { x0, y0, x1, y1 });
        actions.put(id, r);
    }

    private void text(String s, int x, int y, int maxW, int argb) {
        if (maxW <= 0) return;
        g.text(g.textWidth(s) > maxW ? g.trim(s, maxW - g.textWidth("...")) + "..." : s, x, y, argb, true);
    }

    private int buttonWidth(String label) {
        return Math.max(BH + 4, g.textWidth(label) + 10);
    }

    private void button(String id, String label, int x, int y, int bw, boolean enabled, Runnable r) {
        boolean over = enabled && hover(x, y, x + bw, y + BH);
        g.fill(x, y, x + bw, y + BH, enabled ? (over ? 0xFFA0A0A0 : 0xFF707070) : 0xFF404040);
        g.fill(x + 1, y + 1, x + bw - 1, y + BH - 1, enabled ? (over ? 0xFF5A5A8C : 0xFF3A3A4A) : 0xFF262626);
        String l = g.trim(label, bw - 4);
        g.text(l, x + (bw - g.textWidth(l)) / 2, y + 3, enabled ? (over ? 0xFFFFFFA0 : 0xFFFFFFFF) : 0xFF707070, true);
        if (enabled) onClick(id, x, y, x + bw, y + BH, r);
    }

    private void checkbox(String id, String label, int x, int y, boolean value, boolean enabled, Runnable toggle) {
        int cw = 12 + g.textWidth(label) + 3;
        boolean over = enabled && hover(x, y, x + cw, y + 10);
        g.fill(x, y, x + 10, y + 10, over ? 0xFFE0E0E0 : enabled ? 0xFFA0A0A0 : 0xFF505050);
        g.fill(x + 1, y + 1, x + 9, y + 9, 0xFF101010);
        if (value) g.fill(x + 3, y + 3, x + 7, y + 7, enabled ? 0xFF55FF55 : 0xFF407040);
        g.text(label, x + 13, y + 1, enabled ? (over ? 0xFFFFFFA0 : 0xFFE0E0E0) : 0xFF808080, true);
        if (enabled) onClick(id, x, y, x + cw, y + 10, toggle);
    }

    private void tooltip(List<String> lines) {
        tip = lines;
    }

    private List<String> wrap(String s, int width) {
        List<String> out = new ArrayList<>();
        String line = "";
        for (String word : s.split(" ")) {
            String next = line.isEmpty() ? word : line + " " + word;
            if (!line.isEmpty() && g.textWidth(next) > width) {
                out.add(line);
                line = word;
            } else line = next;
        }
        if (!line.isEmpty()) out.add(line);
        // long words without spaces (CJK): cut by width
        List<String> cut = new ArrayList<>();
        for (String l : out) {
            while (g.textWidth(l) > width) {
                String part = g.trim(l, width);
                if (part.isEmpty()) break;
                cut.add(part);
                l = l.substring(part.length());
            }
            cut.add(l);
        }
        return cut;
    }

    public void render(Gfx gfx, int width, int height, int mouseX, int mouseY) {
        current = this;
        frames++;
        g = gfx;
        w = width;
        mx = mouseX;
        my = mouseY;
        areas.clear();
        actions.clear();
        tip = null;
        try {
            checkPending();
            renderImpl(width, height);
        } catch (Throwable t) {
            Log.warn("Settings screen failed", t);
            close = true;
        }
    }

    private void renderImpl(int width, int height) {
        g.fill(0, 0, width, height, 0xC0101018);
        // a readable column on wide screens
        int x0 = Math.max(M, (width - MAX_W) / 2);
        int x1 = width - x0;
        String title = "§6" + tr("inventorytodo.op.settings.title") + " §8- Inventory ToDo";
        text(title, x0, 6, x1 - x0, 0xFFFFFFFF);
        int top = 19;
        int btnY = height - BH - 3;
        int statusY = btnY - 11;
        int bottom = statusY - 3;
        renderList(x0, top, x1, bottom);
        String st;
        if (!canEdit()) st = "§c" + tr("inventorytodo.op.settings.noop");
        else if (!pending.isEmpty()) st = "§7" + tr("inventorytodo.op.settings.saving");
        else if (!status.isEmpty() && System.currentTimeMillis() - statusAt < 8000)
            st = (statusOk ? "§a" : "§c") + status;
        else st = "§8" + tr("inventorytodo.op.settings.help");
        String ld = tr("inventorytodo.op.settings.done");
        int dw = buttonWidth(ld);
        text(st, x0, statusY, x1 - x0, 0xFFFFFFFF);
        button("done", ld, x1 - dw, btnY, dw, true, () -> {
            setFocus(null);
            close = true;
        });
        if (tip != null && !tip.isEmpty()) {
            g.raise();
            g.tooltip(tip, mx, my);
        }
    }

    private void renderList(int x0, int top, int x1, int bottom) {
        g.fill(x0, top, x1, bottom, 0xFF505060);
        g.fill(x0 + 1, top + 1, x1 - 1, bottom - 1, 0xE0141420);
        int y = top + 4;
        for (String l : wrap("§8" + tr("inventorytodo.op.settings.hint"), x1 - x0 - 8)) {
            g.text(l, x0 + 4, y, 0xFFFFFFFF, true);
            y += 10;
        }
        y += 2;
        // rows: group headers (null key) and settings
        List<String[]> rows = new ArrayList<>();
        for (String[] grp : GROUPS) {
            rows.add(new String[] { grp[0], null });
            for (int i = 1; i < grp.length; i++) rows.add(new String[] { grp[0], grp[i] });
        }
        int fit = Math.max(1, (bottom - 2 - y) / SROW);
        maxScroll = Math.max(0, rows.size() - fit);
        scroll = Math.max(0, Math.min(scroll, maxScroll));
        int listTop = y;
        for (int i = scroll; i < rows.size() && i < scroll + fit; i++) {
            renderRow(rows.get(i), x0, y, x1);
            y += SROW;
        }
        // fields scrolled out of view lose the focus
        if (focused != null && !areas.containsKey("val:" + keyOf(focused))) setFocus(null);
        if (rows.size() > fit) {
            int sx = x1 - 4;
            int y1 = bottom - 2;
            g.fill(sx, listTop, sx + 2, y1, 0x60FFFFFF);
            int len = Math.max(4, (y1 - listTop) * fit / rows.size());
            int pos = listTop + (y1 - listTop - len) * scroll / Math.max(1, rows.size() - fit);
            g.fill(sx, pos, sx + 2, pos + len, 0xFFE0E0E0);
        }
    }

    private String keyOf(TextField f) {
        for (Map.Entry<String, TextField> e : fields.entrySet()) if (e.getValue() == f) return e.getKey();
        return "";
    }

    private void renderRow(String[] r, int x0, int ry, int x1) {
        boolean over = hover(x0 + 1, ry, x1 - 5, ry + SROW);
        if (r[1] == null) {
            g.fill(x0 + 1, ry, x1 - 5, ry + SROW - 1, 0x30FFFFFF);
            text("§6" + tr("inventorytodo.op.settings.group." + r[0]), x0 + 4, ry + 3, x1 - x0 - 10, 0xFFFFFFFF);
            return;
        }
        String k = r[1];
        if (over) g.fill(x0 + 1, ry, x1 - 5, ry + SROW, 0x20FFFFFF);
        boolean edit = canEdit();
        String cur = value(k);
        boolean bool = ShareServer.Config.isBool(k);
        // right: reset button column, then the value control
        int resetX = x1 - 7 - 12;
        if (edit && !DEFAULTS.get(k)
            .equals(cur)) {
            button("reset:" + k, "↺", resetX, ry, 12, true, () -> {
                setFocus(null);
                reset(k);
                TextField f = fields.get(k);
                if (f != null) f.setText(DEFAULTS.get(k));
            });
            if (hover(resetX, ry, resetX + 12, ry + BH))
                tooltip(listOf(tr("inventorytodo.op.settings.reset", shown(k, DEFAULTS.get(k)))));
        }
        int right = resetX - 6;
        int vx;
        if (bool) {
            boolean on = Boolean.parseBoolean(cur);
            String l = shown(k, cur);
            int cw = 12
                + Math.max(g.textWidth(tr("inventorytodo.state.on")), g.textWidth(tr("inventorytodo.state.off")))
                + 3;
            vx = right - cw;
            checkbox("val:" + k, l, vx, ry + 2, on, edit, () -> {
                setFocus(null);
                setValue(k, String.valueOf(!on));
            });
        } else {
            boolean text = ShareServer.Config.isText(k);
            TextField f = fields.get(k);
            if (f == null) {
                f = text ? new TextField(84, ShareServer.Config.MAX_TAB, false) : new TextField(48, 5, true);
                f.setFocused(false);
                f.setText(cur);
                fields.put(k, f);
            }
            if (focused != f && pending.get(k) == null) f.setText(cur);
            int fw = text ? 84 : 48;
            vx = right - fw;
            f.x = vx;
            f.y = ry + 1;
            f.width = fw;
            f.height = 11;
            if (edit) {
                f.draw(g, text ? defaultTabName(k) : DEFAULTS.get(k));
                final TextField ff = f;
                onClick("val:" + k, vx - 1, ry, vx + fw + 1, ry + SROW, () -> {
                    setFocus(ff);
                    ff.click(g, mx);
                });
                if (hover(vx, ry, vx + fw, ry + SROW)) {
                    if (text) tooltip(
                        listOf(
                            tr("inventorytodo.op.settings.text_hint", ShareServer.Config.MAX_TAB),
                            "§7" + tr("inventorytodo.op.settings.enter_text")));
                    else {
                        int[] rg = ShareServer.Config.range(k);
                        tooltip(
                            listOf(
                                tr("inventorytodo.op.settings.range", rg[0], rg[1]),
                                "§7" + tr("inventorytodo.op.settings.enter")));
                    }
                }
            } else text(text ? shown(k, cur) : cur, vx + 4, ry + 3, fw, 0xFF909090);
        }
        int labelX = x0 + 12;
        text((edit ? "§f" : "§7") + label(k), labelX, ry + 3, vx - labelX - 6, 0xFFFFFFFF);
        if (hover(labelX, ry, vx - 2, ry + SROW)) {
            List<String> t = new ArrayList<>();
            t.add("§e" + label(k));
            for (String l : wrap(tr("inventorytodo.op.setting." + k + ".desc"), Math.max(120, Math.min(240, w - 40))))
                t.add("§7" + l);
            t.add("§8" + tr("inventorytodo.op.settings.default", shown(k, DEFAULTS.get(k))));
            t.add("§8/invtodo opconfig " + k);
            tooltip(t);
        }
    }

    /** Translated default of a tab name setting (shown greyed in the empty field) */
    private static String defaultTabName(String key) {
        return tr(
            key.equals("tabNameMine") ? "inventorytodo.tab.mine"
                : key.equals("tabNameShared") ? "inventorytodo.tab.shared" : "inventorytodo.tab.server");
    }

    private static List<String> listOf(String... s) {
        List<String> l = new ArrayList<>();
        for (String x : s) l.add(x);
        return l;
    }
}
