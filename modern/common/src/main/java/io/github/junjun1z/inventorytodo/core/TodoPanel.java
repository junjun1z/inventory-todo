package io.github.junjun1z.inventorytodo.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

import io.github.junjun1z.inventorytodo.share.ChatShare;
import io.github.junjun1z.inventorytodo.share.ContainerMemory;
import io.github.junjun1z.inventorytodo.share.Proto;
import io.github.junjun1z.inventorytodo.share.Rules;
import io.github.junjun1z.inventorytodo.share.ShareClient;
import io.github.junjun1z.inventorytodo.share.ShareServer;

/**
 * The to-do panel drawn next to container screens. Version- and loader-independent: the loader glue code feeds
 * input events and a {@link Gfx} for drawing.
 */
public final class TodoPanel {

    public static final TodoPanel INSTANCE = new TodoPanel();

    // ---- sizes ----
    private static final int HEADER_H = 12;
    private static final int ROW_H = 18;
    private static final int FOOTER_H = 14;
    private static final int MINI = 20;
    private static final int SEARCH_ROWS = 4;
    private static final int SETTINGS_ROW_H = 14;
    private static final int MENU_ROW_H = 12;
    private static final int MIN_DOCKED_W = 100;
    private static final int MEMBERS_H = 11;
    private static final int TABS_H = 12;
    private static final int SEL_FOOTER_H = 41;

    // ---- colours (ARGB) ----
    private static final int C_BG = 0xE0101018;
    private static final int C_BORDER = 0xFF5A5A82;
    private static final int C_HEADER = 0xF0262640;
    private static final int C_ROW_HOVER = 0x30FFFFFF;
    private static final int C_BTN = 0xFF3A3A5C;
    private static final int C_BTN_HOVER = 0xFF5A5A8C;
    private static final int C_TEXT = 0xFFFFFFFF;
    private static final int C_TEXT_DONE = 0xFF808080;
    private static final int C_TEXT_HINT = 0xFF9090A0;
    private static final int C_TEXT_OFF = 0xFF707080;
    private static final int C_SELECT = 0xFF3C78E0;

    private final TodoStore store = Core.store();

    // ---- layout (screen coordinates, recomputed every time) ----
    private int px, py, pw, ph;
    private int listTop, rowsVisible;
    private int scroll;
    private int screenW, screenH;

    // ---- dragging ----
    private boolean dragging, dragMoved, dragFromMini;
    private double dragGrabX, dragGrabY, dragStartX, dragStartY;
    private float dragFracX, dragFracY;
    private long dragStartedAt;

    // ---- dragging the HUD's ghost frame ----
    private boolean hudDragging, hudDragMoved;
    private double hudGrabX, hudGrabY, hudStartX, hudStartY;
    private int hudDragW, hudDragH;
    private long hudDragStartedAt;

    // ---- editing ----
    private TextField field;
    private int editIndex = -1;
    private TodoEntry editEntry;
    private boolean editTarget;

    // ---- search ----
    private boolean searchOpen;
    private TextField searchField;
    private final List<Object> results = new ArrayList<>();
    private int resultScroll;
    private String computedQuery = "";
    private long queryChangedAt;

    // ---- settings page / context menu ----
    private boolean settingsOpen;
    /** The settings page shows the server settings (OPs) */
    private boolean serverPage, openServerPage;
    private Menu menu;

    // ---- sharing: selection mode and prompts ----
    private boolean selecting;
    private final Set<TodoEntry> selected = Collections.newSetFromMap(new IdentityHashMap<>());
    private Prompt prompt;

    // ---- feedback ----
    private int flashIndex = -1;
    private long flashUntil;
    private String message;
    private long messageUntil;

    private int tickCounter;
    private Gfx lastGfx;

    private TodoPanel() {}

    // =====================================================================
    // helpers
    // =====================================================================

    private static Mc mc() {
        return Core.mc();
    }

    private static Settings cfg() {
        return Core.settings();
    }

    private static String tr(String key, Object... args) {
        return mc().tr(key, args);
    }

    private static boolean active(Object screen) {
        return screen != null && mc() != null && mc().hasPlayer() && mc().isContainerScreen(screen);
    }

    private void prepare(Object screen) {
        store.ensureLoaded();
        syncEdit();
        layout(screen);
    }

    private static ShareClient share() {
        return ShareClient.INSTANCE;
    }

    /** Rows can change under the editor (shared lists): keep editing the same row object */
    private void syncEdit() {
        if (field == null || editEntry == null) return;
        int i = indexOf(editEntry);
        if (i < 0) {
            field = null;
            editIndex = -1;
            editEntry = null;
        } else editIndex = i;
    }

