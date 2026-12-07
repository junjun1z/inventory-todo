package io.github.junjun1z.inventorytodo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import io.github.junjun1z.inventorytodo.compat.Compat;
import io.github.junjun1z.inventorytodo.compat.GuiUtil;
import io.github.junjun1z.inventorytodo.core.Core;
import io.github.junjun1z.inventorytodo.share.ChatShare;
import io.github.junjun1z.inventorytodo.share.ContainerMemory;
import io.github.junjun1z.inventorytodo.share.Proto;
import io.github.junjun1z.inventorytodo.share.Rules;
import io.github.junjun1z.inventorytodo.share.ShareClient;
import io.github.junjun1z.inventorytodo.share.ShareServer;

/**
 * The to-do panel drawn over inventory screens (any {@link GuiContainer}).
 * <p>
 * This class has no dependency on other mods. Input and rendering are fed to it by a frontend:
 * {@code VanillaFrontend} (standalone) or {@code NeiFrontend} (when NEI is installed).
 */
public final class TodoPanel {

    public static final TodoPanel INSTANCE = new TodoPanel();

    // ---- sizes ----
    private static final int HEADER_H = 12;
    private static final int ROW_H = 18;
    private static final int FOOTER_H = 14;
    private static final int MINI = 20;
    private static final int SEARCH_ROWS = 4;
    private static final int MENU_ROW_H = 12;
    /** Narrowest width when docked next to the inventory (narrower screens may overlap) */
    private static final int MIN_DOCKED_W = 100;
    private static final int MEMBERS_H = 11;
    private static final int TABS_H = 12;
    private static final int SEL_FOOTER_H = 41;

    // ---- colours ----
    private static final int C_BG = 0xE0101018;
    private static final int C_BORDER = 0xFF5A5A82;
    private static final int C_HEADER = 0xF0262640;
    private static final int C_ROW_HOVER = 0x30FFFFFF;
    private static final int C_BTN = 0xFF3A3A5C;
    private static final int C_BTN_HOVER = 0xFF5A5A8C;
    private static final int C_TEXT = 0xFFFFFF;
    private static final int C_TEXT_DONE = 0x808080;
    private static final int C_TEXT_HINT = 0x9090A0;
    private static final int C_TEXT_OFF = 0x707080;
    private static final int C_SELECT = 0xFF3C78E0;

    private final TodoStore store = Core.store();
    private boolean uiLoaded;

    // ---- layout (screen coordinates, recomputed every time) ----
    private int px, py, pw, ph;
    private int listTop, rowsVisible;
    private int scroll;
    private int screenW, screenH;

    // ---- dragging ----
    private boolean dragging, dragMoved, dragFromMini, dragFromTitle;
    private int dragOffX, dragOffY, dragStartX, dragStartY;
    // sub-pixel tracking of the real cursor every frame (smooth dragging)
    private boolean dragPolled;
    private float dragGrabX, dragGrabY, dragLastRawX, dragLastRawY;
    private float dragFracX, dragFracY;

    // ---- dragging the HUD's ghost frame ----
    private boolean hudDragging, hudDragMoved;
    private float hudGrabX, hudGrabY, hudStartX, hudStartY;
    private int hudDragW, hudDragH;

    // ---- row editing ----
    private GuiTextField field;
    private int editIndex = -1;
    private TodoEntry editEntry;
    private boolean editTarget;

    // ---- item search ----
    private boolean searchOpen;
    private GuiTextField searchField;
    private final List<ItemStack> results = new ArrayList<>();
    private int resultScroll;
    private String computedQuery = "";
    private long queryChangedAt;

    // ---- menus, sharing: selection mode and prompts ----
    private Menu menu;
    private boolean selecting;
    private final Set<TodoEntry> selected = Collections.newSetFromMap(new IdentityHashMap<TodoEntry, Boolean>());
    private Prompt prompt;

    // ---- highlight after adding ----
    private int flashIndex = -1;
    private long flashUntil;

    private int tickCounter;

    // ---- short status message above the footer ----
    private String status;
    private long statusUntil;

    private TodoPanel() {}

    // =====================================================================
    // helpers
    // =====================================================================

    private static Minecraft mc() {
        return Minecraft.getMinecraft();
    }

    private static FontRenderer font() {
        return mc().fontRenderer;
    }

    private static int textW(String s) {
        return font().getStringWidth(s);
    }

    private static String tr(String key, Object... args) {
        return args.length == 0 ? StatCollector.translateToLocal(key)
            : StatCollector.translateToLocalFormatted(key, args);
    }

    private static ShareClient share() {
        return ShareClient.INSTANCE;
    }

    private static boolean active(GuiContainer gui) {
        return gui != null && mc().thePlayer != null;
    }

    private void prepare(GuiContainer gui) {
        if (!uiLoaded) {
            store.loadUi();
            uiLoaded = true;
        }
        store.ensureLoaded();
        syncEdit();
        layout(gui);
    }

    /** Rows can change under the editor (shared lists): keep editing the same row object */
    private void syncEdit() {
        if (field == null || editEntry == null) return;
        int i = indexOf(editEntry);
        if (i < 0) {
            unfocus(field);
            field = null;
            editIndex = -1;
            editEntry = null;
        } else editIndex = i;
    }

    private int indexOf(TodoEntry e) {
        for (int i = 0; i < store.entries.size(); i++) if (store.entries.get(i) == e) return i;
        return -1;
    }

    private static boolean inside(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    private boolean insidePanel(int mx, int my) {
        return inside(mx, my, px, py, pw, ph) || (menu != null && inside(mx, my, menu.x, menu.y, menu.w, menu.h));
    }

    private static boolean isAddModifierDown() {
        String m = TodoConfig.addModifier.toUpperCase(Locale.ROOT);
        if ("SHIFT".equals(m)) return GuiScreen.isShiftKeyDown();
        if ("CTRL".equals(m)) return GuiScreen.isCtrlKeyDown();
        return Keyboard.isKeyDown(Keyboard.KEY_LMENU) || Keyboard.isKeyDown(Keyboard.KEY_RMENU);
    }

    /** "Alt" / "Ctrl" / "Shift" for help texts */
    private static String modifierName() {
        String m = TodoConfig.addModifier.toUpperCase(Locale.ROOT);
        if ("SHIFT".equals(m)) return "Shift";
        if ("CTRL".equals(m)) return "Ctrl";
        return "Alt";
    }

    private static boolean hasRecipeViewer() {
        return Compat.get()
            .hasRecipeViewer();
    }

    // =====================================================================
    // layout
    // =====================================================================

    private void layout(GuiContainer gui) {
        int sw = gui.width, sh = gui.height;
        screenW = sw;
        screenH = sh;
        if (store.minimized) {
            pw = MINI;
            ph = MINI;
        } else {
            pw = Math.min(TodoConfig.panelWidth, sw - 4);
            // When docked, shrink to the free space left of the inventory (don't cover armor slots etc.)
            if (store.mode != TodoStore.Mode.FREE) {
                int avail = GuiUtil.guiLeft(gui) - 6;
                if (avail >= MIN_DOCKED_W) pw = Math.min(pw, avail);
            }
            int membersH = (membersLine() ? MEMBERS_H : 0) + (tabsLine() ? TABS_H : 0);
            int footerH = footerH();
            int maxRowsByScreen = Math.max(1, (sh - 8 - HEADER_H - membersH - footerH) / ROW_H);
            int body;
            if (prompt != null) {
                body = promptHeight();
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
                    .max(1, Math.min(store.entries.size(), Math.min(TodoConfig.maxVisibleRows, maxRowsByScreen)));
                body = rowsVisible * ROW_H;
            }
            ph = HEADER_H + membersH + body + footerH;
        }

        switch (store.mode) {
            case LEFT:
                px = 2;
                py = GuiUtil.guiTop(gui);
                break;
            case FREE:
                px = store.freeX;
                py = store.freeY;
                break;
            case FOLLOW:
            default:
                px = GuiUtil.guiLeft(gui) - pw - 4;
                if (px < 2) px = 2;
                py = GuiUtil.guiTop(gui);
                break;
        }
        px = clamp(px, 0, Math.max(0, sw - pw));
        py = clamp(py, 0, Math.max(0, sh - ph));
        listTop = py + HEADER_H
            + (!store.minimized && membersLine() ? MEMBERS_H : 0)
            + (!store.minimized && tabsLine() ? TABS_H : 0);
        scroll = clamp(scroll, 0, Math.max(0, store.entries.size() - rowsVisible));
    }

    /** Members line under the header while a shared list is shown */
    private boolean membersLine() {
        return prompt == null && !searchOpen && share().active() != null;
    }

    /** Tab line (Mine / Shared / Server) under the header when the server has the mod and more than "Mine" exists */
    private boolean tabsLine() {
        ShareClient sc = share();
        return prompt == null && !searchOpen
            && sc.hasServerMod()
            && (sc.sharedTab() || sc.serverTab() || !sc.mineTab());
    }

    /** Tab whose content is shown: -1 = no tab at all (personal and shared lists off, no oplist) */
    private int viewTab() {
        ShareClient sc = share();
        if (sc.active() != null) {
            sc.emptyShared = false;
            return sc.tabShown();
        }
        if (sc.emptyShared && sc.sharedTab()) return ShareClient.TAB_SHARED;
        sc.emptyShared = false;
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
        return selecting && prompt == null && !searchOpen ? SEL_FOOTER_H : FOOTER_H;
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
        TITLE,
        MEMBERS,
        BTN_HELP,
        BTN_MODE,
        BTN_MIN,
        BTN_HUD,
        ROW_CHECK,
        ROW_ICON,
        ROW_TEXT,
        ROW_COUNT,
        ROW_DEL,
        BTN_ADD_TEXT,
        BTN_ADD_ITEM,
        BTN_SHARE,
        BTN_SEARCH_CLOSE,
        SEARCH_FIELD,
        SEARCH_RESULT,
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
        EMPTY_INVITE,
        MENU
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

    private int btnHelpX() {
        return px + pw - 35;
    }

    private int btnHudX() {
        return px + pw - 47;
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

    /** Footer buttons of the current view (drawing and hit testing use the same list) */
    private List<Btn> footerButtons() {
        List<Btn> b = new ArrayList<>();
        int fy = footerY();
        if (prompt != null) {
            row(
                b,
                fy + 1,
                new HitType[] { HitType.PROMPT_OK, HitType.PROMPT_CANCEL },
                new String[] { prompt.okLabel, tr("inventorytodo.share.btn.cancel") },
                new boolean[] { true, true });
        } else if (searchOpen) {
            b.add(
                new Btn(
                    HitType.BTN_SEARCH_CLOSE,
                    px + ADD_TEXT_X,
                    fy + 1,
                    ADD_TEXT_W,
                    tr("inventorytodo.btn.close"),
                    true));
        } else if (selecting) {
            int n = selectedRows().size();
            boolean all = n == store.entries.size() && n > 0;
            String allLabel = tr(all ? "inventorytodo.share.sel.none" : "inventorytodo.share.sel.all");
            b.add(
                new Btn(
                    HitType.SEL_ALL,
                    px + 3,
                    fy + 1,
                    Math.min(pw / 2, textW(allLabel) + 10),
                    allLabel,
                    !store.entries.isEmpty()));
            row(
                b,
                fy + 14,
                new HitType[] { HitType.SEL_SEND, HitType.SEL_COPY },
                new String[] { tr("inventorytodo.share.btn.send"), tr("inventorytodo.share.btn.copy") },
                new boolean[] { n > 0 && n <= ChatShare.MAX_ROWS && Rules.canSend(), n > 0 });
            row(
                b,
                fy + 27,
                new HitType[] { HitType.SEL_SHARED, HitType.SEL_CANCEL },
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
            int bw = i == n - 1 ? avail - used
                : avail >= need ? w[i] + (avail - need) / n : w[i] * avail / Math.max(1, need);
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

    private boolean footerEnabled(HitType t) {
        for (Btn b : footerButtons()) if (b.type == t) return b.enabled;
        return false;
    }

    private int counterWidth(TodoEntry e) {
        return textW(counterText(e)) + 4;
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

    private Hit hitTest(int mx, int my) {
        if (menu != null && inside(mx, my, menu.x, menu.y, menu.w, menu.h)) return new Hit(HitType.MENU, -1);
        if (!inside(mx, my, px, py, pw, ph)) return NO_HIT;
        if (store.minimized) return new Hit(HitType.MINI, -1);

        if (my < py + HEADER_H) {
            if (inside(mx, my, btnMinX(), py + 1, 10, 10)) return new Hit(HitType.BTN_MIN, -1);
            if (inside(mx, my, btnModeX(), py + 1, 10, 10)) return new Hit(HitType.BTN_MODE, -1);
            if (inside(mx, my, btnHelpX(), py + 1, 10, 10)) return new Hit(HitType.BTN_HELP, -1);
            if (inside(mx, my, btnHudX(), py + 1, 10, 10)) return new Hit(HitType.BTN_HUD, -1);
            if (mx < Math.min(btnHudX() - 2, px + 4 + textW(EnumChatFormatting.getTextWithoutFormattingCodes(title()))))
                return new Hit(HitType.TITLE, -1);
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
            if (prompt.field != null && inside(mx, my, prompt.fx, prompt.fy, prompt.fw, 12))
                return new Hit(HitType.PROMPT_FIELD, -1);
            return new Hit(HitType.BODY, -1);
        }

        if (searchOpen) {
            if (inside(mx, my, px + 4, listTop + 2, pw - 8, 12)) return new Hit(HitType.SEARCH_FIELD, -1);
            int gx = searchGridX(), gy = searchGridY(), cols = searchCols();
            if (mx >= gx && my >= gy && mx < gx + cols * 18 && my < gy + SEARCH_ROWS * 18) {
                int c = (mx - gx) / 18, r = (my - gy) / 18;
                int idx = (resultScroll + r) * cols + c;
                if (idx < results.size()) return new Hit(HitType.SEARCH_RESULT, idx);
            }
            return new Hit(HitType.BODY, -1);
        }

        if (noRowsView()) {
            if (emptyView()) {
                int line = (int) Math.floor((my - listTop - 2) / 12.0);
                if (line == 1) return new Hit(HitType.EMPTY_NEW, -1);
                if (line >= 2 && line - 2 < share().invites()
                    .size()) return new Hit(HitType.EMPTY_INVITE, line - 2);
            }
            return new Hit(HitType.BODY, -1);
        }
        int r = (my - listTop) / ROW_H;
        int i = scroll + r;
        if (r < 0 || r >= rowsVisible || i >= store.entries.size()) return new Hit(HitType.BODY, -1);
        TodoEntry e = store.entries.get(i);
        int ry = listTop + r * ROW_H;
        if (inside(mx, my, px + pw - 11, ry, 10, ROW_H)) return new Hit(HitType.ROW_DEL, i);
        if (inside(mx, my, px + 2, ry, 12, ROW_H)) return new Hit(HitType.ROW_CHECK, i);
        if (e.item != null) {
            if (inside(mx, my, px + 15, ry + 1, 16, 16)) return new Hit(HitType.ROW_ICON, i);
            int cw = counterWidth(e);
            int cx = px + pw - 12 - cw;
            if (inside(mx, my, cx, ry, cw, ROW_H)) return new Hit(HitType.ROW_COUNT, i);
        }
        return new Hit(HitType.ROW_TEXT, i);
    }

    // =====================================================================
    // data
    // =====================================================================

    private static boolean sameItem(ItemStack a, ItemStack b) {
        if (a == null || b == null) return false;
        if (a.getItem() != b.getItem() || a.getItemDamage() != b.getItemDamage()) return false;
        return ItemStack.areItemStackTagsEqual(a, b);
    }

    /** Adds an item row. If the item is already listed, that row is highlighted instead. */
    private void addItem(ItemStack stack, int target) {
        if (stack == null || stack.getItem() == null) return;
        if (noRowsView()) {
            showStatus(tr(viewTab() < 0 ? "inventorytodo.tab.none" : "inventorytodo.tab.shared.empty"));
            return;
        }
        if (!allowed(Rules.canAdd())) return;
        for (int i = 0; i < store.entries.size(); i++) {
            if (sameItem(store.entries.get(i).item, stack)) {
                flash(i);
                return;
            }
        }
        int t = target > 0 ? target : Math.max(1, stack.getMaxStackSize());
        store.entries.add(TodoEntry.item(stack, t));
        recount();
        store.save();
        int idx = store.entries.size() - 1;
        scrollTo(idx);
        flash(idx);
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

    /** Recounts how many of each goal item you have (inventory, plus the open container if enabled) */
    private void recount() {
        Core.recount(mc().currentScreen);
    }

    /** Adds the crafting ingredients for the item of a row (amounts for the remaining goal) */
    private void addIngredients(int idx) {
        TodoEntry e = store.entries.get(idx);
        if (e.item == null) return;
        if (!allowed(Rules.canAdd())) return;
        RecipeHelper.Recipe r = RecipeHelper.find(e.item);
        if (r == null) {
            showStatus(tr("inventorytodo.status.norecipe"));
            return;
        }
        int goal = e.target > 0 ? e.target - Math.min(e.have, e.target) : 1;
        if (goal <= 0) goal = Math.max(1, e.target);
        int crafts = (goal + r.outputCount - 1) / r.outputCount;
        int last = -1;
        for (RecipeHelper.Ingredient in : r.ingredients) {
            int amount = (int) Math.min(999_999_999L, (long) in.count * crafts);
            int found = -1;
            for (int i = 0; i < store.entries.size(); i++) {
                if (sameItem(store.entries.get(i).item, in.stack) && Rules.canEdit(store.entries.get(i))) {
                    found = i;
                    break;
                }
            }
            if (found >= 0) {
                TodoEntry ex = store.entries.get(found);
                ex.target = (int) Math.min(999_999_999L, (long) ex.target + amount);
                last = found;
            } else {
                store.entries.add(TodoEntry.item(in.stack, amount));
                last = store.entries.size() - 1;
            }
        }
        recount();
        store.save();
        if (last >= 0) flash(last);
        showStatus(tr("inventorytodo.status.ingredients", e.displayText()));
    }

    /** Shows "locked" and returns false when the server settings do not allow a change */
    private boolean allowed(boolean ok) {
        if (!ok) showStatus(tr("inventorytodo.op.msg.locked"));
        return ok;
    }

    /** opconfig from chat: opens the server settings screen */
    public void openServerSettings() {
        io.github.junjun1z.inventorytodo.core.ServerSettingsScreen.openLater(mc().currentScreen);
    }

    /** Fallback without the settings screen: the server settings in chat with buttons that change them */
    public void openServerSettingsChat() {
        ShareServer.Config c = share().serverConfig();
        mc().thePlayer
            .addChatMessage(new net.minecraft.util.ChatComponentText("\u00a7e" + tr("inventorytodo.op.config.title")));
        for (String k : ShareServer.Config.KEYS) {
            String v = c.get(k);
            List<String[]> b = new ArrayList<>();
            if (ShareServer.Config.isBool(k)) {
                boolean on = Boolean.parseBoolean(v);
                b.add(
                    new String[] { "[" + tr(on ? "inventorytodo.state.off" : "inventorytodo.state.on") + "]",
                        "/invtodo opconfig " + k + " " + !on, tr("inventorytodo.op.setting." + k + ".desc") });
            } else {
                int n = Integer.parseInt(v);
                b.add(new String[] { "[-]", "/invtodo opconfig " + k + " " + Math.max(1, n / 2), null });
                b.add(new String[] { "[+]", "/invtodo opconfig " + k + " " + Math.min(10000, n * 2), null });
            }
            Core.mc()
                .chatButtons("\u00a77" + tr("inventorytodo.op.setting." + k) + ": \u00a7f" + v, b);
        }
    }

    private void showStatus(String s) {
        status = s;
        statusUntil = System.currentTimeMillis() + 2500;
    }

    // ---- HUD access ----

    /** The current list (for the HUD) */
    /** The personal list (HUD pins), loaded */
    List<TodoEntry> personalForHud() {
        entriesForHud();
        return store.personal;
    }

    List<TodoEntry> entriesForHud() {
        if (!uiLoaded) {
            store.loadUi();
            uiLoaded = true;
        }
        store.ensureLoaded();
        return store.entries;
    }

    /** Recount while no screen is open (for the HUD) */
    void refreshForHud() {
        entriesForHud();
        Core.recount(null);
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
        field = new GuiTextField(font(), 0, 0, w, 12);
        field.setMaxStringLength(target ? 9 : 200);
        field.setText(target ? String.valueOf(e.target) : (e.text == null ? "" : e.text));
        field.setFocused(true);
        field.setCursorPositionEnd();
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
                // empty note rows are removed
                if (e.item == null && e.text.trim()
                    .isEmpty()) {
                    store.entries.remove(editIndex);
                }
            }
            store.save();
        }
        unfocus(field);
        field = null;
        editIndex = -1;
        editEntry = null;
    }

    private void cancelEdit() {
        syncEdit();
        if (field == null) return;
        if (!editTarget && editIndex >= 0 && editIndex < store.entries.size()) {
            TodoEntry e = store.entries.get(editIndex);
            // a row that was just created and is still empty is removed on cancel
            if (e.item == null && (e.text == null || e.text.trim()
                .isEmpty())) {
                store.entries.remove(editIndex);
                store.save();
            }
        }
        unfocus(field);
        field = null;
        editIndex = -1;
        editEntry = null;
    }

    /**
     * Unfocus a text field before dropping it. lwjgl3ify starts/stops OS text input (IME) on focus changes,
     * so it would stay open otherwise.
     */
    private static void unfocus(GuiTextField f) {
        if (f != null && f.isFocused()) f.setFocused(false);
    }

    // ---- search ----

    private void openSearch() {
        commitEdit();
        searchOpen = true;
        searchField = new GuiTextField(font(), 0, 0, Math.max(40, pw - 8), 12);
        searchField.setMaxStringLength(100);
        searchField.setFocused(true);
        results.clear();
        resultScroll = 0;
        computedQuery = "";
    }

    private void closeSearch() {
        searchOpen = false;
        unfocus(searchField);
        searchField = null;
        results.clear();
    }

    private void updateSearchIfNeeded() {
        if (!searchOpen || searchField == null) return;
        String q = searchField.getText();
        if (q.equals(computedQuery)) return;
        // wait a little while typing (don't search huge item lists on every key)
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

        // "modid:name" or "modid:name:meta"
        String idPart = null;
        int idMeta = -1;
        if (q.indexOf(':') >= 0) {
            String[] parts = q.split(":");
            if (parts.length == 3 && parts[2].matches("\\d+")) {
                idPart = parts[0] + ":" + parts[1];
                idMeta = Integer.parseInt(parts[2]);
            } else {
                idPart = q;
            }
        }

        List<ItemStack> src = Compat.get()
            .itemList();
        if (src == null) return;
        try {
            for (ItemStack s : src) {
                if (results.size() >= 2000) break;
                if (s == null || s.getItem() == null) continue;
                if (idPart != null) {
                    String reg = String.valueOf(Item.itemRegistry.getNameForObject(s.getItem()))
                        .toLowerCase(Locale.ROOT);
                    if (idMeta >= 0) {
                        if (reg.equals(idPart) && s.getItemDamage() == idMeta) results.add(s);
                    } else if (reg.contains(idPart)) {
                        results.add(s);
                    }
                    continue;
                }
                String name;
                try {
                    name = s.getDisplayName();
                } catch (Throwable t) {
                    continue;
                }
                if (name != null && EnumChatFormatting.getTextWithoutFormattingCodes(name)
                    .toLowerCase(Locale.ROOT)
                    .contains(q)) {
                    results.add(s);
                } else if (EnglishNames.matches(s, q)) {
                    // English names (as used by wikis) and registry names work in every language
                    results.add(s);
                }
            }
        } catch (RuntimeException ex) {
            // the item list changed while searching (e.g. NEI reloading); the next key press searches again
            InventoryTodo.LOG.debug("Item list changed during search", ex);
        }

        // Exact ID of an item that is not in any list (hidden/technical items)
        if (results.isEmpty() && idPart != null) {
            Object obj = Item.itemRegistry.getObject(idPart);
            if (obj instanceof Item) results.add(new ItemStack((Item) obj, 1, Math.max(0, idMeta)));
        }
    }

    // =====================================================================
    // menus
    // =====================================================================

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

        int indexAt(int mx, int my) {
            if (mx < x || mx >= x + w || my < y + 2 || my >= y + h - 2) return -1;
            int i = (my - y - 2) / MENU_ROW_H + scroll;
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

    /** Row right-click: send / copy / add to a shared list */
    private void rowMenu(int idx, int mx, int my) {
        final TodoEntry e = store.entries.get(idx);
        final List<TodoEntry> one = Collections.singletonList(e);
        List<MenuItem> items = new ArrayList<>();
        // only what the server settings allow (no refused clicks)
        if (Rules.canSend())
            items.add(new MenuItem(tr("inventorytodo.share.menu.send_row"), () -> sendMenu(one, mx, my)));
        items.add(new MenuItem(tr("inventorytodo.share.menu.copy_row"), () -> copyRows(one)));
        if (share().available())
            items.add(new MenuItem(tr("inventorytodo.share.menu.add_shared_row"), () -> toSharedMenu(one, mx, my)));
        showMenu(items, mx, my);
    }

    // =====================================================================
    // sharing: menus, selection mode, prompts
    // =====================================================================

    /** A small question shown in the panel body: text, optional text field, OK / Cancel in the footer */
    private static final class Prompt {

        final String text;
        final GuiTextField field;
        final String okLabel;
        final Consumer<String> ok;
        int fx, fy, fw;

        Prompt(String text, GuiTextField field, String okLabel, Consumer<String> ok) {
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
        GuiTextField f = new GuiTextField(font(), 0, 0, Math.max(40, pw - 8), 12);
        f.setMaxStringLength(Proto.MAX_NAME);
        f.setText(initial == null ? "" : initial);
        f.setFocused(true);
        f.setCursorPositionEnd();
        prompt = new Prompt(text, f, tr("inventorytodo.share.btn.ok"), ok);
    }

    private void closeViews() {
        commitEdit();
        closeSearch();
        closePrompt();
        menu = null;
    }

    private void closePrompt() {
        if (prompt != null) unfocus(prompt.field);
        prompt = null;
    }

    private void promptOk() {
        Prompt p = prompt;
        if (p == null) return;
        String v = p.field == null ? "" : p.field.getText();
        if (p.field != null && Proto.cleanName(v)
            .isEmpty()) return;
        closePrompt();
        p.ok.accept(v);
    }

    private int promptHeight() {
        int lines = wrap(prompt.text, pw - 8).size();
        return 4 + lines * 10 + (prompt.field != null ? 16 : 0) + 2;
    }

    /** Word wrap (CJK text breaks anywhere) */
    private static List<String> wrap(String text, int width) {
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
                    out.add(
                        line.toString()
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
            out.add(
                line.toString()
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
        if (Rules.canAddPersonal())
            items.add(new MenuItem(tr("inventorytodo.share.menu.import"), this::importClipboard));
        items.add(new MenuItem(tr("inventorytodo.share.menu.lists"), () -> listMenu(mx, my)));
        items.add(
            new MenuItem(
                tr("inventorytodo.config.hudSource") + ": "
                    + tr("inventorytodo.hud_source." + TodoConfig.hudSource.toLowerCase(Locale.ROOT)),
                () -> {
                    TodoConfig.hudSource = "PINNED".equals(TodoConfig.hudSource) ? "CURRENT" : "PINNED";
                    TodoConfig.saveHudPins();
                    shareMenu(mx, my);
                }));
        items.add(new MenuItem(tr("inventorytodo.config.hudPins"), () -> pinsMenu(mx, my)));
        showMenu(items, mx, my);
    }

    private static final int[] HUD_ROW_CHOICES = { 3, 4, 5, 6, 8, 10, 12, 15, 20 };

    private static int nextChoice(int[] choices, int cur) {
        for (int c : choices) if (c > cur) return c;
        return choices[0];
    }

    /** HUD pins: tick lists to show them stacked on the HUD; lines and hide-done per pinned list */
    private void pinsMenu(int mx, int my) {
        ShareClient sc = share();
        List<MenuItem> items = new ArrayList<>();
        List<String[]> lists = new ArrayList<>();
        if (sc.mineTab()) lists.add(
            new String[] { "personal",
                sc.hasServerMod() ? sc.tabName(ShareClient.TAB_MINE) : tr("inventorytodo.share.personal") });
        for (ShareClient.SharedList l : sc.lists()) lists.add(
            new String[] { l.id,
                sc.tabName(l.managed ? ShareClient.TAB_SERVER : ShareClient.TAB_SHARED) + ": " + l.name });
        for (String[] l : lists) {
            TodoConfig.Pin p = TodoConfig.pin(l[0]);
            items.add(new MenuItem((p != null ? "§a[x] §f" : "§7[ ] §f") + l[1], () -> {
                TodoConfig.Pin q = TodoConfig.pin(l[0]);
                if (q != null) TodoConfig.hudPins.remove(q);
                else {
                    TodoConfig.hudPins.add(new TodoConfig.Pin(l[0], l[1]));
                    TodoConfig.hudSource = "PINNED";
                }
                TodoConfig.saveHudPins();
                pinsMenu(mx, my);
            }));
            if (p == null) continue;
            items.add(new MenuItem("§7    " + tr("inventorytodo.hud.pin.lines", p.maxRows), () -> {
                p.maxRows = nextChoice(HUD_ROW_CHOICES, p.maxRows);
                TodoConfig.saveHudPins();
                pinsMenu(mx, my);
            }));
            items.add(
                new MenuItem(
                    "§7    " + tr(
                        "inventorytodo.hud.pin.hide_done",
                        tr(p.hideDone ? "inventorytodo.state.on" : "inventorytodo.state.off")),
                    () -> {
                        p.hideDone = !p.hideDone;
                        TodoConfig.saveHudPins();
                        pinsMenu(mx, my);
                    }));
        }
        if (!"PINNED".equals(TodoConfig.hudSource)) items.add(MenuItem.off(tr("inventorytodo.hud.pin.inactive")));
        showMenu(items, mx, my);
    }

    /** Shows a tab: Mine = personal list, Shared / Server = the list shown there last (or the first) */
    private void showTab(int tab) {
        ShareClient sc = share();
        closeViews();
        stopSelecting();
        sc.emptyShared = false;
        if (tab == ShareClient.TAB_MINE) {
            sc.switchTo(null);
            return;
        }
        ShareClient.SharedList l = sc.tabList(tab);
        if (l != null) sc.switchTo(l.id);
        else if (tab == ShareClient.TAB_SHARED) {
            if (sc.mineTab()) sc.switchTo(null);
            sc.emptyShared = true;
        }
    }

    /** List picker of the Shared / Server tab (click on the shown tab) */
    private void pickerMenu(int tab, int mx, int my) {
        ShareClient sc = share();
        String active = store.sharedId();
        List<MenuItem> items = new ArrayList<>();
        for (ShareClient.SharedList l : sc.listsOfType(tab == ShareClient.TAB_SERVER)) {
            String label = (l.id.equals(active) ? "§e> " : "   ") + (sc.viewer(l) ? "§8" : "")
                + l.name
                + " §7("
                + l.rows.size()
                + ")"
                + (l.unseen ? " §c!" : "");
            items.add(new MenuItem(label, () -> {
                sc.emptyShared = false;
                sc.switchTo(l.id);
            }));
        }
        if (tab == ShareClient.TAB_SHARED) {
            for (ShareClient.Invite inv : sc.invites()) items.add(
                new MenuItem(
                    "§a" + tr("inventorytodo.share.menu.invite_from", inv.name, inv.from),
                    () -> sc.reply(inv.list, true)));
            items.add(new MenuItem(tr("inventorytodo.share.menu.new"), () -> newListMenu(mx, my)));
        }
        if (tab == ShareClient.TAB_SERVER && sc.isOp()) items.add(
            new MenuItem(
                (sc.showAllOplists() ? "§a[x] §f" : "§7[ ] §f") + tr("inventorytodo.tab.show_all"),
                () -> sc.setShowAllOplists(!sc.showAllOplists())));
        if (items.isEmpty()) items.add(MenuItem.off(tr("inventorytodo.share.cmd.no_lists")));
        showMenu(items, mx, my);
    }

    /** Header title click: personal list, shared lists, invites, new shared list */
    private void listMenu(int mx, int my) {
        ShareClient sc = share();
        String active = store.sharedId();
        List<MenuItem> items = new ArrayList<>();
        if (sc.mineTab()) items.add(
            new MenuItem(
                (active == null ? "§e> " : "   ") + sc.tabName(ShareClient.TAB_MINE),
                () -> sc.switchTo(null)));
        for (ShareClient.SharedList l : sc.lists()) {
            String label = (l.id.equals(active) ? "§e> " : "   ") + (l.managed ? "§b" : "")
                + l.name
                + " §7("
                + l.rows.size()
                + ")";
            items.add(new MenuItem(label, () -> sc.switchTo(l.id)));
        }
        for (ShareClient.Invite inv : sc.invites()) items.add(
            new MenuItem(
                "§a" + tr("inventorytodo.share.menu.invite_from", inv.name, inv.from),
                () -> sc.reply(inv.list, true)));
        String why = sc.unavailableReason();
        if (why != null) items.add(MenuItem.off(why));
        else items.add(new MenuItem(tr("inventorytodo.share.menu.new"), () -> newListMenu(mx, my)));
        showMenu(items, mx, my);
    }

    /** New shared list: from the whole personal list or empty */
    private void newListMenu(int mx, int my) {
        List<MenuItem> items = new ArrayList<>();
        if (share().mineTab()) items.add(
            new MenuItem(tr("inventorytodo.share.menu.new_all"), () -> askNewList(new ArrayList<>(store.personal))));
        items.add(new MenuItem(tr("inventorytodo.share.menu.new_empty"), () -> askNewList(new ArrayList<>())));
        showMenu(items, mx, my);
    }

    private void askNewList(List<TodoEntry> rows) {
        askName(tr("inventorytodo.share.prompt.new", rows.size()), "", name -> share().create(name, rows));
    }

    /** Recipient picker for a whisper */
    private void sendMenu(List<TodoEntry> rows, int mx, int my) {
        if (rows.size() > ChatShare.MAX_ROWS) {
            showStatus(tr("inventorytodo.share.send.max", ChatShare.MAX_ROWS));
            return;
        }
        List<MenuItem> items = new ArrayList<>();
        for (String name : share().recipients()) items.add(new MenuItem(name, () -> {
            String err = share().sendTo(name, rows);
            showStatus(err != null ? err : tr("inventorytodo.share.send.queued", name));
            if (err == null) stopSelecting();
        }));
        if (items.isEmpty()) items.add(MenuItem.off(tr("inventorytodo.share.menu.no_players")));
        showMenu(items, mx, my);
    }

    private void copyRows(List<TodoEntry> rows) {
        share().copy(rows);
        showStatus(tr("inventorytodo.share.copied", rows.size()));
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
            showStatus(err[0]);
            return;
        }
        ask(tr("inventorytodo.share.prompt.import", rows.size()), tr("inventorytodo.share.btn.add"), () -> {
            int n = share().importRows(rows);
            showStatus(tr("inventorytodo.share.import.done", n));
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
        for (String a : Rules.membersMenu(
            l.managed,
            sc.isOp(),
            l.isOwner(
                Core.mc()
                    .playerName()),
            sc.viewer(l))) {
            switch (a) {
                case "info":
                    items.add(MenuItem.off(tr("inventorytodo.tab.oplist_info")));
                    break;
                case "add":
                    items.add(new MenuItem(tr("inventorytodo.share.menu.add_member"), () -> {
                        List<String> names = new ArrayList<>();
                        for (String p : Core.mc()
                            .onlinePlayerNames()) if (!l.hasMember(p) && !names.contains(p)) names.add(p);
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
                    items.add(
                        new MenuItem(
                            tr("inventorytodo.share.menu.kick"),
                            () -> pick(
                                others(l),
                                "inventorytodo.share.menu.no_members",
                                p -> ask(
                                    tr("inventorytodo.share.prompt.kick", p, l.name),
                                    tr("inventorytodo.share.btn.kick"),
                                    () -> sc.kick(l.id, p)),
                                mx,
                                my)));
                    break;
                case "leave":
                    items.add(
                        new MenuItem(
                            tr("inventorytodo.share.menu.leave"),
                            () -> ask(
                                tr(
                                    l.managed ? "inventorytodo.share.prompt.leave_oplist"
                                        : l.members.size() <= 1 ? "inventorytodo.share.prompt.leave_last"
                                            : "inventorytodo.share.prompt.leave",
                                    l.name),
                                tr("inventorytodo.share.btn.leave"),
                                () -> sc.leave(l.id))));
                    break;
                case "rename":
                    items.add(
                        new MenuItem(
                            tr("inventorytodo.share.menu.rename"),
                            () -> askName(tr("inventorytodo.share.prompt.rename"), l.name, n -> sc.rename(l.id, n))));
                    break;
                case "owner":
                    items.add(
                        new MenuItem(
                            tr("inventorytodo.share.menu.owner"),
                            () -> pick(
                                others(l),
                                "inventorytodo.share.menu.no_members",
                                p -> ask(
                                    tr("inventorytodo.share.prompt.owner", p, l.name),
                                    tr("inventorytodo.share.btn.ok"),
                                    () -> sc.transfer(l.id, p)),
                                mx,
                                my)));
                    break;
                case "disband":
                    items.add(
                        new MenuItem(
                            tr("inventorytodo.share.menu.disband"),
                            () -> ask(
                                tr("inventorytodo.share.prompt.disband", l.name),
                                tr("inventorytodo.share.btn.disband"),
                                () -> sc.disband(l.id)),
                            0xFF8080,
                            true));
                    break;
                default:
                    break;
            }
        }
        showMenu(items, mx, my);
    }

    private static List<String> others(ShareClient.SharedList l) {
        List<String> out = new ArrayList<>();
        String me = Core.mc()
            .playerName();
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
        if (noRowsView())
            return share().hasServerMod() && viewTab() >= 0 ? share().tabName(viewTab()) : tr("inventorytodo.title");
        int done = store.entries.size() - remainingCount();
        String name = l != null ? l.name : tr("inventorytodo.title");
        String count = " " + EnumChatFormatting.GRAY + done + "/" + store.entries.size();
        if (textW(name + count) > width) {
            int room = Math.max(0, width - textW(count) - textW("..."));
            name = font().trimStringToWidth(name, room) + "...";
        }
        return name + count;
    }

    /** "Members: a ●, b ○" */
    private static String membersText(ShareClient.SharedList l) {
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
    // input (called by the frontends)
    // =====================================================================

    /** @return true if the key was used (and must not reach the screen) */
    public boolean keyTyped(GuiContainer gui, char c, int key) {
        if (!active(gui)) return false;
        if (menu != null && key == Keyboard.KEY_ESCAPE) {
            menu = null;
            return true;
        }
        if (field != null) {
            if (key == Keyboard.KEY_ESCAPE) {
                cancelEdit();
            } else if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) {
                commitEdit();
            } else if (!editTarget || c < 32 || Character.isDigit(c)) {
                field.textboxKeyTyped(c, key);
            }
            return true; // swallow every key while typing ("e" must not close the inventory)
        }
        if (prompt != null) {
            if (key == Keyboard.KEY_ESCAPE) closePrompt();
            else if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) promptOk();
            else if (prompt.field != null) prompt.field.textboxKeyTyped(c, key);
            else return false;
            return true;
        }
        if (selecting && key == Keyboard.KEY_ESCAPE) {
            stopSelecting();
            return true;
        }
        if (searchOpen && searchField != null && searchField.isFocused()) {
            if (key == Keyboard.KEY_ESCAPE) {
                closeSearch();
            } else if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) {
                computedQuery = searchField.getText();
                runSearch(computedQuery);
                if (results.size() == 1) {
                    addItem(results.get(0), 0);
                    closeSearch();
                }
            } else {
                searchField.textboxKeyTyped(c, key);
                queryChangedAt = System.currentTimeMillis();
            }
            return true;
        }
        if (searchOpen && key == Keyboard.KEY_ESCAPE) {
            closeSearch();
            return true;
        }
        int addKey = KeyBindings.ADD_HOVERED.getKeyCode();
        if (addKey != 0 && key == addKey) {
            int mx = Mouse.getX() * gui.width / mc().displayWidth;
            int my = gui.height - Mouse.getY() * gui.height / mc().displayHeight - 1;
            prepare(gui);
            ItemStack s = insidePanel(mx, my) ? null
                : Compat.get()
                    .hoveredStack(gui, mx, my);
            if (s != null) {
                addItem(s, 0);
                return true;
            }
        }
        return false;
    }

    /** True while a text field has focus */
    public boolean isTyping() {
        return field != null || (prompt != null && prompt.field != null)
            || (searchOpen && searchField != null && searchField.isFocused());
    }

    /** @return true if the click was used (and must not reach the screen) */
    public boolean mouseClicked(GuiContainer gui, int mx, int my, int button) {
        if (!active(gui)) return false;
        prepare(gui);

        if (menu != null) {
            int i = menu.indexAt(mx, my);
            Menu m = menu;
            menu = null;
            if (i >= 0 && m.items.get(i).enabled && m.items.get(i).run != null) {
                try {
                    m.items.get(i).run.run();
                } catch (Throwable t) {
                    InventoryTodo.LOG.error("Menu action failed", t);
                }
            }
            return true;
        }

        Hit h = hitTest(mx, my);

        if (prompt != null) {
            if (h.type == HitType.NONE) return hudPress(gui, mx, my, button);
            if (h.type == HitType.PROMPT_OK) promptOk();
            else if (h.type == HitType.PROMPT_CANCEL) closePrompt();
            else if (h.type == HitType.PROMPT_FIELD && prompt.field != null) prompt.field.mouseClicked(mx, my, button);
            else if (button == 0 && (h.type == HitType.HEADER || h.type == HitType.TITLE))
                startDrag(gui, mx, my, false, false);
            return true;
        }

        if (selecting && h.index >= 0
            && (h.type == HitType.ROW_CHECK || h.type == HitType.ROW_ICON
                || h.type == HitType.ROW_TEXT
                || h.type == HitType.ROW_COUNT
                || h.type == HitType.ROW_DEL)) {
            TodoEntry e = store.entries.get(h.index);
            if (!selected.remove(e)) selected.add(e);
            return true;
        }

        // clicking elsewhere while editing saves the edit
        if (field != null) {
            boolean onSameRow = (h.type == HitType.ROW_TEXT || h.type == HitType.ROW_COUNT) && h.index == editIndex;
            if (onSameRow) {
                field.mouseClicked(mx, my, button);
                return true;
            }
            commitEdit();
            layout(gui);
            h = hitTest(mx, my);
        }

        if (h.type == HitType.NONE) {
            if (hudPress(gui, mx, my, button)) return true;
            // outside the panel: modifier + click adds the hovered inventory / recipe viewer item
            if ((button == 0 || button == 1) && isAddModifierDown()) {
                ItemStack s = Compat.get()
                    .hoveredStack(gui, mx, my);
                if (s != null) {
                    addItem(s, 0);
                    return true;
                }
            }
            if (searchField != null) searchField.setFocused(false);
            return false;
        }

        // clicking the panel while holding an item adds it (the item is not used up)
        ItemStack held = mc().thePlayer.inventory.getItemStack();
        if (held != null && h.type != HitType.MINI) {
            addItem(held, held.stackSize > 1 ? held.stackSize : 0);
            return true;
        }

        switch (h.type) {
            case MINI:
            case HEADER:
            case TITLE:
                if (button == 0) startDrag(gui, mx, my, h.type == HitType.MINI, h.type == HitType.TITLE);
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
                newListMenu(mx, my);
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
                store.mode = TodoStore.Mode.values()[(store.mode.ordinal() + 1) % TodoStore.Mode.values().length];
                if (store.mode == TodoStore.Mode.FREE) {
                    store.freeX = px;
                    store.freeY = py;
                }
                store.saveUi();
                break;
            case BTN_HUD:
                TodoConfig.setHudEnabled(!TodoConfig.hudEnabled);
                break;
            case BTN_MIN:
                commitEdit();
                closeSearch();
                stopSelecting();
                store.minimized = true;
                store.saveUi();
                break;
            case ROW_CHECK: {
                TodoEntry e = store.entries.get(h.index);
                if (!allowed(Rules.canTick(e))) break;
                e.manualDone = !e.manualDone;
                store.save();
                break;
            }
            case ROW_ICON: {
                ItemStack s = store.entries.get(h.index).item;
                if (s != null && button == 0 && GuiScreen.isCtrlKeyDown()) {
                    addIngredients(h.index);
                } else if (s != null && hasRecipeViewer() && (button == 0 || button == 1)) {
                    Compat.get()
                        .showRecipes(s, button == 1);
                }
                break;
            }
            case ROW_TEXT:
                if (button == 0) startEdit(h.index, false);
                else if (button == 1) rowMenu(h.index, mx, my);
                break;
            case ROW_COUNT:
                if (button == 0) startEdit(h.index, true);
                else if (button == 1) {
                    // right-click: set the goal to the amount you have now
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
                store.entries.add(TodoEntry.text(""));
                layout(gui);
                startEdit(store.entries.size() - 1, false);
                break;
            case BTN_ADD_ITEM:
                if (!footerEnabled(HitType.BTN_ADD_ITEM)) break;
                stopSelecting();
                openSearch();
                break;
            case BTN_SEARCH_CLOSE:
                closeSearch();
                break;
            case SEARCH_FIELD:
                if (searchField != null) {
                    if (button == 1) {
                        searchField.setText("");
                        queryChangedAt = 0;
                    }
                    searchField.setFocused(true);
                    searchField.mouseClicked(mx, my, 0);
                }
                break;
            case SEARCH_RESULT:
                addItem(results.get(h.index), 0);
                if (!GuiScreen.isShiftKeyDown()) closeSearch(); // Shift: keep adding
                break;
            default:
                break;
        }
        return true; // clicks on the panel never reach the screen (prevents dropping items by accident)
    }

    private void startDrag(GuiContainer gui, int mx, int my, boolean fromMini, boolean fromTitle) {
        dragging = true;
        dragMoved = false;
        dragFromMini = fromMini;
        dragFromTitle = fromTitle;
        dragStartX = mx;
        dragStartY = my;
        dragOffX = mx - px;
        dragOffY = my - py;
        dragPolled = false;
        dragFracX = dragFracY = 0f;
        dragLastRawX = rawMouseX(gui);
        dragLastRawY = rawMouseY(gui);
        dragGrabX = dragLastRawX - px;
        dragGrabY = dragLastRawY - py;
    }

    /** A left click on the HUD's ghost frame (outside the panel) starts dragging the HUD */
    private boolean hudPress(GuiContainer gui, int mx, int my, int button) {
        int[] b = TodoHud.ghostBox;
        if (button != 0 || !TodoConfig.hudEnabled || b == null || !inside(mx, my, b[0], b[1], b[2], b[3])) return false;
        if (mc().thePlayer.inventory.getItemStack() != null) return false; // a held item goes to the slot below
        hudDragging = true;
        hudDragMoved = false;
        hudStartX = rawMouseX(gui);
        hudStartY = rawMouseY(gui);
        hudGrabX = hudStartX - b[0];
        hudGrabY = hudStartY - b[1];
        hudDragW = b[2];
        hudDragH = b[3];
        return true;
    }

    private void endHudDrag() {
        hudDragging = false;
        if (hudDragMoved) TodoConfig.saveHudPosition();
    }

    /** Follows the real cursor every frame while the HUD is dragged */
    private void pollHudDrag(GuiContainer gui) {
        if (!hudDragging) return;
        if (!Mouse.isButtonDown(0)) {
            endHudDrag();
            return;
        }
        float rx = rawMouseX(gui), ry = rawMouseY(gui);
        if (!hudDragMoved && Math.abs(rx - hudStartX) + Math.abs(ry - hudStartY) <= 2f) return;
        hudDragMoved = true;
        TodoHud.setFreePosition(rx - hudGrabX, ry - hudGrabY, hudDragW, hudDragH, gui.width, gui.height);
    }

    /** True while the HUD's ghost frame is being dragged */
    public boolean isDraggingHud() {
        return hudDragging;
    }

    public void mouseUp(GuiContainer gui, int mx, int my, int button) {
        if (hudDragging) {
            pollHudDrag(gui);
            if (hudDragging) endHudDrag();
            return;
        }
        if (!dragging) return;
        dragging = false;
        boolean titleClick = dragFromTitle && !dragMoved;
        if (dragFracX >= 0.5f) store.freeX++;
        if (dragFracY >= 0.5f) store.freeY++;
        dragFracX = dragFracY = 0f;
        if (dragMoved) {
            store.saveUi();
        } else if (dragFromMini && store.minimized) {
            store.minimized = false;
            store.saveUi();
        }
        // a click on the title (no drag): list switcher
        if (titleClick && prompt == null) listMenu(mx, my);
    }

    /**
     * @param dir +1 = wheel up, -1 = wheel down
     * @return true if used
     */
    public boolean mouseScrolled(GuiContainer gui, int mx, int my, int dir) {
        if (!active(gui)) return false;
        prepare(gui);
        if (menu != null) {
            menu.scroll = clamp(menu.scroll - dir, 0, Math.max(0, menu.items.size() - menu.visible));
            return true;
        }
        if (!insidePanel(mx, my) || store.minimized) return false;
        if (prompt != null) return true;
        if (searchOpen) {
            int cols = searchCols();
            int totalRows = (results.size() + cols - 1) / cols;
            resultScroll = clamp(resultScroll - dir, 0, Math.max(0, totalRows - SEARCH_ROWS));
            return true;
        }
        Hit h = hitTest(mx, my);
        if (h.type == HitType.ROW_COUNT && !selecting) {
            TodoEntry e = store.entries.get(h.index);
            if (!allowed(Rules.canEdit(e))) return true;
            int mult = GuiScreen.isCtrlKeyDown() ? 64 : (GuiScreen.isShiftKeyDown() ? 16 : 1);
            e.target = clamp(e.target + dir * mult, 0, 999_999_999);
            store.save();
            return true;
        }
        if (GuiScreen.isShiftKeyDown() && h.index >= 0 && !selecting) {
            moveEntry(h.index, -dir); // Shift + wheel: reorder
            return true;
        }
        scroll = clamp(scroll - dir, 0, Math.max(0, store.entries.size() - rowsVisible));
        return true;
    }

    public void mouseDragged(GuiContainer gui, int mx, int my, int button) {
        if (!dragging) return;
        if (!dragMoved && Math.abs(mx - dragStartX) + Math.abs(my - dragStartY) > 2) dragMoved = true;
        // once the real cursor is tracked, pollDrag owns the position (two writers would jitter)
        if (dragMoved && !dragPolled) {
            store.mode = TodoStore.Mode.FREE;
            store.freeX = Math.max(0, mx - dragOffX);
            store.freeY = Math.max(0, my - dragOffY);
        }
    }

    private float rawMouseX(GuiContainer gui) {
        return Mouse.getX() * gui.width / (float) mc().displayWidth;
    }

    private float rawMouseY(GuiContainer gui) {
        return gui.height - Mouse.getY() * gui.height / (float) mc().displayHeight;
    }

    /** Moves the panel to the real cursor position every frame (sub-pixel), without waiting for mouse events */
    private void pollDrag(GuiContainer gui) {
        if (!dragging) return;
        if (!Mouse.isButtonDown(0)) {
            // the release happened somewhere we did not see it (no title click menu here)
            dragFromTitle = false;
            mouseUp(gui, 0, 0, 0);
            return;
        }
        float rx = rawMouseX(gui), ry = rawMouseY(gui);
        if (rx == dragLastRawX && ry == dragLastRawY) return;
        dragLastRawX = rx;
        dragLastRawY = ry;
        float nx = rx - dragGrabX, ny = ry - dragGrabY;
        if (!dragMoved && Math.abs(nx - px) + Math.abs(ny - py) <= 2f) return;
        dragMoved = true;
        dragPolled = true;
        store.mode = TodoStore.Mode.FREE;
        nx = Math.max(0f, Math.min(nx, Math.max(0, gui.width - pw)));
        ny = Math.max(0f, Math.min(ny, Math.max(0, gui.height - ph)));
        store.freeX = (int) Math.floor(nx);
        store.freeY = (int) Math.floor(ny);
        dragFracX = nx - store.freeX;
        dragFracY = ny - store.freeY;
    }

    // =====================================================================
    // lifecycle
    // =====================================================================

    public void tick(GuiContainer gui) {
        ContainerMemory.tick(gui);
        if (!active(gui)) return;
        store.ensureLoaded();
        if (++tickCounter % 5 == 0) recount();
        if (field != null) field.updateCursorCounter();
        if (searchField != null) searchField.updateCursorCounter();
        if (prompt != null && prompt.field != null) prompt.field.updateCursorCounter();
    }

    /** A container screen was opened (or resized) */
    public void onGuiOpened(GuiContainer gui) {
        onGuiClosed();
        ContainerMemory.opened(gui);
        if (active(gui)) {
            store.ensureLoaded();
            recount();
        }
    }

    /** Leaving the screen: save the edit in progress */
    public void onGuiClosed() {
        ContainerMemory.closed();
        commitEdit();
        closeSearch();
        closePrompt();
        menu = null;
        stopSelecting();
        dragging = false;
        dragFracX = dragFracY = 0f;
        if (hudDragging) endHudDrag();
    }

    // =====================================================================
    // queries (called by the frontends)
    // =====================================================================

    public boolean isOverPanel(GuiContainer gui, int mx, int my) {
        if (!active(gui)) return false;
        prepare(gui);
        return insidePanel(mx, my);
    }

    /** The item shown under the mouse on the panel, or null */
    public ItemStack stackUnderMouse(GuiContainer gui, int mx, int my) {
        if (!active(gui)) return null;
        prepare(gui);
        Hit h = hitTest(mx, my);
        switch (h.type) {
            case ROW_ICON:
            case ROW_TEXT:
            case ROW_COUNT: {
                ItemStack s = store.entries.get(h.index).item;
                return s == null ? null : s.copy();
            }
            case SEARCH_RESULT:
                return results.get(h.index)
                    .copy();
            default:
                return null;
        }
    }

    /** An item was dropped on the screen (e.g. dragged from a recipe viewer) */
    public boolean dropStack(GuiContainer gui, int mx, int my, ItemStack stack) {
        if (!active(gui) || stack == null) return false;
        prepare(gui);
        if (!insidePanel(mx, my)) return false;
        addItem(stack, 0);
        return true;
    }

    /** True if the rectangle overlaps the panel (or an open menu) */
    public boolean overlaps(GuiContainer gui, int x, int y, int w, int h) {
        if (!active(gui)) return false;
        prepare(gui);
        if (menu != null && x < menu.x + menu.w && x + w > menu.x && y < menu.y + menu.h && y + h > menu.y) return true;
        return x < px + pw && x + w > px && y < py + ph && y + h > py;
    }

    /** Tooltip for panel controls (when no item is under the mouse) */
    public List<String> panelTooltip(GuiContainer gui, int mx, int my) {
        List<String> tip = new ArrayList<>();
        if (!active(gui)) return tip;
        prepare(gui);
        if (menu != null) return tip;
        Hit h = hitTest(mx, my);
        switch (h.type) {
            case MINI:
                tip.add(tr("inventorytodo.tip.mini"));
                tip.add(EnumChatFormatting.GRAY + tr("inventorytodo.tip.mini.remaining", remainingCount()));
                break;
            case BTN_MIN:
                tip.add(tr("inventorytodo.tip.minimize"));
                break;
            case BTN_HUD:
                tip.add(
                    tr(
                        "inventorytodo.tip.hud",
                        tr(TodoConfig.hudEnabled ? "inventorytodo.state.on" : "inventorytodo.state.off")));
                tip.add(EnumChatFormatting.GRAY + tr("inventorytodo.tip.hud.desc"));
                tip.add(EnumChatFormatting.GRAY + tr("inventorytodo.help.hud_drag"));
                break;
            case BTN_MODE:
                tip.add(
                    tr(
                        "inventorytodo.tip.mode",
                        tr(
                            "inventorytodo.mode." + store.mode.name()
                                .toLowerCase(Locale.ROOT))));
                tip.add(EnumChatFormatting.GRAY + tr("inventorytodo.tip.mode.desc"));
                break;
            case BTN_HELP:
                tip.add(tr("inventorytodo.help.title"));
                addHelp(tip, "inventorytodo.help.edit");
                addHelp(tip, "inventorytodo.help.modifier", modifierName());
                addHelp(tip, "inventorytodo.help.hold");
                if (hasRecipeViewer()) addHelp(tip, "inventorytodo.help.drop");
                addHelp(tip, "inventorytodo.help.wheel");
                addHelp(tip, "inventorytodo.help.auto");
                if (hasRecipeViewer()) addHelp(tip, "inventorytodo.help.recipe");
                addHelp(tip, "inventorytodo.help.ingredients");
                addHelp(tip, "inventorytodo.help.hud");
                addHelp(tip, "inventorytodo.help.hud_drag");
                addHelp(tip, "inventorytodo.help.reorder");
                addHelp(tip, "inventorytodo.help.move");
                break;
            case HEADER:
                tip.add(EnumChatFormatting.GRAY + tr("inventorytodo.tip.drag"));
                break;
            case TITLE:
                tip.add(tr("inventorytodo.share.tip.title"));
                tip.add(EnumChatFormatting.GRAY + tr("inventorytodo.tip.drag"));
                break;
            case TAB: {
                int t = h.index;
                tip.add(share().tabName(t));
                tip.add(
                    EnumChatFormatting.GRAY + tr(
                        t == ShareClient.TAB_MINE ? "inventorytodo.tab.tip.mine"
                            : t == ShareClient.TAB_SHARED ? "inventorytodo.tab.tip.shared"
                                : "inventorytodo.tab.tip.server"));
                if (t != ShareClient.TAB_MINE) tip.add(
                    EnumChatFormatting.DARK_GRAY
                        + tr(t == viewTab() ? "inventorytodo.tab.tip.pick" : "inventorytodo.tab.tip.click"));
                break;
            }
            case EMPTY_NEW:
                tip.add(tr("inventorytodo.tab.tip.new"));
                break;
            case MEMBERS: {
                ShareClient.SharedList l = share().active();
                if (l == null) break;
                tip.add((l.managed ? share().tabName(ShareClient.TAB_SERVER) + ": " : "") + l.name);
                for (ShareClient.Member m : l.members) tip.add(
                    (m.online ? "§a● §f" : "§8○ §7") + m.name
                        + (m.owner ? " §e" + tr("inventorytodo.share.tip.owner") : ""));
                tip.add(
                    EnumChatFormatting.DARK_GRAY + tr(
                        Rules.membersTip(
                            l.managed,
                            share().isOp(),
                            l.isOwner(
                                Core.mc()
                                    .playerName()),
                            share().viewer(l))));
                break;
            }
            case ROW_CHECK:
                tip.add(tr(selecting ? "inventorytodo.share.tip.select_row" : "inventorytodo.tip.check"));
                break;
            case ROW_DEL:
                if (selecting) break;
                if (h.index >= 0 && h.index < store.entries.size() && Rules.locked(store.entries.get(h.index))) {
                    TodoEntry le = store.entries.get(h.index);
                    tip.add(tr("inventorytodo.op.tip.locked"));
                    if (!Rules.canDelete(le)) tip.add(EnumChatFormatting.GRAY + tr("inventorytodo.op.tip.no_delete"));
                    if (!Rules.canEdit(le)) tip.add(EnumChatFormatting.GRAY + tr("inventorytodo.op.tip.no_edit"));
                } else
                    if (h.index >= 0 && h.index < store.entries.size() && Rules.canDelete(store.entries.get(h.index)))
                        tip.add(tr("inventorytodo.tip.delete"));
                break;
            case ROW_TEXT:
                if (selecting) tip.add(EnumChatFormatting.GRAY + tr("inventorytodo.share.tip.select_row"));
                break;
            case BTN_ADD_TEXT:
                tip.add(tr("inventorytodo.tip.addtext"));
                break;
            case BTN_ADD_ITEM:
                tip.add(tr("inventorytodo.tip.additem"));
                tip.add(EnumChatFormatting.GRAY + tr("inventorytodo.tip.additem.desc", modifierName()));
                if (hasRecipeViewer()) tip.add(EnumChatFormatting.GRAY + tr("inventorytodo.tip.additem.drop"));
                break;
            case BTN_SHARE:
                tip.add(tr("inventorytodo.share.tip.share"));
                tip.add(EnumChatFormatting.GRAY + tr("inventorytodo.share.tip.share.desc"));
                break;
            case SEL_ALL:
                tip.add(tr("inventorytodo.share.tip.sel_all"));
                break;
            case SEL_SEND: {
                int n = selectedRows().size();
                tip.add(tr("inventorytodo.share.tip.send"));
                if (n > ChatShare.MAX_ROWS)
                    tip.add(EnumChatFormatting.RED + tr("inventorytodo.share.send.max", ChatShare.MAX_ROWS));
                else tip.add(EnumChatFormatting.GRAY + tr("inventorytodo.share.tip.send.desc"));
                break;
            }
            case SEL_COPY:
                tip.add(tr("inventorytodo.share.tip.copy"));
                tip.add(EnumChatFormatting.GRAY + tr("inventorytodo.share.tip.copy.desc"));
                break;
            case SEL_SHARED: {
                tip.add(tr("inventorytodo.share.tip.to_shared"));
                String why = share().unavailableReason();
                if (why != null) tip.add(EnumChatFormatting.RED + why);
                break;
            }
            case SEL_CANCEL:
                tip.add(EnumChatFormatting.GRAY + tr("inventorytodo.share.tip.cancel"));
                break;
            case SEARCH_FIELD:
                tip.add(EnumChatFormatting.GRAY + tr("inventorytodo.tip.search"));
                break;
            default:
                break;
        }
        return tip;
    }

    private static void addHelp(List<String> tip, String key, Object... args) {
        tip.add(EnumChatFormatting.GRAY + "- " + tr(key, args));
    }

    /** Extra lines appended to the tooltip of an item shown on the panel */
    public List<String> itemTooltipExtras(GuiContainer gui, int mx, int my) {
        List<String> tip = new ArrayList<>();
        if (!active(gui)) return tip;
        prepare(gui);
        if (!insidePanel(mx, my) || menu != null) return tip;
        Hit h = hitTest(mx, my);
        if (!searchOpen && h.index >= 0 && h.index < store.entries.size()) {
            TodoEntry e = store.entries.get(h.index);
            if (e.item != null) {
                if (selecting) {
                    tip.add(EnumChatFormatting.GRAY + tr("inventorytodo.share.tip.select_row"));
                    return tip;
                }
                if (store.sharedId() != null) tip.add(EnumChatFormatting.AQUA + share().breakdown(e));
                else tip.add(
                    EnumChatFormatting.AQUA
                        + tr("inventorytodo.tip.progress", e.have, e.target > 0 ? String.valueOf(e.target) : "-"));
                if (hasRecipeViewer()) tip.add(EnumChatFormatting.DARK_GRAY + tr("inventorytodo.tip.row.icon"));
                tip.add(EnumChatFormatting.DARK_GRAY + tr("inventorytodo.tip.row.ingredients"));
                tip.add(EnumChatFormatting.DARK_GRAY + tr("inventorytodo.tip.row.count"));
            }
        } else if (searchOpen && h.type == HitType.SEARCH_RESULT) {
            tip.add(EnumChatFormatting.DARK_GRAY + tr("inventorytodo.tip.result"));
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

    public void render(GuiContainer gui, int mx, int my) {
        if (!active(gui)) return;
        pollDrag(gui);
        pollHudDrag(gui);
        prepare(gui);
        updateSearchIfNeeded();
        // the HUD's ghost frame, below the panel
        try {
            int[] b = TodoHud.ghostBox;
            boolean hot = hudDragging || (b != null && !dragging
                && menu == null
                && !insidePanel(mx, my)
                && inside(mx, my, b[0], b[1], b[2], b[3]));
            TodoHud.renderGhost(gui.width, gui.height, hot);
        } catch (Throwable t) {
            InventoryTodo.LOG.error("Error while drawing the HUD frame", t);
        }

        GL11.glPushMatrix();
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        try {
            if (dragging) GL11.glTranslatef(dragFracX, dragFracY, 0f);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_ALPHA_TEST); // faint fills (row separators) would be dropped
            // hover effects are off while a menu is open
            int hx = menu != null ? -1000 : mx, hy = menu != null ? -1000 : my;
            if (store.minimized) drawMini(hx, hy);
            else drawPanel(hx, hy);
            if (menu != null) drawMenu(menu, mx, my);
        } catch (Throwable t) {
            InventoryTodo.LOG.error("Error while drawing the panel", t);
        } finally {
            GL11.glPopAttrib();
            GL11.glPopMatrix();
            GL11.glColor4f(1f, 1f, 1f, 1f);
        }
    }

    private void drawMini(int mx, int my) {
        boolean hover = inside(mx, my, px, py, pw, ph);
        Gui.drawRect(px, py, px + MINI, py + MINI, C_BORDER);
        Gui.drawRect(px + 1, py + 1, px + MINI - 1, py + MINI - 1, hover ? C_BTN_HOVER : C_HEADER);
        drawItem(px + 2, py + 2, new ItemStack(Items.writable_book));
        int rem = remainingCount();
        if (rem > 0) {
            String s = String.valueOf(rem);
            GL11.glTranslatef(0, 0, 300);
            font().drawStringWithShadow(s, px + MINI - 1 - textW(s), py + MINI - 9, 0xFFFF55);
            GL11.glTranslatef(0, 0, -300);
        }
    }

    private void drawPanel(int mx, int my) {
        FontRenderer fr = font();
        // frame and background
        Gui.drawRect(px - 1, py - 1, px + pw + 1, py + ph + 1, C_BORDER);
        Gui.drawRect(px, py, px + pw, py + ph, C_BG);
        Gui.drawRect(px, py, px + pw, py + HEADER_H, C_HEADER);

        // header
        fr.drawStringWithShadow(fr.trimStringToWidth(titleFit(pw - 52), pw - 52), px + 3, py + 2, C_TEXT);
        drawButton(btnHudX(), py + 1, 10, 10, tr("inventorytodo.btn.hud.short"), mx, my);
        if (TodoConfig.hudEnabled) Gui.drawRect(btnHudX() + 1, py + 10, btnHudX() + 9, py + 11, 0xFF55FF55);
        drawButton(btnHelpX(), py + 1, 10, 10, "?", mx, my);
        drawButton(
            btnModeX(),
            py + 1,
            10,
            10,
            tr(
                "inventorytodo.mode." + store.mode.name()
                    .toLowerCase(Locale.ROOT) + ".short"),
            mx,
            my);
        drawButton(btnMinX(), py + 1, 10, 10, "_", mx, my);

        if (tabsLine()) drawTabs(mx, my);
        if (membersLine()) drawMembers(mx, my);
        if (prompt != null) drawPrompt();
        else if (searchOpen) drawSearch(mx, my);
        else if (noRowsView()) drawNoRows(mx, my);
        else drawRows(mx, my);

        // footer
        int fy = footerY();
        Gui.drawRect(px, fy, px + pw, fy + 1, 0x60FFFFFF);
        for (Btn b : footerButtons()) drawButton(b.x, b.y, b.w, 12, b.label, mx, my, b.enabled);
        String info;
        int infoCol = C_TEXT_HINT;
        if (prompt != null) {
            info = "";
        } else if (searchOpen) {
            info = results.isEmpty() ? "" : tr("inventorytodo.search.count", results.size());
        } else if (noRowsView()) {
            info = ""; // the store still holds another tab's rows here
        } else if (selecting) {
            int n = selectedRows().size();
            info = n + " / " + store.entries.size();
            if (n > ChatShare.MAX_ROWS) infoCol = 0xFF7777;
        } else {
            info = store.entries.size() > rowsVisible
                ? (scroll + 1) + "-" + Math.min(store.entries.size(), scroll + rowsVisible) + "/" + store.entries.size()
                : "";
        }
        String msg = status != null && System.currentTimeMillis() < statusUntil ? status : null;
        if (msg == null && selecting && prompt == null && selectedRows().size() > ChatShare.MAX_ROWS)
            msg = tr("inventorytodo.share.sel.max_hint", ChatShare.MAX_ROWS);
        if (msg != null && !searchOpen && prompt == null) {
            // drawn just above the footer so the buttons do not cut it off (wrapped, up to 3 lines)
            List<String> lines = wrap(msg, Math.max(20, pw - 6));
            if (lines.size() > 3) lines = lines.subList(0, 3);
            int top = fy - 2 - lines.size() * 10;
            Gui.drawRect(px, top, px + pw, fy, 0xF0303050);
            for (int i = 0; i < lines.size(); i++)
                fr.drawStringWithShadow(lines.get(i), px + 3, top + 2 + i * 10, 0xFFFF80);
        }
        if (!info.isEmpty() && px + pw - 3 - textW(info) >= footerInfoX()) {
            fr.drawString(info, px + pw - 3 - textW(info), fy + 3, infoCol);
        }
    }

    private void drawTabs(int mx, int my) {
        FontRenderer fr = font();
        int y = py + HEADER_H;
        int shown = viewTab();
        Gui.drawRect(px, y + TABS_H - 1, px + pw, y + TABS_H, 0x60FFFFFF);
        for (int[] t : tabRects()) {
            boolean on = t[0] == shown;
            boolean hover = inside(mx, my, t[1], y + 1, t[2], TABS_H - 1) && menu == null;
            int x = t[1], w = t[2];
            if (on) {
                Gui.drawRect(x - 1, y + 1, x + w + 1, y + TABS_H, 0x60FFFFFF);
                Gui.drawRect(x, y + 2, x + w, y + TABS_H, C_BG);
                Gui.drawRect(x, y + 2, x + w, y + TABS_H, hover ? 0x30FFFFFF : 0x18FFFFFF);
            } else Gui.drawRect(x, y + 2, x + w, y + TABS_H - 1, hover ? C_BTN_HOVER : C_BTN);
            boolean mark = unseenMark(t[0]);
            String label = tabLabel(t[0]);
            String fit = fr.trimStringToWidth(label, w - 2 - (mark ? 5 : 0));
            if (fit.length() < label.length() && label.endsWith("\u25be"))
                fit = fr.trimStringToWidth(label, Math.max(0, w - 2 - (mark ? 5 : 0) - textW("\u25be"))) + "\u25be";
            int tw = textW(fit) + (mark ? 5 : 0);
            int tx = x + (w - tw) / 2;
            if (on) fr.drawStringWithShadow(fit, tx, y + 3, 0xFFFF55);
            else fr.drawString(fit, tx, y + 3, 0xD0D0E0);
            if (mark) fr.drawStringWithShadow("!", tx + tw - 3, y + 3, 0xFF5555);
        }
    }

    /** Empty Shared tab ("+ New shared list", invites) or no tab at all */
    private void drawNoRows(int mx, int my) {
        FontRenderer fr = font();
        if (viewTab() < 0) {
            fr.drawString(fr.trimStringToWidth(tr("inventorytodo.tab.none"), pw - 8), px + 4, listTop + 5, C_TEXT_HINT);
            return;
        }
        int y = listTop + 2;
        fr.drawString(fr.trimStringToWidth(tr("inventorytodo.tab.shared.empty"), pw - 8), px + 4, y + 2, C_TEXT_HINT);
        y += 12;
        String why = share().unavailableReason();
        if (inside(mx, my, px, y, pw, 12) && menu == null) Gui.drawRect(px, y, px + pw, y + 12, C_ROW_HOVER);
        fr.drawStringWithShadow(
            fr.trimStringToWidth(why == null ? tr("inventorytodo.share.menu.new") : why, pw - 8),
            px + 4,
            y + 2,
            0x55FFFF);
        y += 12;
        for (ShareClient.Invite inv : share().invites()) {
            if (inside(mx, my, px, y, pw, 12) && menu == null) Gui.drawRect(px, y, px + pw, y + 12, C_ROW_HOVER);
            fr.drawStringWithShadow(
                fr.trimStringToWidth("§a" + tr("inventorytodo.share.menu.invite_from", inv.name, inv.from), pw - 8),
                px + 4,
                y + 2,
                C_TEXT);
            y += 12;
        }
    }

    private void drawMembers(int mx, int my) {
        ShareClient.SharedList l = share().active();
        if (l == null) return;
        FontRenderer fr = font();
        int y = py + HEADER_H + (tabsLine() ? TABS_H : 0);
        if (inside(mx, my, px, y, pw, MEMBERS_H)) Gui.drawRect(px, y, px + pw, y + MEMBERS_H, C_ROW_HOVER);
        Gui.drawRect(px, y + MEMBERS_H - 1, px + pw, y + MEMBERS_H, 0x30FFFFFF);
        String text = membersText(l);
        String shown = fr.trimStringToWidth(text, pw - 6);
        if (shown.length() < text.length())
            shown = fr.trimStringToWidth(text, Math.max(0, pw - 6 - textW("..."))) + "§7...";
        fr.drawString(shown, px + 3, y + 1, C_TEXT_HINT);
    }

    private void drawPrompt() {
        FontRenderer fr = font();
        int y = listTop + 4;
        for (String line : wrap(prompt.text, pw - 8)) {
            fr.drawStringWithShadow(line, px + 4, y, C_TEXT);
            y += 10;
        }
        if (prompt.field != null) {
            prompt.fx = px + 4;
            prompt.fy = y + 1;
            prompt.fw = pw - 8;
            prompt.field.xPosition = prompt.fx;
            prompt.field.yPosition = prompt.fy;
            prompt.field.drawTextBox();
            if (prompt.field.getText()
                .isEmpty())
                fr.drawString(
                    fr.trimStringToWidth(tr("inventorytodo.share.prompt.name_hint"), prompt.fw - 8),
                    prompt.fx + 4,
                    prompt.fy + 2,
                    C_TEXT_HINT);
        }
    }

    private void drawRows(int mx, int my) {
        FontRenderer fr = font();
        if (store.entries.isEmpty()) {
            fr.drawString(fr.trimStringToWidth(tr("inventorytodo.empty"), pw - 8), px + 4, listTop + 5, C_TEXT_HINT);
            return;
        }
        long now = System.currentTimeMillis();
        // pass 1: backgrounds, check boxes, icons
        for (int r = 0; r < rowsVisible; r++) {
            int i = scroll + r;
            if (i >= store.entries.size()) break;
            TodoEntry e = store.entries.get(i);
            int ry = listTop + r * ROW_H;
            if (i == flashIndex && now < flashUntil && (now / 150) % 2 == 0) {
                Gui.drawRect(px, ry, px + pw, ry + ROW_H, 0x5055FF55);
            } else if (inside(mx, my, px, ry, pw, ROW_H)) {
                Gui.drawRect(px, ry, px + pw, ry + ROW_H, C_ROW_HOVER);
            }
            if (r > 0) Gui.drawRect(px + 2, ry, px + pw - 2, ry + 1, 0x18FFFFFF);
            int cx = px + 4, cy = ry + 5;
            if (selecting) {
                boolean sel = selected.contains(e);
                Gui.drawRect(cx - 1, cy - 1, cx + 9, cy + 9, 0xFFE0E0F0);
                Gui.drawRect(cx, cy, cx + 8, cy + 8, sel ? C_SELECT : 0xFF202028);
                if (sel) {
                    // tick mark
                    Gui.drawRect(cx + 1, cy + 4, cx + 3, cy + 6, 0xFFFFFFFF);
                    Gui.drawRect(cx + 3, cy + 5, cx + 4, cy + 7, 0xFFFFFFFF);
                    Gui.drawRect(cx + 4, cy + 2, cx + 5, cy + 6, 0xFFFFFFFF);
                    Gui.drawRect(cx + 5, cy + 1, cx + 7, cy + 3, 0xFFFFFFFF);
                }
            } else {
                Gui.drawRect(cx, cy, cx + 8, cy + 8, 0xFFA0A0B0);
                Gui.drawRect(cx + 1, cy + 1, cx + 7, cy + 7, e.isDone() ? 0xFF3CB043 : 0xFF202028);
            }
            if (e.item != null) drawItem(px + 15, ry + 1, e.item);
        }
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        // pass 2: text
        for (int r = 0; r < rowsVisible; r++) {
            int i = scroll + r;
            if (i >= store.entries.size()) break;
            TodoEntry e = store.entries.get(i);
            int ry = listTop + r * ROW_H;
            boolean doneRow = e.isDone();

            int tx = px + (e.item != null ? 34 : 15);
            int right = px + pw - 12;
            if (!selecting && Rules.locked(e) && Rules.canDelete(e)) {
                // editing is locked, deleting is not: lock left of the "x"
                drawLock(px + pw - 20, ry + 5);
                right -= 9;
            }
            if (e.item != null) {
                String ct = counterText(e);
                int cw = textW(ct);
                int col = e.target > 0 && e.have >= e.target ? 0x55FF55 : (e.have > 0 ? 0xFFFF55 : 0xFF7777);
                if (!(field != null && editTarget && editIndex == i)) {
                    fr.drawStringWithShadow(ct, right - cw - 2, ry + 5, col);
                }
                right = right - cw - 6;
            }
            if (field != null && editIndex == i) {
                if (editTarget) {
                    field.xPosition = px + pw - 12 - 46;
                } else {
                    field.xPosition = tx - 2;
                }
                field.yPosition = ry + 3;
                continue; // the text field is drawn last
            }
            String text = e.displayText();
            String shown = fr.trimStringToWidth(text, Math.max(0, right - tx));
            if (shown.length() < text.length()) {
                shown = fr.trimStringToWidth(text, Math.max(0, right - tx - textW("..."))) + "...";
            }
            if (doneRow) {
                fr.drawString(EnumChatFormatting.STRIKETHROUGH + shown, tx, ry + 5, C_TEXT_DONE);
            } else {
                fr.drawStringWithShadow(shown, tx, ry + 5, C_TEXT);
            }
            if (selecting) continue;
            boolean delHover = inside(mx, my, px + pw - 11, ry, 10, ROW_H);
            if (Rules.locked(e) && !Rules.canDelete(e)) drawLock(px + pw - 9, ry + 5);
            else if (Rules.canDelete(e)) fr.drawString("x", px + pw - 8, ry + 5, delHover ? 0xFF5555 : 0x707080);
        }
        if (field != null && editIndex >= scroll && editIndex < scroll + rowsVisible) {
            field.drawTextBox();
        }
    }

    /** Small padlock (7 x 8) for OP rows the server settings protect */
    private static void drawLock(int x, int y) {
        int c = 0xFFC8A040;
        Gui.drawRect(x + 1, y, x + 6, y + 1, c);
        Gui.drawRect(x + 1, y, x + 2, y + 4, c);
        Gui.drawRect(x + 5, y, x + 6, y + 4, c);
        Gui.drawRect(x, y + 3, x + 7, y + 8, c);
        Gui.drawRect(x + 3, y + 5, x + 4, y + 7, 0xFF303030);
    }

    private void drawSearch(int mx, int my) {
        FontRenderer fr = font();
        if (searchField != null) {
            searchField.xPosition = px + 4;
            searchField.yPosition = listTop + 2;
            searchField.drawTextBox();
            if (searchField.getText()
                .isEmpty() && !searchField.isFocused()) {
                fr.drawString(tr("inventorytodo.search.hint"), px + 8, listTop + 4, C_TEXT_HINT);
            }
        }
        int gx = searchGridX(), gy = searchGridY(), cols = searchCols();
        if (results.isEmpty()) {
            String msg = (searchField == null || searchField.getText()
                .trim()
                .isEmpty()) ? tr("inventorytodo.search.prompt") : tr("inventorytodo.search.none");
            fr.drawString(fr.trimStringToWidth(msg, pw - 8), px + 4, gy + 5, C_TEXT_HINT);
            return;
        }
        for (int r = 0; r < SEARCH_ROWS; r++) {
            for (int c = 0; c < cols; c++) {
                int idx = (resultScroll + r) * cols + c;
                if (idx >= results.size()) break;
                int x = gx + c * 18, y = gy + r * 18;
                Gui.drawRect(x, y, x + 18, y + 18, inside(mx, my, x, y, 18, 18) ? 0x60FFFFFF : 0x20FFFFFF);
            }
        }
        for (int r = 0; r < SEARCH_ROWS; r++) {
            for (int c = 0; c < cols; c++) {
                int idx = (resultScroll + r) * cols + c;
                if (idx >= results.size()) break;
                drawItem(gx + c * 18 + 1, gy + r * 18 + 1, results.get(idx));
            }
        }
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
    }

    private void drawMenu(Menu m, int mx, int my) {
        FontRenderer fr = font();
        // above the item icons of the panel and the screen
        GL11.glTranslatef(0, 0, 400);
        Gui.drawRect(m.x - 1, m.y - 1, m.x + m.w + 1, m.y + m.h + 1, C_BORDER);
        Gui.drawRect(m.x, m.y, m.x + m.w, m.y + m.h, 0xF0181828);
        int hover = m.indexAt(mx, my);
        for (int r = 0; r < m.visible; r++) {
            int i = m.scroll + r;
            if (i >= m.items.size()) break;
            int y = m.y + 2 + r * MENU_ROW_H;
            MenuItem it = m.items.get(i);
            if (i == hover && it.enabled) Gui.drawRect(m.x + 1, y, m.x + m.w - 1, y + MENU_ROW_H, C_BTN_HOVER);
            String label = fr.getStringWidth(it.label) <= m.w - 7 ? it.label : fr.trimStringToWidth(it.label, m.w - 7);
            if (it.enabled) fr.drawStringWithShadow(label, m.x + 5, y + 2, it.color);
            else fr.drawString(label, m.x + 5, y + 2, it.color);
        }
        if (m.scroll > 0) fr.drawString("▲", m.x + m.w - 8, m.y + 2, C_TEXT_HINT);
        if (m.scroll + m.visible < m.items.size()) fr.drawString("▼", m.x + m.w - 8, m.y + m.h - 10, C_TEXT_HINT);
        GL11.glTranslatef(0, 0, -400);
    }

    private void drawButton(int x, int y, int w, int h, String label, int mx, int my) {
        drawButton(x, y, w, h, label, mx, my, true);
    }

    private void drawButton(int x, int y, int w, int h, String label, int mx, int my, boolean enabled) {
        boolean hover = enabled && inside(mx, my, x, y, w, h);
        Gui.drawRect(x, y, x + w, y + h, hover ? C_BTN_HOVER : (enabled ? C_BTN : 0xFF2A2A3A));
        if (SHARE_GLYPH.equals(label)) {
            drawSwapArrows(x + (w - 8) / 2, y + (h - 9) / 2, enabled ? 0xFFFFFFFF : 0xFF000000 | C_TEXT_OFF);
            return;
        }
        FontRenderer fr = font();
        String s = fr.trimStringToWidth(label, w - 2);
        if (s.isEmpty()) s = label; // e.g. a single CJK character would be trimmed away completely
        int tx = x + (w - fr.getStringWidth(s)) / 2 + 1, ty = y + (h - 8) / 2 + 1;
        if (enabled) fr.drawStringWithShadow(s, tx, ty, 0xFFFFFF);
        else fr.drawString(s, tx, ty, C_TEXT_OFF);
    }

    private static final String SHARE_GLYPH = "⇄";

    /** Two arrows (8 x 9) drawn with fills: the font has no good glyph for the share button */
    private static void drawSwapArrows(int x, int y, int c) {
        // right arrow on top
        Gui.drawRect(x, y + 2, x + 7, y + 3, c);
        Gui.drawRect(x + 5, y, x + 6, y + 5, c);
        Gui.drawRect(x + 6, y + 1, x + 7, y + 4, c);
        Gui.drawRect(x + 7, y + 2, x + 8, y + 3, c);
        // left arrow below
        Gui.drawRect(x + 1, y + 6, x + 8, y + 7, c);
        Gui.drawRect(x + 2, y + 4, x + 3, y + 9, c);
        Gui.drawRect(x + 1, y + 5, x + 2, y + 8, c);
        Gui.drawRect(x, y + 6, x + 1, y + 7, c);
    }

    private static void drawItem(int x, int y, ItemStack stack) {
        try {
            Compat.get()
                .drawItem(x, y, TodoEntry.renderable(stack));
        } catch (Throwable t) {
            // one broken item must not stop the whole panel
        } finally {
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
        }
    }
}