    private int indexOf(TodoEntry e) {
        for (int i = 0; i < store.entries.size(); i++) if (store.entries.get(i) == e) return i;
        return -1;
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    private boolean insidePanel(double mx, double my) {
        return inside(mx, my, px, py, pw, ph);
    }

    private static boolean isAddModifierDown() {
        String m = cfg().addModifier.toUpperCase(Locale.ROOT);
        if ("SHIFT".equals(m)) return mc().isShiftDown();
        if ("CTRL".equals(m)) return mc().isCtrlDown();
        return mc().isAltDown();
    }

    private static String modifierName() {
        String m = cfg().addModifier.toUpperCase(Locale.ROOT);
        if ("SHIFT".equals(m)) return "Shift";
        if ("CTRL".equals(m)) return "Ctrl";
        return "Alt";
    }

    /** Shows "locked" and returns false when the server settings do not allow a change */
    private boolean allowed(boolean ok) {
        if (!ok) showMessage(tr("inventorytodo.op.msg.locked"));
        return ok;
    }

    private void showMessage(String s) {
        message = s;
        messageUntil = System.currentTimeMillis() + 3000;
    }

    // =====================================================================
    // layout
    // =====================================================================

    private void layout(Object screen) {
        Settings s = cfg();
        int sw = mc().screenWidth(), sh = mc().screenHeight();
        screenW = sw;
        screenH = sh;
        if (s.minimized) {
            pw = MINI;
            ph = MINI;
        } else {
            pw = Math.min(s.panelWidth, sw - 4);
            if (s.mode != Settings.Mode.FREE) {
                int avail = mc().guiLeft(screen) - 6;
                if (avail >= MIN_DOCKED_W) pw = Math.min(pw, avail);
            }
            int membersH = (membersLine() ? MEMBERS_H : 0) + (tabsLine() ? TABS_H : 0);
            int footerH = footerH();
            int maxRowsByScreen = Math.max(1, (sh - 8 - HEADER_H - membersH - footerH) / ROW_H);
            int body;
            if (prompt != null) {
                body = promptHeight();
                rowsVisible = 0;
            } else if (settingsOpen) {
                body = settingsRows().size() * SETTINGS_ROW_H + 4;
                rowsVisible = 0;
            } else if (searchOpen) {
                body = 16 + SEARCH_ROWS * ROW_H + 2;
                rowsVisible = 0;
            } else if (viewTab() < 0) {
                body = 16;
                rowsVisible = 0;
            } else if (emptyView()) {
                body = 4 + 12 * (2 + share().invites()
                    .size());
                rowsVisible = 0;
            } else {
                rowsVisible = Math
                    .max(1, Math.min(store.entries.size(), Math.min(s.maxVisibleRows, maxRowsByScreen)));
                body = rowsVisible * ROW_H;
            }
            ph = HEADER_H + membersH + body + footerH;
        }
        switch (s.mode) {
            case LEFT:
                px = 2;
                py = mc().guiTop(screen);
                break;
            case FREE:
                px = s.freeX;
                py = s.freeY;
                break;
            case FOLLOW:
            default:
                px = mc().guiLeft(screen) - pw - 4;
                if (px < 2) px = 2;
                py = mc().guiTop(screen);
                break;
        }
        px = clamp(px, 0, Math.max(0, sw - pw));
        py = clamp(py, 0, Math.max(0, sh - ph));
        listTop = py + HEADER_H + (!s.minimized && membersLine() ? MEMBERS_H : 0) + (!s.minimized && tabsLine() ? TABS_H : 0);
        scroll = clamp(scroll, 0, Math.max(0, store.entries.size() - rowsVisible));
    }

    /** Members line under the header while a shared list is shown */
    private boolean membersLine() {
        return prompt == null && !settingsOpen && !searchOpen && share().active() != null;
    }

    /** Tab line (Mine / Shared / Server) under the header when the server has the mod and more than "Mine" exists */
    private boolean tabsLine() {
        ShareClient sc = share();
        return prompt == null && !settingsOpen && !searchOpen && sc.hasServerMod() && (sc.sharedTab() || sc.serverTab() || !sc.mineTab());
    }

    /** Tab whose content is shown: -1 = no tab at all (personal and shared lists off, no oplist) */
    private int viewTab() {
        ShareClient sc = share();
        if (sc.active() != null) {
            share().emptyShared = false;
            return sc.tabShown();
        }
        if (share().emptyShared && sc.sharedTab()) return ShareClient.TAB_SHARED;
        share().emptyShared = false;
        if (sc.personalOff()) return sc.sharedTab() ? ShareClient.TAB_SHARED : -1;
        return ShareClient.TAB_MINE;
    }

    /** The Shared tab without any shared list: "+ New shared list" instead of rows */
    private boolean emptyView() {
        return viewTab() == ShareClient.TAB_SHARED && share().active() == null;
    }

    /** No rows can be shown or added (empty Shared tab, or no list at all) */
    private boolean noRowsView() {
        return viewTab() < 0 || emptyView();
    }

    /** Visible tabs as {tab, x, w} (drawing and hit testing use the same list) */
    private List<int[]> tabRects() {
        ShareClient sc = share();
        List<Integer> tabs = new ArrayList<>();
        if (sc.mineTab()) tabs.add(ShareClient.TAB_MINE);
        if (sc.sharedTab()) tabs.add(ShareClient.TAB_SHARED);
        if (sc.serverTab()) tabs.add(ShareClient.TAB_SERVER);
        List<int[]> out = new ArrayList<>();
        if (tabs.isEmpty()) return out;
        int n = tabs.size(), avail = pw - 4 - 2 * (n - 1), need = 0;
        int[] w = new int[n];
        tightTabs = false;
        for (int i = 0; i < n; i++) need += w[i] = textW(tabLabel(tabs.get(i))) + (unseenMark(tabs.get(i)) ? 5 : 0);
        if (need + 4 * n > avail) {
            // narrow panel: the list marker without its space
            tightTabs = true;
            need = 0;
            for (int i = 0; i < n; i++) need += w[i] = textW(tabLabel(tabs.get(i))) + (unseenMark(tabs.get(i)) ? 5 : 0);
        }
        // padding 6, then 4, then 2 when the panel is narrow
        int pad = need + 6 * n <= avail ? 6 : need + 4 * n <= avail ? 4 : 2;
        need += pad * n;
        for (int i = 0; i < n; i++) w[i] += pad;
        if (need > avail) {
            // still too wide: only the widest tabs give up width (short names and the "!" stay whole)
            int[] sorted = w.clone();
            java.util.Arrays.sort(sorted);
            int rest = avail, left = n, cap = Integer.MAX_VALUE;
            for (int v : sorted) {
                if (v * left <= rest) {
                    rest -= v;
                    left--;
                } else {
                    cap = Math.max(14, rest / left);
                    break;
                }
            }
            for (int i = 0; i < n; i++) w[i] = Math.min(w[i], cap);
        }
        int x = px + 2;
        for (int i = 0; i < n; i++) {
            out.add(new int[] { tabs.get(i), x, w[i] });
            x += w[i] + 2;
        }
        return out;
    }

    /** Red "!" on a tab not shown whose lists got new rows */
    private boolean unseenMark(int tab) {
        return tab != viewTab() && share().tabUnseen(tab);
    }

    /** Tab text: its name, plus a marker on the shown Shared / Server tab (click again = list picker) */
    private String tabLabel(int tab) {
        String name = share().tabName(tab);
        return tab != ShareClient.TAB_MINE && tab == viewTab() ? name + (tightTabs ? "\u25be" : " \u25be") : name;
    }

    private boolean tightTabs;

    private int footerH() {
        return selecting && prompt == null && !settingsOpen && !searchOpen ? SEL_FOOTER_H : FOOTER_H;
    }

    private static int clamp(int v, int lo, int hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    // =====================================================================
    // hit testing
    // =====================================================================

    private enum HitType {
        NONE,
        BODY,
        MINI,
        HEADER,
        BTN_HELP,
        BTN_SETTINGS,
        BTN_HUD,
        BTN_MODE,
        BTN_MIN,
        ROW_CHECK,
        ROW_ICON,
        ROW_TEXT,
        ROW_COUNT,
        ROW_DEL,
        BTN_ADD_TEXT,
        BTN_ADD_ITEM,
        BTN_BACK,
        SEARCH_FIELD,
        SEARCH_RESULT,
        SETTING,
        TITLE,
        MEMBERS,
        BTN_SHARE,
        SEL_ALL,
        SEL_SEND,
        SEL_COPY,
        SEL_SHARED,
        SEL_CANCEL,
        PROMPT_OK,
        PROMPT_CANCEL,
        PROMPT_FIELD,
        TAB,
        EMPTY_NEW,
        EMPTY_INVITE
    }

    private static final class Hit {

        final HitType type;
        final int index;

        Hit(HitType type, int index) {
            this.type = type;
            this.index = index;
        }
    }

    private static final Hit NO_HIT = new Hit(HitType.NONE, -1);

    private int btnMinX() {
        return px + pw - 11;
    }

    private int btnModeX() {
        return px + pw - 23;
    }

    private int btnHudX() {
        return px + pw - 35;
    }

    private int btnSettingsX() {
        return px + pw - 47;
    }

    private int btnHelpX() {
        return px + pw - 59;
    }

    private int footerY() {
        return py + ph - footerH();
    }

    private static final int ADD_TEXT_X = 3, ADD_TEXT_W = 50;
    private static final int ADD_ITEM_W = 62;
    private static final int SHARE_BTN_W = 12;

    /** One footer button */
    private static final class Btn {

        final HitType type;
        final int x, y, w;
        final String label;
        final boolean enabled;

        Btn(HitType type, int x, int y, int w, String label, boolean enabled) {
            this.type = type;
            this.x = x;
            this.y = y;
            this.w = w;
            this.label = label;
            this.enabled = enabled;
        }
    }

    private int textW(String s) {
        return lastGfx == null ? 6 * s.length() : lastGfx.textWidth(s);
    }

    /** Footer buttons of the current view (drawing and hit testing use the same list) */
    private List<Btn> footerButtons() {
        List<Btn> b = new ArrayList<>();
        int fy = footerY();
        if (prompt != null) {
            row(b, fy + 1, new HitType[] { HitType.PROMPT_OK, HitType.PROMPT_CANCEL },
                new String[] { prompt.okLabel, tr("inventorytodo.share.btn.cancel") }, new boolean[] { true, true });
        } else if (searchOpen || settingsOpen) {
            b.add(new Btn(HitType.BTN_BACK, px + ADD_TEXT_X, fy + 1, ADD_TEXT_W, tr("inventorytodo.btn.close"), true));
        } else if (selecting) {
            int n = selectedRows().size();
            boolean all = n == store.entries.size() && n > 0;
            String allLabel = tr(all ? "inventorytodo.share.sel.none" : "inventorytodo.share.sel.all");
            b.add(new Btn(HitType.SEL_ALL, px + 3, fy + 1, Math.min(pw / 2, textW(allLabel) + 10), allLabel, !store.entries.isEmpty()));
            row(b, fy + 14, new HitType[] { HitType.SEL_SEND, HitType.SEL_COPY },
                new String[] { tr("inventorytodo.share.btn.send"), tr("inventorytodo.share.btn.copy") },
                new boolean[] { n > 0 && n <= ChatShare.MAX_ROWS && Rules.canSend(), n > 0 });
            row(b, fy + 27, new HitType[] { HitType.SEL_SHARED, HitType.SEL_CANCEL },
                new String[] { tr("inventorytodo.share.btn.to_shared"), tr("inventorytodo.share.btn.cancel") },
                new boolean[] { n > 0 && share().available(), true });
        } else {
            String note = tr("inventorytodo.btn.addtext"), item = tr("inventorytodo.btn.additem");
            int noteW = ADD_TEXT_W, itemW = ADD_ITEM_W;
            int avail = pw - 3 - 3 - 2 - SHARE_BTN_W - 3;
            if (noteW + itemW > avail) {
                // narrow panel: share the space by the label widths
                int nw = textW(note) + 6, iw = textW(item) + 6;
                noteW = Math.max(16, avail * nw / Math.max(1, nw + iw));
                itemW = avail - noteW;
            }
            int x = px + ADD_TEXT_X;
            boolean can = !noRowsView() && Rules.canAdd();
            b.add(new Btn(HitType.BTN_ADD_TEXT, x, fy + 1, noteW, note, can));
            x += noteW + 3;
            b.add(new Btn(HitType.BTN_ADD_ITEM, x, fy + 1, itemW, item, can));
            x += itemW + 2;
            b.add(new Btn(HitType.BTN_SHARE, x, fy + 1, SHARE_BTN_W, SHARE_GLYPH, true));
        }
        return b;
    }

    /** Buttons filling one footer line; widths follow the label widths so short labels never get cut */
    private void row(List<Btn> out, int y, HitType[] types, String[] labels, boolean[] enabled) {
        int n = types.length, avail = pw - 6 - 2 * (n - 1), need = 0;
        int[] w = new int[n];
        for (int i = 0; i < n; i++) need += w[i] = textW(labels[i]) + 2;
        int x = px + 3, used = 0;
        for (int i = 0; i < n; i++) {
            // spare room is shared equally; if the labels are too wide they shrink in proportion
            int bw = i == n - 1 ? avail - used : avail >= need ? w[i] + (avail - need) / n : w[i] * avail / Math.max(1, need);
            out.add(new Btn(types[i], x, y, bw, labels[i], enabled[i]));
            x += bw + 2;
            used += bw;
        }
    }

    /** Right edge of the last footer button on the first footer line (scroll info goes after it) */
    private int footerInfoX() {
        int x = px + 3;
        for (Btn b : footerButtons()) if (b.y == footerY() + 1) x = Math.max(x, b.x + b.w + 3);
        return x;
    }

    /** Title text area in the header: click = list switcher, drag = move */
    private int titleRight() {
        return btnHelpX() - 2;
    }

    private int searchCols() {
        return Math.max(1, (pw - 6) / 18);
    }

    private int searchGridX() {
        int cols = searchCols();
        return px + 3 + ((pw - 6) - cols * 18) / 2;
    }

    private int searchGridY() {
        return listTop + 16;
    }

    private int counterWidth(Gfx g, TodoEntry e) {
        return (g == null ? 6 * counterText(e).length() : g.textWidth(counterText(e))) + 4;
    }

    private Hit hitTest(double mx, double my) {
        if (!insidePanel(mx, my)) return NO_HIT;
        if (cfg().minimized) return new Hit(HitType.MINI, -1);

        if (my < py + HEADER_H) {
            if (inside(mx, my, btnMinX(), py + 1, 10, 10)) return new Hit(HitType.BTN_MIN, -1);
            if (inside(mx, my, btnModeX(), py + 1, 10, 10)) return new Hit(HitType.BTN_MODE, -1);
            if (inside(mx, my, btnHudX(), py + 1, 10, 10)) return new Hit(HitType.BTN_HUD, -1);
            if (inside(mx, my, btnSettingsX(), py + 1, 10, 10)) return new Hit(HitType.BTN_SETTINGS, -1);
            if (inside(mx, my, btnHelpX(), py + 1, 10, 10)) return new Hit(HitType.BTN_HELP, -1);
            if (!settingsOpen && mx < Math.min(titleRight(), px + 4 + textW(stripFormatting(title())))) return new Hit(HitType.TITLE, -1);
            return new Hit(HitType.HEADER, -1);
        }

        int fy = footerY();
        if (my >= fy) {
            for (Btn b : footerButtons()) if (inside(mx, my, b.x, b.y, b.w, 12)) return new Hit(b.type, -1);
            return new Hit(HitType.BODY, -1);
        }

        if (tabsLine() && my < py + HEADER_H + TABS_H) {
            for (int[] t : tabRects()) if (mx >= t[1] && mx < t[1] + t[2]) return new Hit(HitType.TAB, t[0]);
            return new Hit(HitType.BODY, -1);
        }
        if (membersLine() && my < listTop) return new Hit(HitType.MEMBERS, -1);

        if (prompt != null) {
            if (prompt.field != null && prompt.field.contains((int) mx, (int) my)) return new Hit(HitType.PROMPT_FIELD, -1);
            return new Hit(HitType.BODY, -1);
        }

        if (settingsOpen) {
            int r = (int) Math.floor((my - listTop - 2) / SETTINGS_ROW_H);
            if (r >= 0 && r < settingsRows().size()) return new Hit(HitType.SETTING, r);
            return new Hit(HitType.BODY, -1);
        }

        if (searchOpen) {
            if (inside(mx, my, px + 4, listTop + 2, pw - 8, 12)) return new Hit(HitType.SEARCH_FIELD, -1);
            int gx = searchGridX(), gy = searchGridY(), cols = searchCols();
            if (mx >= gx && my >= gy && mx < gx + cols * 18 && my < gy + SEARCH_ROWS * 18) {
                int c = (int) ((mx - gx) / 18), r = (int) ((my - gy) / 18);
                int idx = (resultScroll + r) * cols + c;
                if (idx < results.size()) return new Hit(HitType.SEARCH_RESULT, idx);
            }
            return new Hit(HitType.BODY, -1);
        }

        if (noRowsView()) {
            if (emptyView()) {
                int line = (int) Math.floor((my - listTop - 2) / 12);
                if (line == 1) return new Hit(HitType.EMPTY_NEW, -1);
                if (line >= 2 && line - 2 < share().invites()
                    .size()) return new Hit(HitType.EMPTY_INVITE, line - 2);
            }
            return new Hit(HitType.BODY, -1);
        }
        int r = (int) Math.floor((my - listTop) / ROW_H);
        int i = scroll + r;
        if (r < 0 || r >= rowsVisible || i >= store.entries.size()) return new Hit(HitType.BODY, -1);
        TodoEntry e = store.entries.get(i);
        int ry = listTop + r * ROW_H;
        if (inside(mx, my, px + pw - 11, ry, 10, ROW_H)) return new Hit(HitType.ROW_DEL, i);
        if (inside(mx, my, px + 2, ry, 12, ROW_H)) return new Hit(HitType.ROW_CHECK, i);
        if (e.item != null) {
            if (inside(mx, my, px + 15, ry + 1, 16, 16)) return new Hit(HitType.ROW_ICON, i);
            int cw = counterWidth(lastGfx, e);
            int cx = px + pw - 12 - cw;
            if (inside(mx, my, cx, ry, cw, ROW_H)) return new Hit(HitType.ROW_COUNT, i);
        }
        return new Hit(HitType.ROW_TEXT, i);
    }

    // =====================================================================
    // data
    // =====================================================================

    /** Adds an item row; if the item is already listed, that row is highlighted instead. */
    public void addItem(Object stack, int target) {
        if (stack == null || mc().isEmpty(stack)) return;
        store.ensureLoaded();
        if (noRowsView()) {
            showMessage(tr(viewTab() < 0 ? "inventorytodo.tab.none" : "inventorytodo.tab.shared.empty"));
            return;
        }
        if (!allowed(Rules.canAdd())) return;
        for (int i = 0; i < store.entries.size(); i++) {
            Object it = store.entries.get(i).item;
            if (it != null && mc().sameItem(it, stack)) {
                flash(i);
                return;
            }
        }
        int t = target > 0 ? target : Math.max(1, mc().maxStackSize(stack));
        store.entries.add(TodoEntry.item(stack, t));
        Core.recount(null);
        store.save();
        flash(store.entries.size() - 1);
    }

    private void flash(int idx) {
        flashIndex = idx;
        flashUntil = System.currentTimeMillis() + 1200;
        scrollTo(idx);
    }

    private void scrollTo(int idx) {
        int rv = Math.max(1, rowsVisible);
        if (idx < scroll) scroll = idx;
        else if (idx >= scroll + rv) scroll = idx - rv + 1;
    }

    private void removeEntry(int idx) {
        if (idx < 0 || idx >= store.entries.size()) return;
        if (!allowed(Rules.canDelete(store.entries.get(idx)))) return;
        cancelEdit();
        store.entries.remove(idx);
        store.save();
    }

    private void moveEntry(int idx, int dir) {
        int j = idx + dir;
        if (idx < 0 || j < 0 || idx >= store.entries.size() || j >= store.entries.size()) return;
        if (!allowed(Rules.canReorder())) return;
        cancelEdit();
        Collections.swap(store.entries, idx, j);
        store.save();
        scrollTo(j);
    }

    /** Adds the crafting ingredients of an item row (one level), scaled to its goal */
    private void addIngredients(int idx) {
        TodoEntry e = store.entries.get(idx);
        if (e.item == null) return;
        if (!allowed(Rules.canAdd())) return;
        Mc.Recipe recipe;
        try {
            recipe = mc().recipeFor(e.item);
        } catch (Throwable t) {
            Log.warn("Recipe lookup failed", t);
            recipe = null;
        }
        if (recipe == null) {
            showMessage(tr("inventorytodo.msg.recipes_unavailable"));
            return;
        }
        if (recipe.ingredients.isEmpty()) {
            showMessage(tr("inventorytodo.status.norecipe"));
            return;
        }
        int missing = e.target > 0 ? e.target - e.have : 1;
        if (missing <= 0) {
            showMessage(tr("inventorytodo.status.ingredients", e.displayText()));
            return;
        }
        int crafts = (missing + recipe.resultCount - 1) / recipe.resultCount;
        int added = 0;
        for (Object ing : recipe.ingredients) {
            int need = mc().count(ing) * crafts;
            int found = -1;
            for (int i = 0; i < store.entries.size(); i++) {
                Object it = store.entries.get(i).item;
                if (it != null && mc().sameItem(it, ing) && Rules.canEdit(store.entries.get(i))) found = i;
            }
            if (found >= 0) {
                TodoEntry ex = store.entries.get(found);
                ex.target = Math.min(999_999_999, ex.target + need);
            } else {
                store.entries.add(idx + 1 + added, TodoEntry.item(ing, need));
            }
            added++;
        }
        Core.recount(null);
        store.save();
        showMessage(tr("inventorytodo.status.ingredients", e.displayText()));
        flash(Math.min(store.entries.size() - 1, idx + 1));
    }

    private static String counterText(TodoEntry e) {
        if (e.target > 0) return "[" + e.have + "/" + e.target + "]";
        return "[" + e.have + "]";
    }

    // ---- editing ----

    private void startEdit(int idx, boolean target) {
        commitEdit();
        if (idx < 0 || idx >= store.entries.size()) return;
        TodoEntry e = store.entries.get(idx);
        if (!allowed(Rules.canEdit(e))) return;
        editIndex = idx;
        editEntry = e;
        editTarget = target;
        int w = target ? 44 : Math.max(30, pw - (e.item != null ? 34 : 15) - 14);
        field = new TextField(w, target ? 9 : 200, target);
        field.setText(target ? String.valueOf(e.target) : (e.text == null ? "" : e.text));
        scrollTo(idx);
    }

    private void commitEdit() {
        syncEdit();
        if (field == null) return;
        if (editIndex >= 0 && editIndex < store.entries.size()) {
            TodoEntry e = store.entries.get(editIndex);
            if (editTarget) {
                String digits = field.getText()
                    .replaceAll("[^0-9]", "");
                try {
                    e.target = digits.isEmpty() ? 0 : Math.min(Integer.parseInt(digits), 999_999_999);
                } catch (NumberFormatException ex) {
                    e.target = 999_999_999;
                }
            } else {
                e.text = field.getText();
                if (e.item == null && e.missingItemData == null
                    && e.text.trim()
                        .isEmpty())
                    store.entries.remove(editIndex);
            }
            store.save();
        }
        field = null;
        editIndex = -1;
        editEntry = null;
    }

    private void cancelEdit() {
        syncEdit();
        if (field == null) return;
        if (!editTarget && editIndex >= 0 && editIndex < store.entries.size()) {
            TodoEntry e = store.entries.get(editIndex);
            if (e.item == null && e.missingItemData == null
                && (e.text == null || e.text.trim()
                    .isEmpty())) {
                store.entries.remove(editIndex);
                store.save();
            }
        }
        field = null;
        editIndex = -1;
        editEntry = null;
    }

    // ---- search ----

    private void openSearch() {
        commitEdit();
        settingsOpen = false;
        searchOpen = true;
        searchField = new TextField(Math.max(40, pw - 8), 100, false);
        results.clear();
        resultScroll = 0;
        computedQuery = "";
    }

    private void closeSearch() {
        searchOpen = false;
        searchField = null;
        results.clear();
    }

    private void updateSearchIfNeeded() {
        if (!searchOpen || searchField == null) return;
        String q = searchField.getText();
        if (q.equals(computedQuery)) return;
        if (System.currentTimeMillis() - queryChangedAt < 200) return;
        computedQuery = q;
        runSearch(q);
    }

    private void runSearch(String query) {
        results.clear();
        resultScroll = 0;
        String q = query.trim()
            .toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return;
        boolean idQuery = q.indexOf(':') >= 0;
        List<Object> src;
        try {
            src = mc().allItems();
        } catch (Throwable t) {
            Log.warn("Could not list items", t);
            return;
        }
        for (Object s : src) {
            if (results.size() >= 2000) break;
            try {
                if (s == null || mc().isEmpty(s)) continue;
                String id = mc().registryId(s);
                if (idQuery) {
                    if (id != null && id.contains(q)) results.add(s);
                    continue;
                }
                String name = stripFormatting(mc().displayName(s)).toLowerCase(Locale.ROOT);
                if (name.contains(q) || (id != null && id.contains(q))) {
                    results.add(s);
                    continue;
                }
                String en = mc().englishName(s);
                if (en != null && en.toLowerCase(Locale.ROOT)
                    .contains(q)) results.add(s);
            } catch (Throwable ignored) {
                // one broken item must not stop the search
            }
        }
        if (results.isEmpty() && idQuery) {
            Object exact = mc().stackById(q);
            if (exact != null) results.add(exact);
        }
    }

    private static String stripFormatting(String s) {
        return s == null ? "" : s.replaceAll("§.", "");
    }

    // =====================================================================
    // settings page
    // =====================================================================

    /** Settings rows as {label, value} */
    private List<String[]> settingsRows() {
        if (serverPage) return serverRows();
        Settings s = cfg();
        List<String[]> rows = new ArrayList<>();
        rows.add(row("inventorytodo.config.hud", onOff(s.hudEnabled)));
        rows.add(row("inventorytodo.config.hudAnchor", tr("inventorytodo.hud_pos." + s.hudPos.name()
            .toLowerCase(Locale.ROOT))));
        rows.add(row("inventorytodo.config.hudHideDone", onOff(s.hudHideDone)));
        rows.add(row("inventorytodo.config.hudMaxRows", String.valueOf(s.hudMaxRows)));
        rows.add(row("inventorytodo.config.hudSource", tr("inventorytodo.hud_source." + s.hudSource.name()
            .toLowerCase(Locale.ROOT))));
        rows.add(row("inventorytodo.config.hudPins", String.valueOf(pinnedShown())));
        rows.add(row("inventorytodo.config.hudBackground", tr("inventorytodo.hud_bg." + s.hudBackground.name()
            .toLowerCase(Locale.ROOT))));
        rows.add(row("inventorytodo.config.countContainer", onOff(s.countOpenContainer)));
        rows.add(row("inventorytodo.config.listScope", tr("inventorytodo.scope." + s.scope.name()
            .toLowerCase(Locale.ROOT))));
        rows.add(row("inventorytodo.config.addModifier", modifierName()));
        rows.add(row("inventorytodo.config.maxVisibleRows", String.valueOf(s.maxVisibleRows)));
        rows.add(row("inventorytodo.config.panelWidth", String.valueOf(s.panelWidth)));
        rows.add(row("inventorytodo.config.ignoreNbt", onOff(s.ignoreDataWhenTargetHasNone)));
        rows.add(row("inventorytodo.share.config.doneChat", onOff(s.chatOnSharedDone)));
        rows.add(row("inventorytodo.share.config.blocked", String.valueOf(s.blocked.size())));
        if (share().hasServerMod() && share().isOp()) rows.add(new String[] { tr("inventorytodo.op.settings.open"), ">" });
        return rows;
    }

    /** Server settings page (OPs): every change is sent as an opconfig command */
    private List<String[]> serverRows() {
        ShareServer.Config c = share().serverConfig();
        List<String[]> rows = new ArrayList<>();
        for (String k : ShareServer.Config.KEYS) {
            String v = c.get(k);
            rows.add(new String[] { tr("inventorytodo.op.setting." + k),
                ShareServer.Config.isBool(k) ? onOff(Boolean.parseBoolean(v)) : v.isEmpty() ? "-" : v });
        }
        return rows;
    }

    private static final int[] MAX_LISTS = { 1, 2, 3, 5, 10, 20, 50, 100, 1000 };
    private static final int[] MAX_ROWS = { 20, 50, 100, 200, 500, 1000, 10000 };
    private static final int[] MAX_CHEST = { 9, 18, 27, 30, 54, 100, 1000 };

    private void clickServerSetting(int row, int button) {
        if (row < 0 || row >= ShareServer.Config.KEYS.length) return;
        String k = ShareServer.Config.KEYS[row];
        String v = share().serverConfig()
            .get(k);
        String next;
        if (ShareServer.Config.isText(k)) return; // text: settings screen or /invtodo opconfig
        if (ShareServer.Config.isBool(k)) next = String.valueOf(!Boolean.parseBoolean(v));
        else {
            int[] choices = k.equals("maxListsPerPlayer") ? MAX_LISTS : k.equals("maxChestRows") ? MAX_CHEST : MAX_ROWS;
            next = String.valueOf(next(choices, Integer.parseInt(v), button == 1 ? -1 : 1));
        }
        share().sendCommand("opconfig " + k + " " + next);
    }

    /** opconfig from chat: opens the server settings screen */
    public void openServerSettings() {
        Object screen = mc().openScreen();
        ServerSettingsScreen.openLater(screen != null && active(screen) ? screen : null);
    }

    /** Fallback without a settings screen: the server page of the panel (the next time / now an inventory opens) */
    public void openServerPage() {
        openServerPage = true;
        Object screen = mc().openScreen();
        if (screen != null && active(screen)) applyServerPage();
        else if (!mc().openInventory()) share().devChat.add("open inventory failed");
    }

    private void applyServerPage() {
        if (!openServerPage) return;
        openServerPage = false;
        closeViews();
        stopSelecting();
        settingsOpen = true;
        serverPage = true;
        if (cfg().minimized) {
            cfg().minimized = false;
            cfg().save();
        }
    }

    /** Label without a trailing "%s" placeholder / colon, plus the value */
    private static String[] row(String key, String value) {
        String label = tr(key).replace("%s", "")
            .trim();
        while (label.endsWith(":") || label.endsWith("\uff1a")) label = label.substring(0, label.length() - 1)
            .trim();
        return new String[] { label, value };
    }

    private static String onOff(boolean b) {
        return tr(b ? "inventorytodo.state.on" : "inventorytodo.state.off");
    }

    private static final int[] ROW_CHOICES = { 5, 8, 10, 12, 15, 20 };
    private static final int[] WIDTH_CHOICES = { 120, 140, 160, 200, 240, 320 };
    private static final int[] HUD_ROW_CHOICES = { 3, 4, 5, 6, 8, 10, 15 };

    private static int next(int[] choices, int current, int dir) {
        int idx = 0;
        for (int i = 0; i < choices.length; i++) if (choices[i] <= current) idx = i;
        return choices[(idx + dir + choices.length) % choices.length];
    }

    private void clickSetting(int row, int button, int mx, int my) {
        if (serverPage) {
            clickServerSetting(row, button);
            return;
        }
        Settings s = cfg();
        int dir = button == 1 ? -1 : 1;
        switch (row) {
            case 0:
                s.hudEnabled = !s.hudEnabled;
                break;
            case 1:
                s.hudPos = cycle(Settings.HudPos.values(), s.hudPos, dir);
                break;
            case 2:
                s.hudHideDone = !s.hudHideDone;
                break;
            case 3:
                s.hudMaxRows = next(HUD_ROW_CHOICES, s.hudMaxRows, dir);
                break;
            case 4:
                s.hudSource = cycle(Settings.HudSource.values(), s.hudSource, dir);
                break;
            case 5:
                pinsMenu(mx, my);
                return;
            case 6:
                s.hudBackground = cycle(Settings.HudBg.values(), s.hudBackground, dir);
                break;
            case 7:
                s.countOpenContainer = !s.countOpenContainer;
                break;
            case 8:
                commitEdit();
                s.scope = cycle(Settings.Scope.values(), s.scope, dir);
                store.invalidate();
                store.ensureLoaded();
                break;
            case 9: {
                String[] mods = { "ALT", "CTRL", "SHIFT" };
                int i = 0;
                for (int k = 0; k < mods.length; k++) if (mods[k].equalsIgnoreCase(s.addModifier)) i = k;
                s.addModifier = mods[(i + dir + mods.length) % mods.length];
                break;
            }
            case 10:
                s.maxVisibleRows = next(ROW_CHOICES, s.maxVisibleRows, dir);
                break;
            case 11:
                s.panelWidth = next(WIDTH_CHOICES, s.panelWidth, dir);
                break;
            case 12:
                s.ignoreDataWhenTargetHasNone = !s.ignoreDataWhenTargetHasNone;
                break;
            case 13:
                s.chatOnSharedDone = !s.chatOnSharedDone;
                break;
            case 14:
                blockedMenu(mx, my);
                return;
            case 15:
                ServerSettingsScreen.openLater(mc().openScreen());
                return;
            default:
                return;
        }
        s.save();
    }

    /** Pinned lists that exist here */
    private int pinnedShown() {
        int n = 0;
        for (Settings.Pin p : cfg().hudPins) if ("personal".equals(p.id) ? share().mineTab() : share().list(p.id) != null) n++;
        return n;
    }

    /** HUD pins: tick lists to show them stacked on the HUD; lines and hide-done per pinned list */
    private void pinsMenu(int mx, int my) {
        Settings s = cfg();
        ShareClient sc = share();
        List<MenuItem> items = new ArrayList<>();
        List<String[]> lists = new ArrayList<>();
        if (sc.mineTab()) lists.add(new String[] { "personal", sc.hasServerMod() ? sc.tabName(ShareClient.TAB_MINE) : tr("inventorytodo.share.personal") });
        for (ShareClient.SharedList l : sc.lists())
            lists.add(new String[] { l.id, sc.tabName(l.managed ? ShareClient.TAB_SERVER : ShareClient.TAB_SHARED) + ": " + l.name });
        for (String[] l : lists) {
            Settings.Pin p = s.pin(l[0]);
            items.add(new MenuItem((p != null ? "§a[x] §f" : "§7[ ] §f") + l[1], () -> {
                Settings.Pin q = s.pin(l[0]);
                if (q != null) s.hudPins.remove(q);
                else {
                    s.hudPins.add(new Settings.Pin(l[0], l[1]));
                    s.hudSource = Settings.HudSource.PINNED;
                }
                s.save();
                pinsMenu(mx, my);
            }));
            if (p == null) continue;
            items.add(new MenuItem("§7    " + tr("inventorytodo.hud.pin.lines", p.maxRows), () -> {
                p.maxRows = next(HUD_ROW_CHOICES, p.maxRows, 1);
                s.save();
                pinsMenu(mx, my);
            }));
            items.add(new MenuItem("§7    " + tr("inventorytodo.hud.pin.hide_done", onOff(p.hideDone)), () -> {
                p.hideDone = !p.hideDone;
                s.save();
                pinsMenu(mx, my);
            }));
        }
        if (s.hudSource != Settings.HudSource.PINNED) items.add(MenuItem.off(tr("inventorytodo.hud.pin.inactive")));
        showMenu(items, mx, my);
    }

    /** Blocked players: click a name to unblock */
    private void blockedMenu(int mx, int my) {
        List<MenuItem> items = new ArrayList<>();
        for (String name : new ArrayList<>(cfg().blocked))
            items.add(new MenuItem(tr("inventorytodo.share.menu.unblock", name), () -> share().unblock(name)));
        if (items.isEmpty()) items.add(MenuItem.off(tr("inventorytodo.share.menu.no_blocked")));
        showMenu(items, mx, my);
    }

    private static <T extends Enum<T>> T cycle(T[] values, T current, int dir) {
        return values[(current.ordinal() + dir + values.length) % values.length];
    }

    // =====================================================================
    // context menu
    // =====================================================================

    private enum Action {
        INGREDIENTS("inventorytodo.menu.ingredients"),
        RECIPES("inventorytodo.menu.recipes"),
        USAGES("inventorytodo.menu.usages"),
        SET_CURRENT("inventorytodo.menu.set_current"),
        TOGGLE_DONE("inventorytodo.menu.toggle_done"),
        EDIT("inventorytodo.menu.edit"),
        MOVE_UP("inventorytodo.menu.move_up"),
        MOVE_DOWN("inventorytodo.menu.move_down"),
        SEND_ROW("inventorytodo.share.menu.send_row"),
        COPY_ROW("inventorytodo.share.menu.copy_row"),
        ADD_SHARED_ROW("inventorytodo.share.menu.add_shared_row"),
        DELETE("inventorytodo.menu.delete");

        final String key;

        Action(String key) {
            this.key = key;
        }
    }

    /** One menu line: a label and what clicking it does (disabled lines are grey and do nothing) */
    private static final class MenuItem {

        final String label;
        final Runnable run;
        final int color;
        final boolean enabled;

        MenuItem(String label, Runnable run) {
            this(label, run, C_TEXT, true);
        }

        MenuItem(String label, Runnable run, int color, boolean enabled) {
            this.label = label;
            this.run = run;
            this.color = color;
            this.enabled = enabled;
        }

        static MenuItem off(String label) {
            return new MenuItem(label, null, C_TEXT_OFF, false);
        }
    }

    private static final class Menu {

        final List<MenuItem> items;
        int x, y, w, h;
        int scroll, visible;

        Menu(List<MenuItem> items) {
            this.items = items;
        }

        int indexAt(double mx, double my) {
            if (mx < x || mx >= x + w || my < y + 2 || my >= y + h - 2) return -1;
            int i = (int) ((my - y - 2) / MENU_ROW_H) + scroll;
            return i >= 0 && i < items.size() ? i : -1;
        }
    }

    private void showMenu(List<MenuItem> items, int mx, int my) {
        Menu m = new Menu(items);
        int w = 60;
        for (MenuItem it : items) w = Math.max(w, textW(it.label) + 10);
        m.w = Math.min(w, Math.max(60, screenW - 4));
        m.visible = Math.max(1, Math.min(items.size(), (screenH - 8) / MENU_ROW_H));
        m.h = m.visible * MENU_ROW_H + 4;
        m.x = Math.max(0, Math.min(mx, screenW - m.w));
        m.y = Math.max(0, Math.min(my, screenH - m.h));
        menu = m;
    }

    private void openMenu(int entry, int mx, int my) {
        TodoEntry e = store.entries.get(entry);
        // only what the server settings allow (no refused clicks)
        List<Action> a = new ArrayList<>();
        for (String n : Rules.rowMenu(e, entry == 0, entry == store.entries.size() - 1, RecipeViewer.any(), share().available()))
            a.add(Action.valueOf(n));
        List<MenuItem> items = new ArrayList<>();
        for (Action ac : a) {
            items.add(new MenuItem(tr(ac.key), () -> {
                int i = indexOf(e);
                if (i >= 0) runAction(ac, i, mx, my);
            }, ac == Action.DELETE ? 0xFFFF8080 : C_TEXT, true));
        }
        showMenu(items, mx, my);
    }

    private void runAction(Action a, int idx, int mx, int my) {
        if (idx < 0 || idx >= store.entries.size()) return;
        TodoEntry e = store.entries.get(idx);
        switch (a) {
            case INGREDIENTS:
                addIngredients(idx);
                break;
            case RECIPES:
            case USAGES:
                if (e.item != null) RecipeViewer.showRecipes(mc().copyOne(e.item), a == Action.USAGES);
                break;
            case SET_CURRENT:
                if (!allowed(Rules.canEdit(e))) break;
                e.target = Math.max(1, e.have);
                store.save();
                break;
            case TOGGLE_DONE:
                if (!allowed(Rules.canTick(e))) break;
                e.manualDone = !e.manualDone;
                store.save();
                break;
            case EDIT:
                startEdit(idx, false);
                break;
            case MOVE_UP:
                moveEntry(idx, -1);
                break;
            case MOVE_DOWN:
                moveEntry(idx, 1);
                break;
            case SEND_ROW:
                sendMenu(Collections.singletonList(e), mx, my);
                break;
            case COPY_ROW:
                copyRows(Collections.singletonList(e));
                break;
            case ADD_SHARED_ROW:
                toSharedMenu(Collections.singletonList(e), mx, my);
                break;
            case DELETE:
                removeEntry(idx);
                break;
            default:
                break;
        }
    }

    // =====================================================================
    // sharing: menus, selection mode, prompts
    // =====================================================================

    /** A small question shown in the panel body: text, optional text field, OK / Cancel in the footer */
    private static final class Prompt {

        final String text;
        final TextField field;
        final String okLabel;
        final Consumer<String> ok;

        Prompt(String text, TextField field, String okLabel, Consumer<String> ok) {
            this.text = text;
            this.field = field;
            this.okLabel = okLabel;
            this.ok = ok;
        }
    }

    private void ask(String text, String okLabel, Runnable ok) {
        closeViews();
        prompt = new Prompt(text, null, okLabel, v -> ok.run());
    }

    private void askName(String text, String initial, Consumer<String> ok) {
        closeViews();
        TextField f = new TextField(Math.max(40, pw - 8), Proto.MAX_NAME, false);
        f.setText(initial == null ? "" : initial);
        f.setFocused(true);
        prompt = new Prompt(text, f, tr("inventorytodo.share.btn.ok"), ok);
    }

    private void closeViews() {
        commitEdit();
        closeSearch();
        settingsOpen = false;
        menu = null;
    }

    private void promptOk() {
        Prompt p = prompt;
        if (p == null) return;
        String v = p.field == null ? "" : p.field.getText();
        if (p.field != null && Proto.cleanName(v)
            .isEmpty()) return;
        prompt = null;
        p.ok.accept(v);
    }

    private int promptHeight() {
        int lines = wrap(prompt.text, pw - 8).size();
        return 4 + lines * 10 + (prompt.field != null ? 16 : 0) + 2;
    }

    /** Word wrap (CJK text breaks anywhere) */
    private List<String> wrap(String text, int width) {
        List<String> out = new ArrayList<>();
        for (String para : text.split("\n")) {
            StringBuilder line = new StringBuilder();
            int i = 0;
            while (i < para.length()) {
                int j = i;
                if (para.charAt(i) == ' ') j = i + 1;
                else {
                    while (j < para.length() && para.charAt(j) != ' ' && para.charAt(j) < 0x2e80) j++;
                    if (j == i) j = i + 1; // one CJK character
                }
                String word = para.substring(i, j);
                if (line.length() > 0 && textW(line + word) > width) {
                    out.add(line.toString()
                        .trim());
                    line.setLength(0);
                    if (word.equals(" ")) word = "";
                }
                while (textW(word) > width && word.length() > 1) {
                    // a single word wider than the line: hard break
                    int k = word.length() - 1;
                    while (k > 1 && textW(word.substring(0, k)) > width) k--;
                    out.add(word.substring(0, k));
                    word = word.substring(k);
                }
                line.append(word);
                i = j;
            }
            out.add(line.toString()
                .trim());
        }
        return out;
    }

    /** Rows selected in selection mode, in list order */
    private List<TodoEntry> selectedRows() {
        List<TodoEntry> out = new ArrayList<>();
        for (TodoEntry e : store.entries) if (selected.contains(e)) out.add(e);
        return out;
    }

    private void startSelecting() {
        closeViews();
        selecting = true;
        selected.clear();
    }

    private void stopSelecting() {
        selecting = false;
        selected.clear();
    }

    /** Footer "share" button: send / copy, import, shared lists */
    private void shareMenu(int mx, int my) {
        List<MenuItem> items = new ArrayList<>();
        items.add(new MenuItem(tr("inventorytodo.share.menu.select"), this::startSelecting));
        if (Rules.canAddPersonal()) items.add(new MenuItem(tr("inventorytodo.share.menu.import"), this::importClipboard));
        items.add(new MenuItem(tr("inventorytodo.share.menu.lists"), () -> listMenu(mx, my)));
        showMenu(items, mx, my);
    }

    /** Shows a tab: Mine = personal list, Shared / Server = the list shown there last (or the first) */
    private void showTab(int tab) {
        ShareClient sc = share();
        closeViews();
        stopSelecting();
        share().emptyShared = false;
        if (tab == ShareClient.TAB_MINE) {
            sc.switchTo(null);
            return;
        }
        ShareClient.SharedList l = sc.tabList(tab);
        if (l != null) sc.switchTo(l.id);
        else if (tab == ShareClient.TAB_SHARED) {
            if (sc.mineTab()) sc.switchTo(null);
            share().emptyShared = true;
        }
    }

    /** List picker of the Shared / Server tab (click on the shown tab) */
    private void pickerMenu(int tab, int mx, int my) {
        ShareClient sc = share();
        String active = store.sharedId();
        List<MenuItem> items = new ArrayList<>();
        for (ShareClient.SharedList l : sc.listsOfType(tab == ShareClient.TAB_SERVER)) {
            String label = (l.id.equals(active) ? "§e> " : "   ") + (sc.viewer(l) ? "§8" : "") + l.name + " §7(" + l.rows.size() + ")" + (l.unseen
                ? " §c!" : "");
            items.add(new MenuItem(label, () -> {
                share().emptyShared = false;
                sc.switchTo(l.id);
            }));
        }
        if (tab == ShareClient.TAB_SHARED) {
            for (ShareClient.Invite inv : sc.invites())
                items.add(new MenuItem("§a" + tr("inventorytodo.share.menu.invite_from", inv.name, inv.from), () -> sc.reply(inv.list, true)));
            items.add(new MenuItem(tr("inventorytodo.share.menu.new"), () -> newListMenu(null, mx, my)));
        }
        if (tab == ShareClient.TAB_SERVER && sc.isOp()) items.add(new MenuItem((sc.showAllOplists() ? "§a[x] §f" : "§7[ ] §f") + tr(
            "inventorytodo.tab.show_all"), () -> sc.setShowAllOplists(!sc.showAllOplists())));
        if (items.isEmpty()) items.add(MenuItem.off(tr("inventorytodo.share.cmd.no_lists")));
        showMenu(items, mx, my);
    }

    /** Header title click: personal list, shared lists, invites, new shared list */
    private void listMenu(int mx, int my) {
        ShareClient sc = share();
        String active = store.sharedId();
        List<MenuItem> items = new ArrayList<>();
        if (sc.mineTab()) items.add(new MenuItem((active == null ? "§e> " : "   ") + sc.tabName(ShareClient.TAB_MINE), () -> sc.switchTo(null)));
        for (ShareClient.SharedList l : sc.lists()) {
            String label = (l.id.equals(active) ? "§e> " : "   ") + (l.managed ? "§b" : "") + l.name + " §7(" + l.rows.size() + ")";
            items.add(new MenuItem(label, () -> sc.switchTo(l.id)));
        }
        for (ShareClient.Invite inv : sc.invites())
            items.add(new MenuItem("§a" + tr("inventorytodo.share.menu.invite_from", inv.name, inv.from), () -> sc.reply(inv.list, true)));
        String why = sc.unavailableReason();
        if (why != null) items.add(MenuItem.off(why));
        else items.add(new MenuItem(tr("inventorytodo.share.menu.new"), () -> newListMenu(null, mx, my)));
        showMenu(items, mx, my);
    }

    /** New shared list: from the whole personal list or empty (or from the given rows) */
    private void newListMenu(List<TodoEntry> rows, int mx, int my) {
        if (rows != null) {
            askNewList(rows);
            return;
        }
        List<MenuItem> items = new ArrayList<>();
        if (share().mineTab()) items.add(new MenuItem(tr("inventorytodo.share.menu.new_all"), () -> askNewList(new ArrayList<>(store.personal))));
        items.add(new MenuItem(tr("inventorytodo.share.menu.new_empty"), () -> askNewList(new ArrayList<>())));
        showMenu(items, mx, my);
    }

    private void askNewList(List<TodoEntry> rows) {
        askName(tr("inventorytodo.share.prompt.new", rows.size()), "", name -> share().create(name, rows));
    }

    /** Recipient picker for a whisper */
    private void sendMenu(List<TodoEntry> rows, int mx, int my) {
        if (rows.size() > ChatShare.MAX_ROWS) {
            showMessage(tr("inventorytodo.share.send.max", ChatShare.MAX_ROWS));
            return;
        }
        List<MenuItem> items = new ArrayList<>();
        for (String name : share().recipients()) items.add(new MenuItem(name, () -> {
            String err = share().sendTo(name, rows);
            showMessage(err != null ? err : tr("inventorytodo.share.send.queued", name));
            if (err == null) stopSelecting();
        }));
        if (items.isEmpty()) items.add(MenuItem.off(tr("inventorytodo.share.menu.no_players")));
        showMenu(items, mx, my);
    }

    private void copyRows(List<TodoEntry> rows) {
        share().copy(rows);
        showMessage(tr("inventorytodo.share.copied", rows.size()));
        stopSelecting();
    }

    /** Target picker: another shared list or a new one */
    private void toSharedMenu(List<TodoEntry> rows, int mx, int my) {
        ShareClient sc = share();
        String why = sc.unavailableReason();
        List<MenuItem> items = new ArrayList<>();
        if (why != null) items.add(MenuItem.off(why));
        else {
            for (ShareClient.SharedList l : sc.lists()) {
                if (l.id.equals(store.sharedId())) continue;
                items.add(new MenuItem(l.name + " §7(" + l.rows.size() + ")", () -> {
                    sc.addRows(l.id, rows);
                    stopSelecting();
                }));
            }
            items.add(new MenuItem(tr("inventorytodo.share.menu.new"), () -> {
                stopSelecting();
                askNewList(rows);
            }));
        }
        showMenu(items, mx, my);
    }

    private void importClipboard() {
        if (!allowed(Rules.canAddPersonal())) return;
        String[] err = new String[1];
        com.google.gson.JsonArray rows = share().readClipboard(err);
        if (rows == null) {
            showMessage(err[0]);
            return;
        }
        ask(tr("inventorytodo.share.prompt.import", rows.size()), tr("inventorytodo.share.btn.add"), () -> {
            int n = share().importRows(rows);
            showMessage(tr("inventorytodo.share.import.done", n));
        });
    }

    /**
     * Members line click. Shared lists: invite, leave; the owner (and any OP) also remove, rename, transfer, disband.
     * Oplists: OPs add (no invite needed), remove, rename, leave, disband; other members can only look.
     */
    private void membersMenu(int mx, int my) {
        ShareClient sc = share();
        ShareClient.SharedList l = sc.active();
        if (l == null) return;
        List<MenuItem> items = new ArrayList<>();
        for (String a : Rules.membersMenu(l.managed, sc.isOp(), l.isOwner(mc().playerName()), sc.viewer(l))) {
            switch (a) {
                case "info":
                    items.add(MenuItem.off(tr("inventorytodo.tab.oplist_info")));
                    break;
                case "add":
                    items.add(new MenuItem(tr("inventorytodo.share.menu.add_member"), () -> {
                        List<String> names = new ArrayList<>();
                        for (String p : mc().onlinePlayerNames()) if (!l.hasMember(p) && !names.contains(p)) names.add(p);
                        pick(names, "inventorytodo.share.menu.no_players", p -> sc.addMember(l.id, p), mx, my);
                    }));
                    break;
                case "invite":
                    items.add(new MenuItem(tr("inventorytodo.share.menu.invite"), () -> {
                        List<String> names = new ArrayList<>();
                        for (String p : sc.moddedPlayers()) if (!l.hasMember(p)) names.add(p);
                        pick(names, "inventorytodo.share.menu.no_mod_players", p -> sc.invite(l.id, p), mx, my);
                    }));
                    break;
                case "kick":
                    items.add(new MenuItem(tr("inventorytodo.share.menu.kick"), () -> pick(others(l), "inventorytodo.share.menu.no_members",
                        p -> ask(tr("inventorytodo.share.prompt.kick", p, l.name), tr("inventorytodo.share.btn.kick"), () -> sc.kick(l.id, p)), mx, my)));
                    break;
                case "leave":
                    items.add(new MenuItem(tr("inventorytodo.share.menu.leave"), () -> ask(tr(l.managed ? "inventorytodo.share.prompt.leave_oplist"
                        : l.members.size() <= 1 ? "inventorytodo.share.prompt.leave_last" : "inventorytodo.share.prompt.leave", l.name), tr(
                            "inventorytodo.share.btn.leave"), () -> sc.leave(l.id))));
                    break;
                case "rename":
                    items.add(new MenuItem(tr("inventorytodo.share.menu.rename"), () -> askName(tr("inventorytodo.share.prompt.rename"), l.name,
                        n -> sc.rename(l.id, n))));
                    break;
                case "owner":
                    items.add(new MenuItem(tr("inventorytodo.share.menu.owner"), () -> pick(others(l), "inventorytodo.share.menu.no_members",
                        p -> ask(tr("inventorytodo.share.prompt.owner", p, l.name), tr("inventorytodo.share.btn.ok"), () -> sc.transfer(l.id, p)), mx,
                        my)));
                    break;
                case "disband":
                    items.add(new MenuItem(tr("inventorytodo.share.menu.disband"), () -> ask(tr("inventorytodo.share.prompt.disband", l.name), tr(
                        "inventorytodo.share.btn.disband"), () -> sc.disband(l.id)), 0xFFFF8080, true));
                    break;
                default:
                    break;
            }
        }
        showMenu(items, mx, my);
    }

    private List<String> others(ShareClient.SharedList l) {
        List<String> out = new ArrayList<>();
        String me = mc().playerName();
        for (ShareClient.Member m : l.members) if (!m.name.equalsIgnoreCase(me)) out.add(m.name);
        return out;
    }

    private void pick(List<String> names, String emptyKey, Consumer<String> then, int mx, int my) {
        List<MenuItem> items = new ArrayList<>();
        for (String n : names) items.add(new MenuItem(n, () -> then.accept(n)));
        if (items.isEmpty()) items.add(MenuItem.off(tr(emptyKey)));
        showMenu(items, mx, my);
    }

    /** Header title: list name for shared lists */
    private String title() {
        return titleFit(Integer.MAX_VALUE);
    }

    /** The title cut to a width: a long list name is shortened, the count stays visible */
    private String titleFit(int width) {
        ShareClient.SharedList l = share().active();
        if (noRowsView()) return share().hasServerMod() && viewTab() >= 0 ? share().tabName(viewTab()) : tr("inventorytodo.title");
        int done = store.entries.size() - remainingCount();
        String name = l != null ? l.name : tr("inventorytodo.title");
        String count = " §7" + done + "/" + store.entries.size();
        if (lastGfx != null && textW(name + count) > width) {
            int room = Math.max(0, width - textW(count) - textW("..."));
            name = lastGfx.trim(name, room) + "...";
        }
        return name + count;
    }

    /** "Members: a ●, b ○" */
    private String membersText(ShareClient.SharedList l) {
        StringBuilder sb = new StringBuilder(tr("inventorytodo.share.members")).append(' ');
        for (int i = 0; i < l.members.size(); i++) {
            ShareClient.Member m = l.members.get(i);
            if (i > 0) sb.append("§7, ");
            sb.append(m.online ? "§f" : "§7")
                .append(m.name)
                .append(m.online ? " §a●" : " §8○");
        }
        return sb.toString();
    }

    // =====================================================================
    // input (called by the loader glue)
    // =====================================================================

    private TextField textInputOwner;

    /** Keeps the game's text input (IME / character events) enabled exactly while a panel text field has focus */
    private void syncTextInput(boolean screenOpen) {
        TextField want = !screenOpen ? null : focusedField();
        if (want == textInputOwner) return;
        try {
            if (textInputOwner != null) mc().setTextInputActive(textInputOwner, false);
            if (want != null) mc().setTextInputActive(want, true);
        } catch (Throwable t) {
            Log.debug("text input toggle failed: " + t);
        }
        textInputOwner = want;
    }

    private TextField focusedField() {
        if (field != null) return field;
        if (prompt != null && prompt.field != null) return prompt.field;
        return searchOpen && searchField != null && searchField.isFocused() ? searchField : null;
    }

    /** True while a text field has focus (all keys go to the panel) */
    public boolean isTyping() {
        return focusedField() != null;
    }

    /** @return true if the key was used and must not reach the screen */
    public boolean keyPressed(Object screen, int key) {
        if (!active(screen)) return false;
        if (menu != null && key == Keys.ESCAPE) {
            menu = null;
            return true;
        }
        if (field != null) {
            if (key == Keys.ESCAPE) cancelEdit();
            else if (key == Keys.ENTER || key == Keys.KP_ENTER) commitEdit();
            else field.keyPressed(key);
            return true; // swallow everything while typing (inventory key, hotbar keys, recipe viewer keys)
        }
        if (prompt != null) {
            if (key == Keys.ESCAPE) prompt = null;
            else if (key == Keys.ENTER || key == Keys.KP_ENTER) promptOk();
            else if (prompt.field != null) prompt.field.keyPressed(key);
            else return false;
            return true;
        }
        if (selecting && key == Keys.ESCAPE) {
            stopSelecting();
            return true;
        }
        if (searchOpen && searchField != null && searchField.isFocused()) {
            if (key == Keys.ESCAPE) {
                closeSearch();
            } else if (key == Keys.ENTER || key == Keys.KP_ENTER) {
                computedQuery = searchField.getText();
                runSearch(computedQuery);
                if (results.size() == 1) {
                    addItem(results.get(0), 0);
                    closeSearch();
                }
            } else {
                searchField.keyPressed(key);
                queryChangedAt = System.currentTimeMillis();
            }
            return true;
        }
        if ((searchOpen || settingsOpen) && key == Keys.ESCAPE) {
            closeSearch();
            settingsOpen = false;
            return true;
        }
        return false;
    }

    /** @return true if the character was used */
    public boolean charTyped(Object screen, char c) {
        if (!active(screen)) return false;
        if (field != null) {
            field.charTyped(c);
            return true;
        }
        if (prompt != null && prompt.field != null) {
            prompt.field.charTyped(c);
            return true;
        }
        if (searchOpen && searchField != null && searchField.isFocused()) {
            searchField.charTyped(c);
            queryChangedAt = System.currentTimeMillis();
            return true;
        }
        return false;
    }

    /** "Add hovered item" key binding pressed in a container screen */
    public boolean addHovered(Object screen, int mx, int my) {
        if (!active(screen) || isTyping()) return false;
        prepare(screen);
        Object s = hoveredForAdd(screen, mx, my);
        if (s == null) return false;
        addItem(s, 0);
        return true;
    }

    private Object hoveredForAdd(Object screen, int mx, int my) {
        if (insidePanel(mx, my)) return stackUnderMouse(screen, mx, my);
        Object s = RecipeViewer.hovered();
        if (s == null) s = mc().hoveredSlotStack(screen, mx, my);
        return s == null || mc().isEmpty(s) ? null : s;
    }

    /** The last press went to the panel: its release must not reach the screen either */
    private boolean pressConsumed;

    /** @return true if the click was used and must not reach the screen */
    public boolean mouseClicked(Object screen, double dmx, double dmy, int button) {
        pressConsumed = click(screen, dmx, dmy, button);
        return pressConsumed;
    }

    private boolean click(Object screen, double dmx, double dmy, int button) {
        if (!active(screen)) return false;
        prepare(screen);
        int mx = (int) Math.floor(dmx), my = (int) Math.floor(dmy);

        if (menu != null) {
            int i = menu.indexAt(mx, my);
            Menu m = menu;
            menu = null;
            if (i >= 0 && m.items.get(i).enabled && m.items.get(i).run != null) {
                try {
                    m.items.get(i).run.run();
                } catch (Throwable t) {
                    Log.error("Menu action failed", t);
                }
            }
            return true;
        }

        Hit h = hitTest(mx, my);

        if (prompt != null) {
            if (h.type == HitType.NONE) return hudPress(mx, my, button);
            if (h.type == HitType.PROMPT_OK) promptOk();
            else if (h.type == HitType.PROMPT_CANCEL) prompt = null;
            else if (h.type == HitType.PROMPT_FIELD && prompt.field != null) prompt.field.click(lastGfx, mx);
            else if (button == 0 && (h.type == HitType.HEADER || h.type == HitType.TITLE)) startDrag(false, false);
            return true;
        }

        if (selecting && h.index >= 0 && (h.type == HitType.ROW_CHECK || h.type == HitType.ROW_ICON || h.type == HitType.ROW_TEXT
            || h.type == HitType.ROW_COUNT || h.type == HitType.ROW_DEL)) {
            TodoEntry e = store.entries.get(h.index);
            if (!selected.remove(e)) selected.add(e);
            return true;
        }

        if (field != null) {
            boolean onSameRow = (h.type == HitType.ROW_TEXT || h.type == HitType.ROW_COUNT) && h.index == editIndex;
            if (onSameRow && field.contains(mx, my)) {
                field.click(lastGfx, mx);
                return true;
            }
            commitEdit();
            layout(screen);
            h = hitTest(mx, my);
        }

        if (h.type == HitType.NONE) {
            if (hudPress(mx, my, button)) return true;
            if ((button == 0 || button == 1) && isAddModifierDown()) {
                Object s = hoveredForAdd(screen, mx, my);
                if (s != null) {
                    addItem(s, 0);
                    return true;
                }
            }
            if (searchField != null) searchField.setFocused(false);
            return false;
        }

        // clicking the panel while holding an item adds it (the item is not used up)
        Object held = mc().carriedStack();
        if (held != null && !mc().isEmpty(held) && h.type != HitType.MINI) {
            int n = mc().count(held);
            addItem(held, n > 1 ? n : 0);
            return true;
        }

        Settings s = cfg();
        switch (h.type) {
            case MINI:
            case HEADER:
            case TITLE:
                if (button == 0) startDrag(h.type == HitType.MINI, h.type == HitType.TITLE);
                else if (button == 1 && h.type == HitType.TITLE) {
                    int t = viewTab();
                    if (tabsLine() && t > ShareClient.TAB_MINE) pickerMenu(t, mx, my);
                    else listMenu(mx, my);
                }
                break;
            case MEMBERS:
                membersMenu(mx, my);
                break;
            case TAB:
                if (h.index != viewTab()) showTab(h.index);
                else if (h.index != ShareClient.TAB_MINE) pickerMenu(h.index, mx, my);
                break;
            case EMPTY_NEW:
                newListMenu(null, mx, my);
                break;
            case EMPTY_INVITE: {
                List<ShareClient.Invite> inv = share().invites();
                if (h.index < inv.size()) share().reply(inv.get(h.index).list, true);
                break;
            }
            case BTN_SHARE:
                shareMenu(mx, my);
                break;
            case SEL_ALL:
                if (selectedRows().size() == store.entries.size()) selected.clear();
                else selected.addAll(store.entries);
                break;
            case SEL_SEND:
                if (footerEnabled(HitType.SEL_SEND)) sendMenu(selectedRows(), mx, my);
                break;
            case SEL_COPY:
                if (footerEnabled(HitType.SEL_COPY)) copyRows(selectedRows());
                break;
            case SEL_SHARED:
                if (!selectedRows().isEmpty()) toSharedMenu(selectedRows(), mx, my);
                break;
            case SEL_CANCEL:
                stopSelecting();
                break;
            case BTN_MODE:
                s.mode = cycle(Settings.Mode.values(), s.mode, 1);
                if (s.mode == Settings.Mode.FREE) {
                    s.freeX = px;
                    s.freeY = py;
                }
                s.save();
                break;
            case BTN_MIN:
                commitEdit();
                closeSearch();
                stopSelecting();
                settingsOpen = false;
                s.minimized = true;
                s.save();
                break;
            case BTN_SETTINGS:
                commitEdit();
                closeSearch();
                stopSelecting();
                settingsOpen = !settingsOpen;
                serverPage = false;
                break;
            case BTN_HUD:
                Hud.toggle();
                break;
            case BTN_HELP:
                break;
            case ROW_CHECK: {
                TodoEntry e = store.entries.get(h.index);
                if (!allowed(Rules.canTick(e))) break;
                e.manualDone = !e.manualDone;
                store.save();
                break;
            }
            case ROW_ICON: {
                TodoEntry e = store.entries.get(h.index);
                if (e.item != null && button == 0 && mc().isCtrlDown()) {
                    addIngredients(h.index);
                } else if (e.item != null && (button == 0 || button == 1)) {
                    if (RecipeViewer.any()) RecipeViewer.showRecipes(mc().copyOne(e.item), button == 1);
                    else if (button == 1) openMenu(h.index, mx, my);
                }
                break;
            }
            case ROW_TEXT:
                if (button == 0) startEdit(h.index, false);
                else if (button == 1) openMenu(h.index, mx, my);
                break;
            case ROW_COUNT:
                if (button == 0) startEdit(h.index, true);
                else if (button == 1) {
                    TodoEntry e = store.entries.get(h.index);
                    if (!allowed(Rules.canEdit(e))) break;
                    e.target = Math.max(1, e.have);
                    store.save();
                }
                break;
            case ROW_DEL:
                removeEntry(h.index);
                break;
            case BTN_ADD_TEXT:
                if (!footerEnabled(HitType.BTN_ADD_TEXT) || !allowed(Rules.canAdd())) break;
                store.entries.add(TodoEntry.note(""));
                layout(screen);
                startEdit(store.entries.size() - 1, false);
                break;
            case BTN_ADD_ITEM:
                if (!footerEnabled(HitType.BTN_ADD_ITEM)) break;
                stopSelecting();
                openSearch();
                break;
            case BTN_BACK:
                closeSearch();
                settingsOpen = false;
                break;
            case SEARCH_FIELD:
                if (searchField != null) {
                    if (button == 1) {
                        searchField.setText("");
                        queryChangedAt = 0;
                    }
                    searchField.setFocused(true);
                    searchField.click(lastGfx, mx);
                }
                break;
            case SEARCH_RESULT:
                addItem(results.get(h.index), 0);
                if (!mc().isShiftDown()) closeSearch();
                break;
            case SETTING:
                clickSetting(h.index, button, mx, my);
                break;
            default:
                break;
        }
        return true; // clicks on the panel never reach the screen (no dropped items by accident)
    }

    private boolean footerEnabled(HitType t) {
        for (Btn b : footerButtons()) if (b.type == t) return b.enabled;
        return false;
    }

    private void startDrag(boolean fromMini, boolean fromTitle) {
        dragging = true;
        dragMoved = false;
        dragFromMini = fromMini;
        dragFromTitle = fromTitle;
        dragStartedAt = System.currentTimeMillis();
        dragStartX = mc().mouseX();
        dragStartY = mc().mouseY();
        dragGrabX = dragStartX - px;
        dragGrabY = dragStartY - py;
        dragFracX = dragFracY = 0f;
    }

    private boolean dragFromTitle;

    /** A left click on the HUD's ghost frame (outside the panel) starts dragging the HUD */
    private boolean hudPress(int mx, int my, int button) {
        int[] b = Hud.ghostBox;
        if (button != 0 || !cfg().hudEnabled || b == null || !inside(mx, my, b[0], b[1], b[2], b[3])) return false;
        Object held = mc().carriedStack();
        if (held != null && !mc().isEmpty(held)) return false; // a held item goes to the slot below
        hudDragging = true;
        hudDragMoved = false;
        hudDragStartedAt = System.currentTimeMillis();
        hudStartX = mc().mouseX();
        hudStartY = mc().mouseY();
        hudGrabX = hudStartX - b[0];
        hudGrabY = hudStartY - b[1];
        hudDragW = b[2];
        hudDragH = b[3];
        return true;
    }

    private void endHudDrag() {
        hudDragging = false;
        if (hudDragMoved) cfg().save();
    }

    /** Follows the real cursor every frame while the HUD is dragged */
    private void pollHudDrag() {
        if (!hudDragging) return;
        if (System.currentTimeMillis() - hudDragStartedAt > 400 && !hudDragMoved && !mc().isLeftMouseDown()) {
            endHudDrag();
            return;
        }
        double rx = mc().mouseX(), ry = mc().mouseY();
        if (!hudDragMoved && Math.abs(rx - hudStartX) + Math.abs(ry - hudStartY) <= 2) return;
        hudDragMoved = true;
        Hud.setFreePosition(rx - hudGrabX, ry - hudGrabY, hudDragW, hudDragH);
    }

    /** True while the HUD's ghost frame is being dragged */
    public boolean isDraggingHud() {
        return hudDragging;
    }

    /** @return true if the release belonged to the panel */
    public boolean mouseReleased(Object screen, double mx, double my, int button) {
        boolean consumed = pressConsumed;
        pressConsumed = false;
        if (hudDragging) {
            pollHudDrag();
            endHudDrag();
            return true;
        }
        if (dragging) {
            boolean titleClick = dragFromTitle && !dragMoved;
            endDrag();
            if (titleClick && prompt == null) listMenu((int) mx, (int) my); // a click on the title (no drag): list switcher
            return true;
        }
        // e.g. older versions drop the held item on a release outside the inventory
        return consumed;
    }

    private void endDrag() {
        dragging = false;
        Settings s = cfg();
        if (dragFracX >= 0.5f) s.freeX++;
        if (dragFracY >= 0.5f) s.freeY++;
        dragFracX = dragFracY = 0f;
        if (dragMoved) {
            s.save();
        } else if (dragFromMini && s.minimized) {
            s.minimized = false;
            s.save();
        }
    }

    /**
     * @param dir +1 = wheel up, -1 = wheel down
     * @return true if used
     */
    public boolean mouseScrolled(Object screen, double mx, double my, int dir) {
        if (!active(screen)) return false;
        prepare(screen);
        if (menu != null) {
            menu.scroll = clamp(menu.scroll - dir, 0, Math.max(0, menu.items.size() - menu.visible));
            return true;
        }
        if (!insidePanel(mx, my) || cfg().minimized) return false;
        if (prompt != null) return true;
        if (searchOpen) {
            int cols = searchCols();
            int totalRows = (results.size() + cols - 1) / cols;
            resultScroll = clamp(resultScroll - dir, 0, Math.max(0, totalRows - SEARCH_ROWS));
            return true;
        }
        if (settingsOpen) return true;
        Hit h = hitTest(mx, my);
        if (h.type == HitType.ROW_COUNT) {
            TodoEntry e = store.entries.get(h.index);
            if (!allowed(Rules.canEdit(e))) return true;
            int mult = mc().isCtrlDown() ? 64 : (mc().isShiftDown() ? 16 : 1);
            e.target = clamp(e.target + dir * mult, 0, 999_999_999);
            store.save();
            return true;
        }
        if (mc().isShiftDown() && h.index >= 0) {
            moveEntry(h.index, -dir);
            return true;
        }
        scroll = clamp(scroll - dir, 0, Math.max(0, store.entries.size() - rowsVisible));
        return true;
    }

    /** Follows the real cursor every frame while dragging (sub-pixel smooth) */
    private void pollDrag() {
        if (!dragging) return;
        // The drag ends with the release event (always delivered by the loaders: the OS captures the mouse while a
        // button is held). Polling the button is only a fallback after a while, for platforms that report it.
        if (System.currentTimeMillis() - dragStartedAt > 400 && !dragMoved && !mc().isLeftMouseDown()) {
            endDrag();
            return;
        }
        double rx = mc().mouseX(), ry = mc().mouseY();
        if (!dragMoved && Math.abs(rx - dragStartX) + Math.abs(ry - dragStartY) <= 2) return;
        dragMoved = true;
        Settings s = cfg();
        s.mode = Settings.Mode.FREE;
        double nx = Math.max(0, Math.min(rx - dragGrabX, Math.max(0, screenW - pw)));
        double ny = Math.max(0, Math.min(ry - dragGrabY, Math.max(0, screenH - ph)));
        s.freeX = (int) Math.floor(nx);
        s.freeY = (int) Math.floor(ny);
        dragFracX = (float) (nx - s.freeX);
        dragFracY = (float) (ny - s.freeY);
    }

    // =====================================================================
    // lifecycle
    // =====================================================================

    public void tick(Object screen) {
        ContainerMemory.tick(screen);
        if (!active(screen)) return;
        store.ensureLoaded();
        if (++tickCounter % 5 == 0) Core.recount(screen);
    }

    /** A container screen was opened or resized */
    public void onScreenOpened(Object screen) {
        onScreenClosed();
        ContainerMemory.opened(screen);
        if (active(screen)) {
            store.ensureLoaded();
            Core.recount(screen);
            applyServerPage();
        }
    }

    /** Leaving the screen: keep what was typed */
    public void onScreenClosed() {
        ContainerMemory.closed();
        commitEdit();
        closeSearch();
        menu = null;
        prompt = null;
        stopSelecting();
        settingsOpen = false;
        if (dragging) endDrag();
        if (hudDragging) endHudDrag();
        syncTextInput(false);
    }

    // =====================================================================
    // queries
    // =====================================================================

    public boolean isOverPanel(Object screen, double mx, double my) {
        if (!active(screen)) return false;
        prepare(screen);
        return insidePanel(mx, my) || (menu != null && menu.indexAt(mx, my) >= -1 && inside(mx, my, menu.x, menu.y, menu.w, menu.h));
    }

    /** Item shown under the mouse on the panel, or null */
    public Object stackUnderMouse(Object screen, double mx, double my) {
        if (!active(screen)) return null;
        prepare(screen);
        if (menu != null) return null;
        Hit h = hitTest(mx, my);
        switch (h.type) {
            case ROW_ICON:
            case ROW_TEXT:
            case ROW_COUNT: {
                Object s = store.entries.get(h.index).item;
                return s == null ? null : mc().copyOne(s);
            }
            case SEARCH_RESULT:
                return mc().copyOne(results.get(h.index));
            default:
                return null;
        }
    }

    /** Something was dropped on the screen (e.g. dragged from a recipe viewer) */
    public boolean dropStack(Object screen, double mx, double my, Object stack) {
        if (!active(screen) || stack == null) return false;
        prepare(screen);
        if (!insidePanel(mx, my)) return false;
        addItem(stack, 0);
        return true;
    }

    /** Panel bounds {x, y, w, h} for recipe viewers' exclusion zones, or null */
    public int[] bounds(Object screen) {
        if (!active(screen)) return null;
        prepare(screen);
        return new int[] { px - 1, py - 1, pw + 2, ph + 2 };
    }

    private List<String> panelTooltip(Hit h) {
        List<String> tip = new ArrayList<>();
        Settings s = cfg();
        switch (h.type) {
            case MINI:
                tip.add(tr("inventorytodo.tip.mini"));
                tip.add("§7" + tr("inventorytodo.tip.mini.remaining", remainingCount()));
                break;
            case BTN_MIN:
                tip.add(tr("inventorytodo.tip.minimize"));
                break;
            case BTN_SETTINGS:
                tip.add(tr("inventorytodo.tip.settings"));
                break;
            case BTN_HUD:
                tip.add(tr("inventorytodo.tip.hud", onOff(s.hudEnabled)));
                tip.add("§7" + tr("inventorytodo.tip.hud.desc"));
                tip.add("§7" + tr("inventorytodo.help.hud_drag"));
                break;
            case BTN_MODE:
                tip.add(
                    tr(
                        "inventorytodo.tip.mode",
                        tr(
                            "inventorytodo.mode." + s.mode.name()
                                .toLowerCase(Locale.ROOT))));
                tip.add("§7" + tr("inventorytodo.tip.mode.desc"));
                break;
            case BTN_HELP:
                tip.add(tr("inventorytodo.help.title"));
                help(tip, "inventorytodo.help.edit");
                help(tip, "inventorytodo.help.modifier", modifierName());
                String key = mc().addKeyName();
                if (key != null) help(tip, "inventorytodo.help.addkey", key);
                help(tip, "inventorytodo.help.hold");
                help(tip, "inventorytodo.help.wheel");
                help(tip, "inventorytodo.help.auto");
                help(tip, "inventorytodo.help.menu");
                help(tip, "inventorytodo.help.ingredients");
                if (RecipeViewer.any()) help(tip, "inventorytodo.help.recipe");
                help(tip, "inventorytodo.help.reorder");
                help(tip, "inventorytodo.help.move");
                String hud = mc().hudKeyName();
                help(tip, "inventorytodo.help.hud", hud != null ? hud : tr("inventorytodo.tip.settings"));
                help(tip, "inventorytodo.help.hud_drag");
                break;
            case HEADER:
                tip.add("§7" + tr("inventorytodo.tip.drag"));
                break;
            case ROW_CHECK:
                tip.add(tr("inventorytodo.tip.check"));
                break;
            case ROW_DEL:
                if (h.index >= 0 && h.index < store.entries.size() && Rules.locked(store.entries.get(h.index))) {
                    TodoEntry le = store.entries.get(h.index);
                    tip.add(tr("inventorytodo.op.tip.locked"));
                    if (!Rules.canDelete(le)) tip.add("§7" + tr("inventorytodo.op.tip.no_delete"));
                    if (!Rules.canEdit(le)) tip.add("§7" + tr("inventorytodo.op.tip.no_edit"));
                } else if (h.index >= 0 && h.index < store.entries.size() && Rules.canDelete(store.entries.get(h.index))) tip.add(tr(
                    "inventorytodo.tip.delete"));
                break;
            case BTN_ADD_TEXT:
                tip.add(tr("inventorytodo.tip.addtext"));
                break;
            case BTN_ADD_ITEM:
                tip.add(tr("inventorytodo.tip.additem"));
                tip.add("§7" + tr("inventorytodo.tip.additem.desc", modifierName()));
                break;
            case SEARCH_FIELD:
                tip.add("§7" + tr("inventorytodo.tip.search"));
                break;
            case SETTING: {
                List<String[]> rows = settingsRows();
                if (h.index >= 0 && h.index < rows.size()) tip.add(rows.get(h.index)[0] + ": §e" + rows.get(h.index)[1]);
                if (serverPage && h.index >= 0 && h.index < ShareServer.Config.KEYS.length) {
                    for (String l : wrap(tr("inventorytodo.op.setting." + ShareServer.Config.KEYS[h.index] + ".desc"), 200)) tip.add("§7" + l);
                    tip.add("§8" + tr("inventorytodo.op.settings.hint"));
                } else tip.add("§7" + tr("inventorytodo.tip.setting"));
                break;
            }
            case ROW_TEXT:
                if (selecting) tip.add("§7" + tr("inventorytodo.share.tip.select_row"));
                else if (h.index >= 0 && h.index < store.entries.size() && store.entries.get(h.index).item == null)
                    tip.add("§8" + tr("inventorytodo.tip.row.menu"));
                break;
            case TITLE:
                tip.add(tr("inventorytodo.share.tip.title"));
                tip.add("§7" + tr("inventorytodo.tip.drag"));
                break;
            case TAB: {
                int t = h.index;
                tip.add(share().tabName(t));
                tip.add("§7" + tr(t == ShareClient.TAB_MINE ? "inventorytodo.tab.tip.mine" : t == ShareClient.TAB_SHARED ? "inventorytodo.tab.tip.shared"
                    : "inventorytodo.tab.tip.server"));
                if (t != ShareClient.TAB_MINE) tip.add("§8" + tr(t == viewTab() ? "inventorytodo.tab.tip.pick" : "inventorytodo.tab.tip.click"));
                break;
            }
            case EMPTY_NEW:
                tip.add(tr("inventorytodo.tab.tip.new"));
                break;
            case MEMBERS: {
                ShareClient.SharedList l = share().active();
                if (l == null) break;
                tip.add((l.managed ? share().tabName(ShareClient.TAB_SERVER) + ": " : "") + l.name);
                for (ShareClient.Member m : l.members)
                    tip.add((m.online ? "§a\u25cf §f" : "§8\u25cb §7") + m.name + (m.owner ? " §e" + tr("inventorytodo.share.tip.owner") : ""));
                tip.add("§8" + tr(Rules.membersTip(l.managed, share().isOp(), l.isOwner(mc().playerName()), share().viewer(l))));
                break;
            }
            case BTN_SHARE:
                tip.add(tr("inventorytodo.share.tip.share"));
                tip.add("§7" + tr("inventorytodo.share.tip.share.desc"));
                break;
            case SEL_ALL:
                tip.add(tr("inventorytodo.share.tip.sel_all"));
                break;
            case SEL_SEND: {
                int n = selectedRows().size();
                tip.add(tr("inventorytodo.share.tip.send"));
                if (n > ChatShare.MAX_ROWS) tip.add("§c" + tr("inventorytodo.share.send.max", ChatShare.MAX_ROWS));
                else tip.add("§7" + tr("inventorytodo.share.tip.send.desc"));
                break;
            }
            case SEL_COPY:
                tip.add(tr("inventorytodo.share.tip.copy"));
                tip.add("§7" + tr("inventorytodo.share.tip.copy.desc"));
                break;
            case SEL_SHARED: {
                tip.add(tr("inventorytodo.share.tip.to_shared"));
                String why = share().unavailableReason();
                if (why != null) tip.add("§c" + why);
                break;
            }
            case SEL_CANCEL:
                tip.add("§7" + tr("inventorytodo.share.tip.cancel"));
                break;
            default:
                break;
        }
        return tip;
    }

    private static void help(List<String> tip, String key, Object... args) {
        tip.add("§7- " + tr(key, args));
    }

    private List<String> itemTooltipExtras(Hit h) {
        List<String> tip = new ArrayList<>();
        if (!searchOpen && h.index >= 0 && h.index < store.entries.size()) {
            TodoEntry e = store.entries.get(h.index);
            if (e.item != null) {
                if (store.sharedId() != null) tip.add("§b" + share().breakdown(e));
                else tip.add("§b" + tr("inventorytodo.tip.progress", e.have, e.target > 0 ? String.valueOf(e.target) : "-"));
                if (RecipeViewer.any()) tip.add("§8" + tr("inventorytodo.tip.row.icon"));
                tip.add("§8" + tr("inventorytodo.tip.row.ingredients"));
                tip.add("§8" + tr("inventorytodo.tip.row.count"));
                tip.add("§8" + tr("inventorytodo.tip.row.menu"));
            }
        } else if (searchOpen && h.type == HitType.SEARCH_RESULT) {
            tip.add("§8" + tr("inventorytodo.tip.result"));
        }
        return tip;
    }

    private int remainingCount() {
        if (noRowsView()) return 0;
        int n = 0;
        for (TodoEntry e : store.entries) if (!e.isDone()) n++;
        return n;
    }

    // =====================================================================
    // rendering
    // =====================================================================

    /** Development only: mouse position used for drawing (screenshots of hover states); null in normal use */
    public static int[] devMouse;

    /** Draws the panel (and its tooltip). Called after the container screen has been drawn. */
    public void render(Object screen, Gfx g, int mx, int my) {
        if (!active(screen)) return;
        if (devMouse != null) {
            mx = devMouse[0];
            my = devMouse[1];
        }
        lastGfx = g;
        syncTextInput(true);
        pollDrag();
        pollHudDrag();
        prepare(screen);
        updateSearchIfNeeded();
        // the HUD's ghost frame, below the panel (and below items / tooltips where the GUI has depth)
        try {
            if (cfg().hudEnabled) {
                int[] b = Hud.ghostBox;
                boolean hot = hudDragging || (b != null && !dragging && menu == null && !insidePanel(mx, my) && inside(mx, my, b[0], b[1], b[2], b[3]));
                Hud.renderGhost(g, hot);
            } else Hud.ghostBox = null;
        } catch (Throwable t) {
            Log.error("Error while drawing the HUD frame", t);
        }
        g.raise();
        try {
            if (cfg().minimized) drawMini(g, mx, my);
            else drawPanel(g, mx, my);
            if (menu != null) drawMenu(g, mx, my);
        } catch (Throwable t) {
            Log.error("Error while drawing the panel", t);
        }
        if (textInputOwner != null) {
            try {
                mc().textInputFrame(textInputOwner, textInputOwner.drawnTextX, textInputOwner.drawnTextY, textInputOwner.drawnBeforeCursor);
            } catch (Throwable t) {
                Log.debug("text input frame failed: " + t);
            }
        }
        if (dragging || hudDragging || menu != null) return;
        if (!insidePanel(mx, my)) return;
        Object held = mc().carriedStack();
        if (held != null && !mc().isEmpty(held)) return;
        Hit h = hitTest(mx, my);
        Object stack = stackUnderMouse(screen, mx, my);
        if (stack != null) g.itemTooltip(stack, itemTooltipExtras(h), mx, my);
        else {
            List<String> tip = panelTooltip(h);
            if (!tip.isEmpty()) g.tooltip(tip, mx, my);
        }
    }

    private void drawMini(Gfx g, int mx, int my) {
        boolean hover = insidePanel(mx, my);
        g.fill(px, py, px + MINI, py + MINI, C_BORDER);
        g.fill(px + 1, py + 1, px + MINI - 1, py + MINI - 1, hover ? C_BTN_HOVER : C_HEADER);
        g.item(mc().iconStack(), px + 2, py + 2);
        int rem = remainingCount();
        if (rem > 0) {
            g.raise();
            String s = String.valueOf(rem);
            g.text(s, px + MINI - 1 - g.textWidth(s), py + MINI - 9, 0xFFFFFF55, true);
        }
    }

    private void drawPanel(Gfx g, int mx, int my) {
        g.fill(px - 1, py - 1, px + pw + 1, py + ph + 1, C_BORDER);
        g.fill(px, py, px + pw, py + ph, C_BG);
        g.fill(px, py, px + pw, py + HEADER_H, C_HEADER);

        // titleFit already fits; trim() counts color codes as glyphs and would cut the count
        String title = settingsOpen ? g.trim(tr(serverPage ? "inventorytodo.op.settings.title" : "inventorytodo.tip.settings"), pw - 64) : titleFit(pw - 64);
        g.text(title, px + 3, py + 2, C_TEXT, true);
        drawButton(g, btnHelpX(), py + 1, 10, 10, "?", mx, my);
        drawButton(g, btnHudX(), py + 1, 10, 10, tr("inventorytodo.btn.hud.short"), mx, my);
        if (cfg().hudEnabled) g.fill(btnHudX() + 1, py + 10, btnHudX() + 9, py + 11, 0xFF55FF55);
        drawButton(g, btnSettingsX(), py + 1, 10, 10, "≡", mx, my);
        drawButton(
            g,
            btnModeX(),
            py + 1,
            10,
            10,
            tr(
                "inventorytodo.mode." + cfg().mode.name()
                    .toLowerCase(Locale.ROOT) + ".short"),
            mx,
            my);
        drawButton(g, btnMinX(), py + 1, 10, 10, "_", mx, my);

        if (tabsLine()) drawTabs(g, mx, my);
        if (membersLine()) drawMembers(g, mx, my);
        if (prompt != null) drawPrompt(g);
        else if (settingsOpen) drawSettings(g, mx, my);
        else if (searchOpen) drawSearch(g, mx, my);
        else if (noRowsView()) drawNoRows(g, mx, my);
        else drawRows(g, mx, my);

        int fy = footerY();
        g.fill(px, fy, px + pw, fy + 1, 0x60FFFFFF);
        for (Btn b : footerButtons()) drawButton(g, b.x, b.y, b.w, 12, b.label, mx, my, b.enabled);
        String info;
        int infoCol = C_TEXT_HINT;
        if (prompt != null) {
            info = "";
        } else if (searchOpen || settingsOpen) {
            info = searchOpen && !results.isEmpty() ? tr("inventorytodo.search.count", results.size()) : "";
        } else if (noRowsView()) {
            info = ""; // the store still holds another tab's rows here
        } else if (selecting) {
            int n = selectedRows().size();
            info = n + " / " + store.entries.size();
            if (n > ChatShare.MAX_ROWS) infoCol = 0xFFFF7777;
        } else {
            info = store.entries.size() > rowsVisible
                ? (scroll + 1) + "-" + Math.min(store.entries.size(), scroll + rowsVisible) + "/" + store.entries.size()
                : "";
        }
        int infoX = footerInfoX();
        String msg = message != null && System.currentTimeMillis() < messageUntil ? message : null;
        if (msg == null && selecting && prompt == null && selectedRows().size() > ChatShare.MAX_ROWS)
            msg = tr("inventorytodo.share.sel.max_hint", ChatShare.MAX_ROWS);
        if (msg != null && !searchOpen && !settingsOpen && prompt == null) {
            // feedback messages are shown above the footer so they are never cut off (wrapped, up to 3 lines)
            List<String> lines = wrap(msg, Math.max(20, pw - 6));
            if (lines.size() > 3) lines = lines.subList(0, 3);
            int top = fy - 2 - lines.size() * 10;
            g.raise(); // above the row icons and text
            g.fill(px, top, px + pw, fy, 0xF0303050);
            for (int i = 0; i < lines.size(); i++) g.text(lines.get(i), px + 3, top + 2 + i * 10, 0xFFFFFF55, true);
        }
        if (!info.isEmpty() && px + pw - 3 - g.textWidth(info) >= infoX) {
            g.text(info, px + pw - 3 - g.textWidth(info), fy + 3, infoCol, false);
        }
    }

    private void drawTabs(Gfx g, int mx, int my) {
        int y = py + HEADER_H;
        int shown = viewTab();
        g.fill(px, y + TABS_H - 1, px + pw, y + TABS_H, 0x60FFFFFF);
        for (int[] t : tabRects()) {
            boolean on = t[0] == shown;
            boolean hover = inside(mx, my, t[1], y + 1, t[2], TABS_H - 1) && menu == null;
            int x = t[1], w = t[2];
            if (on) {
                g.fill(x - 1, y + 1, x + w + 1, y + TABS_H, 0x60FFFFFF);
                g.fill(x, y + 2, x + w, y + TABS_H, C_BG);
                g.fill(x, y + 2, x + w, y + TABS_H, hover ? 0x30FFFFFF : 0x18FFFFFF);
            } else g.fill(x, y + 2, x + w, y + TABS_H - 1, hover ? C_BTN_HOVER : C_BTN);
            String label = tabLabel(t[0]);
            String fit = g.trim(label, w - 2 - (unseenMark(t[0]) ? 5 : 0));
            if (fit.length() < label.length() && label.endsWith("▾")) fit = g.trim(label, Math.max(0, w - 2 - (unseenMark(t[0]) ? 5 : 0) - g.textWidth("▾"))) + "▾";
            boolean mark = unseenMark(t[0]);
            int tw = g.textWidth(fit) + (mark ? 5 : 0);
            g.text(fit, x + (w - tw) / 2, y + 3, on ? 0xFFFFFF55 : 0xFFD0D0E0, on);
            if (mark) g.text("!", x + (w - tw) / 2 + tw - 3, y + 3, 0xFFFF5555, true);
        }
    }

    /** Empty Shared tab ("+ New shared list", invites) or no tab at all */
    private void drawNoRows(Gfx g, int mx, int my) {
        if (viewTab() < 0) {
            g.text(g.trim(tr("inventorytodo.tab.none"), pw - 8), px + 4, listTop + 5, C_TEXT_HINT, false);
            return;
        }
        int y = listTop + 2;
        g.text(g.trim(tr("inventorytodo.tab.shared.empty"), pw - 8), px + 4, y + 2, C_TEXT_HINT, false);
        y += 12;
        String why = share().unavailableReason();
        boolean hover = inside(mx, my, px, y, pw, 12) && menu == null;
        if (hover) g.fill(px, y, px + pw, y + 12, C_ROW_HOVER);
        g.text(g.trim(why == null ? tr("inventorytodo.share.menu.new") : why, pw - 8), px + 4, y + 2, 0xFF55FFFF, true);
        y += 12;
        for (ShareClient.Invite inv : share().invites()) {
            if (inside(mx, my, px, y, pw, 12) && menu == null) g.fill(px, y, px + pw, y + 12, C_ROW_HOVER);
            g.text(g.trim("§a" + tr("inventorytodo.share.menu.invite_from", inv.name, inv.from), pw - 8), px + 4, y + 2, C_TEXT, true);
            y += 12;
        }
    }

    private void drawMembers(Gfx g, int mx, int my) {
        ShareClient.SharedList l = share().active();
        if (l == null) return;
        int y = py + HEADER_H + (tabsLine() ? TABS_H : 0);
        if (inside(mx, my, px, y, pw, MEMBERS_H) && menu == null) g.fill(px, y, px + pw, y + MEMBERS_H, C_ROW_HOVER);
        g.fill(px, y + MEMBERS_H - 1, px + pw, y + MEMBERS_H, 0x30FFFFFF);
        String text = membersText(l);
        String shown = g.trim(text, pw - 6);
        if (shown.length() < text.length()) shown = g.trim(text, Math.max(0, pw - 6 - g.textWidth("..."))) + "§7...";
        g.text(shown, px + 3, y + 1, C_TEXT_HINT, false);
    }

    private void drawPrompt(Gfx g) {
        int y = listTop + 4;
        for (String line : wrap(prompt.text, pw - 8)) {
            g.text(line, px + 4, y, C_TEXT, true);
            y += 10;
        }
        if (prompt.field != null) {
            prompt.field.x = px + 4;
            prompt.field.y = y + 1;
            prompt.field.width = pw - 8;
            prompt.field.draw(g, tr("inventorytodo.share.prompt.name_hint"));
        }
    }

    private void drawRows(Gfx g, int mx, int my) {
        if (store.entries.isEmpty()) {
            g.text(g.trim(tr("inventorytodo.empty"), pw - 8), px + 4, listTop + 5, C_TEXT_HINT, false);
            return;
        }
        long now = System.currentTimeMillis();
        for (int r = 0; r < rowsVisible; r++) {
            int i = scroll + r;
            if (i >= store.entries.size()) break;
            TodoEntry e = store.entries.get(i);
            int ry = listTop + r * ROW_H;
            if (i == flashIndex && now < flashUntil && (now / 150) % 2 == 0) {
                g.fill(px, ry, px + pw, ry + ROW_H, 0x5055FF55);
            } else if (inside(mx, my, px, ry, pw, ROW_H) && menu == null) {
                g.fill(px, ry, px + pw, ry + ROW_H, C_ROW_HOVER);
            }
            if (r > 0) g.fill(px + 2, ry, px + pw - 2, ry + 1, 0x18FFFFFF);
            int cx = px + 4, cy = ry + 5;
            if (selecting) {
                boolean sel = selected.contains(e);
                g.fill(cx - 1, cy - 1, cx + 9, cy + 9, 0xFFE0E0F0);
                g.fill(cx, cy, cx + 8, cy + 8, sel ? C_SELECT : 0xFF202028);
                if (sel) {
                    // tick mark
                    g.fill(cx + 1, cy + 4, cx + 3, cy + 6, 0xFFFFFFFF);
                    g.fill(cx + 3, cy + 5, cx + 4, cy + 7, 0xFFFFFFFF);
                    g.fill(cx + 4, cy + 2, cx + 5, cy + 6, 0xFFFFFFFF);
                    g.fill(cx + 5, cy + 1, cx + 7, cy + 3, 0xFFFFFFFF);
                }
            } else {
                g.fill(cx, cy, cx + 8, cy + 8, 0xFFA0A0B0);
                g.fill(cx + 1, cy + 1, cx + 7, cy + 7, e.isDone() ? 0xFF3CB043 : 0xFF202028);
            }
            if (e.item != null) g.item(e.item, px + 15, ry + 1);
        }
        for (int r = 0; r < rowsVisible; r++) {
            int i = scroll + r;
            if (i >= store.entries.size()) break;
            TodoEntry e = store.entries.get(i);
            int ry = listTop + r * ROW_H;
            int tx = px + (e.item != null ? 34 : 15);
            int right = px + pw - 12;
            if (!selecting && Rules.locked(e) && Rules.canDelete(e)) {
                // editing is locked, deleting is not: lock left of the "x"
                drawLock(g, px + pw - 20, ry + 5);
                right -= 9;
            }
            if (e.item != null) {
                String ct = counterText(e);
                int cw = g.textWidth(ct);
                int col = e.target > 0 && e.have >= e.target ? 0xFF55FF55 : (e.have > 0 ? 0xFFFFFF55 : 0xFFFF7777);
                if (!(field != null && editTarget && editIndex == i)) g.text(ct, right - cw - 2, ry + 5, col, true);
                right = right - cw - 6;
            }
            if (field != null && editIndex == i) {
                field.x = editTarget ? px + pw - 12 - 46 : tx - 2;
                field.y = ry + 3;
                continue;
            }
            String text = e.displayText();
            String shown = g.trim(text, Math.max(0, right - tx));
            if (shown.length() < text.length()) shown = g.trim(text, Math.max(0, right - tx - g.textWidth("..."))) + "...";
            if (e.isDone()) g.text("§m" + shown, tx, ry + 5, C_TEXT_DONE, false);
            else g.text(shown, tx, ry + 5, C_TEXT, true);
            if (selecting) continue;
            boolean delHover = inside(mx, my, px + pw - 11, ry, 10, ROW_H) && menu == null;
            if (Rules.locked(e) && !Rules.canDelete(e)) drawLock(g, px + pw - 9, ry + 5);
            else if (Rules.canDelete(e)) g.text("x", px + pw - 8, ry + 5, delHover ? 0xFFFF5555 : 0xFF707080, false);
        }
        if (field != null && editIndex >= scroll && editIndex < scroll + rowsVisible) field.draw(g, null);
    }

    /** Small padlock (7 x 8) for OP rows the server settings protect */
    private static void drawLock(Gfx g, int x, int y) {
        int c = 0xFFC8A040;
        g.fill(x + 1, y, x + 6, y + 1, c);
        g.fill(x + 1, y, x + 2, y + 4, c);
        g.fill(x + 5, y, x + 6, y + 4, c);
        g.fill(x, y + 3, x + 7, y + 8, c);
        g.fill(x + 3, y + 5, x + 4, y + 7, 0xFF303030);
    }

    private void drawSearch(Gfx g, int mx, int my) {
        if (searchField != null) {
            searchField.x = px + 4;
            searchField.y = listTop + 2;
            searchField.width = pw - 8;
            searchField.draw(g, tr("inventorytodo.search.hint"));
        }
        int gx = searchGridX(), gy = searchGridY(), cols = searchCols();
        if (results.isEmpty()) {
            String msg = (searchField == null || searchField.getText()
                .trim()
                .isEmpty()) ? tr("inventorytodo.search.prompt") : tr("inventorytodo.search.none");
            g.text(g.trim(msg, pw - 8), px + 4, gy + 5, C_TEXT_HINT, false);
            return;
        }
        for (int r = 0; r < SEARCH_ROWS; r++) {
            for (int c = 0; c < cols; c++) {
                int idx = (resultScroll + r) * cols + c;
                if (idx >= results.size()) break;
                int x = gx + c * 18, y = gy + r * 18;
                g.fill(x, y, x + 18, y + 18, inside(mx, my, x, y, 18, 18) ? 0x60FFFFFF : 0x20FFFFFF);
            }
        }
        for (int r = 0; r < SEARCH_ROWS; r++) {
            for (int c = 0; c < cols; c++) {
                int idx = (resultScroll + r) * cols + c;
                if (idx >= results.size()) break;
                g.item(results.get(idx), gx + c * 18 + 1, gy + r * 18 + 1);
            }
        }
    }

    private void drawSettings(Gfx g, int mx, int my) {
        List<String[]> rows = settingsRows();
        for (int i = 0; i < rows.size(); i++) {
            int y = listTop + 2 + i * SETTINGS_ROW_H;
            if (inside(mx, my, px, y, pw, SETTINGS_ROW_H)) g.fill(px, y, px + pw, y + SETTINGS_ROW_H, C_ROW_HOVER);
            String value = rows.get(i)[1];
            int vw = g.textWidth(value);
            String label = rows.get(i)[0];
            int avail = pw - 14 - vw;
            String shown = g.trim(label, avail);
            if (shown.length() < label.length()) shown = g.trim(label, Math.max(0, avail - g.textWidth("..."))) + "...";
            g.text(shown, px + 5, y + 3, C_TEXT, true);
            g.text(value, px + pw - 5 - vw, y + 3, 0xFFFFFF55, true);
        }
    }

    private void drawMenu(Gfx g, int mx, int my) {
        g.raise();
        Menu m = menu;
        g.fill(m.x - 1, m.y - 1, m.x + m.w + 1, m.y + m.h + 1, C_BORDER);
        g.fill(m.x, m.y, m.x + m.w, m.y + m.h, 0xF0181828);
        int hover = m.indexAt(mx, my);
        for (int r = 0; r < m.visible; r++) {
            int i = m.scroll + r;
            if (i >= m.items.size()) break;
            int y = m.y + 2 + r * MENU_ROW_H;
            MenuItem it = m.items.get(i);
            if (i == hover && it.enabled) g.fill(m.x + 1, y, m.x + m.w - 1, y + MENU_ROW_H, C_BTN_HOVER);
            // trim() counts color codes like the "[x] " prefix's as glyphs: only trim what really does not fit
            String label = g.textWidth(it.label) <= m.w - 7 ? it.label : g.trim(it.label, m.w - 7);
            g.text(label, m.x + 5, y + 2, it.color, it.enabled);
        }
        if (m.scroll > 0) g.text("\u25b2", m.x + m.w - 8, m.y + 2, C_TEXT_HINT, false);
        if (m.scroll + m.visible < m.items.size()) g.text("\u25bc", m.x + m.w - 8, m.y + m.h - 10, C_TEXT_HINT, false);
    }

    private void drawButton(Gfx g, int x, int y, int w, int h, String label, int mx, int my) {
        drawButton(g, x, y, w, h, label, mx, my, true);
    }

    private void drawButton(Gfx g, int x, int y, int w, int h, String label, int mx, int my, boolean enabled) {
        boolean hover = enabled && inside(mx, my, x, y, w, h) && menu == null;
        g.fill(x, y, x + w, y + h, hover ? C_BTN_HOVER : (enabled ? C_BTN : 0xFF2A2A3A));
        if (SHARE_GLYPH.equals(label)) {
            drawSwapArrows(g, x + (w - 8) / 2, y + (h - 9) / 2, enabled ? 0xFFFFFFFF : C_TEXT_OFF);
            return;
        }
        String s = g.trim(label, w - 2);
        if (s.isEmpty()) s = label;
        g.text(s, x + (w - g.textWidth(s)) / 2 + 1, y + (h - 8) / 2 + 1, enabled ? 0xFFFFFFFF : C_TEXT_OFF, enabled);
    }

    private static final String SHARE_GLYPH = "⇄";

    /** Two arrows (8 x 9) drawn with fills: old fonts have no good glyph for the share button */
    private static void drawSwapArrows(Gfx g, int x, int y, int c) {
        // right arrow on top
        g.fill(x, y + 2, x + 7, y + 3, c);
        g.fill(x + 5, y, x + 6, y + 5, c);
        g.fill(x + 6, y + 1, x + 7, y + 4, c);
        g.fill(x + 7, y + 2, x + 8, y + 3, c);
        // left arrow below
        g.fill(x + 1, y + 6, x + 8, y + 7, c);
        g.fill(x + 2, y + 4, x + 3, y + 9, c);
        g.fill(x + 1, y + 5, x + 2, y + 8, c);
        g.fill(x, y + 6, x + 1, y + 7, c);
    }

    /** Sub-pixel offset while dragging (applied by renderers that support it) */
    public float dragOffsetX() {
        return dragging ? dragFracX : 0f;
    }

    public float dragOffsetY() {
        return dragging ? dragFracY : 0f;
    }
}
