package io.github.junjun1z.inventorytodo.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Small list of unfinished rows drawn on the in-game HUD (no screen open). While a container screen is open the
 * panel draws a "ghost" of it that can be dragged to a free position.
 */
public final class Hud {

    private static final int ROW_H = 12;
    private static int tick;

    /** Ghost frame {x, y, w, h} drawn in the last frame of a container screen, or null */
    static int[] ghostBox;

    private Hud() {}

    /** Called every client tick while no screen is open */
    public static void tick() {
        if (!Core.settings().hudEnabled) return;
        if (++tick % 10 == 0) Core.recount(null);
    }

    public static void toggle() {
        Settings s = Core.settings();
        s.hudEnabled = !s.hudEnabled;
        s.save();
        if (s.hudEnabled) Core.recount(null);
    }

    /** What the HUD shows, measured */
    private static final class Model {

        String title, moreText;
        final List<TodoEntry> rows = new ArrayList<>();
        final List<String> texts = new ArrayList<>(), counters = new ArrayList<>();
        int x, y, w, h;
    }

    /** @param ghost true = also when there is nothing to show (title only) */
    private static Model model(Gfx g, boolean ghost) {
        Settings s = Core.settings();
        Mc mc = Core.mc();
        if (!s.hudEnabled || mc == null || !mc.hasPlayer()) return null;
        TodoStore store = Core.store();
        store.ensureLoaded();
        Model m = new Model();
        List<TodoEntry> rows = new ArrayList<>();
        int done = 0;
        for (TodoEntry e : store.entries) {
            if (e.isDone()) {
                done++;
                if (s.hudHideDone) continue;
            }
            rows.add(e);
        }
        if (rows.isEmpty() && !ghost) return null;
        int more = Math.max(0, rows.size() - s.hudMaxRows);
        if (more > 0) rows = rows.subList(0, s.hudMaxRows);
        m.rows.addAll(rows);

        io.github.junjun1z.inventorytodo.share.ShareClient.SharedList shared = io.github.junjun1z.inventorytodo.share.ShareClient.INSTANCE
            .active();
        m.title = g.trim(shared != null ? shared.name : mc.tr("inventorytodo.hud.title"), 130) + " §7" + done + "/" + store.entries.size();
        int w = g.textWidth(m.title);
        for (TodoEntry e : rows) {
            String t = g.trim(e.displayText(), 130);
            String c = e.item == null ? "" : (e.target > 0 ? e.have + "/" + e.target : String.valueOf(e.have));
            m.texts.add(t);
            m.counters.add(c);
            w = Math.max(w, (e.item != null ? 12 : 0) + g.textWidth(t) + (c.isEmpty() ? 0 : 6 + g.textWidth(c)));
        }
        m.moreText = more > 0 ? mc.tr("inventorytodo.hud.more", more) : null;
        if (m.moreText != null) w = Math.max(w, g.textWidth(m.moreText));
        m.w = w + 8;
        m.h = 14 + rows.size() * ROW_H + (m.moreText != null ? 10 : 0) + 2;
        place(m, s, mc.screenWidth(), mc.screenHeight());
        return m;
    }

    private static void place(Model m, Settings s, int sw, int sh) {
        int w = m.w, h = m.h;
        switch (s.hudPos) {
            case TOP_LEFT:
                m.x = 4;
                m.y = 4;
                break;
            case BOTTOM_LEFT:
                m.x = 4;
                m.y = sh - h - 4;
                break;
            case BOTTOM_RIGHT:
                m.x = sw - w - 4;
                m.y = sh - h - 4;
                break;
            case TOP_RIGHT:
                m.x = sw - w - 4;
                m.y = 4;
                break;
            case FREE:
                m.x = Math.round(s.hudFreeX * Math.max(0, sw - w));
                m.y = Math.round(s.hudFreeY * Math.max(0, sh - h));
                break;
            case RIGHT_CENTER:
            default:
                // right side, below where minimaps usually are
                m.x = sw - w - 4;
                m.y = Math.max(4, Math.min(sh / 2 - h / 2, sh - h - 40));
                break;
        }
        m.x = Math.max(0, Math.min(m.x, sw - w));
        m.y = Math.max(0, Math.min(m.y, sh - h));
    }

    /** Stores a dragged top-left corner as the FREE position (clamped on screen) */
    static void setFreePosition(double x, double y, int w, int h) {
        Settings s = Core.settings();
        Mc mc = Core.mc();
        int fw = Math.max(0, mc.screenWidth() - w), fh = Math.max(0, mc.screenHeight() - h);
        s.hudPos = Settings.HudPos.FREE;
        s.hudFreeX = fw == 0 ? 0f : (float) Math.max(0, Math.min(1, x / fw));
        s.hudFreeY = fh == 0 ? 0f : (float) Math.max(0, Math.min(1, y / fh));
    }

    public static void render(Gfx g) {
        Model m = model(g, false);
        if (m != null) draw(g, m, 0x90000000);
    }

    /**
     * Draws the HUD's frame in a container screen (the only time the mouse is free) so it can be dragged.
     *
     * @param hot hovered or being dragged
     */
    static void renderGhost(Gfx g, boolean hot) {
        Model m = model(g, true);
        if (m == null) {
            ghostBox = null;
            return;
        }
        ghostBox = new int[] { m.x, m.y, m.w, m.h };
        draw(g, m, hot ? 0x70000000 : 0x50000000);
        int c = hot ? 0xFFFFFF55 : 0x90FFFFFF;
        int x1 = m.x, y1 = m.y, x2 = m.x + m.w, y2 = m.y + m.h;
        // dashed outline
        for (int x = x1; x < x2; x += 4) {
            g.fill(x, y1, Math.min(x + 2, x2), y1 + 1, c);
            g.fill(x, y2 - 1, Math.min(x + 2, x2), y2, c);
        }
        for (int y = y1; y < y2; y += 4) {
            g.fill(x1, y, x1 + 1, Math.min(y + 2, y2), c);
            g.fill(x2 - 1, y, x2, Math.min(y + 2, y2), c);
        }
        String label = Core.mc()
            .tr("inventorytodo.hud.ghost");
        int lw = g.textWidth(label);
        int lx = Math.max(1, Math.min(x1, Core.mc()
            .screenWidth() - lw - 1));
        int ly = y1 >= 11 ? y1 - 10 : y2 + 2;
        g.fill(lx - 1, ly - 1, lx + lw + 1, ly + 9, 0xA0000000);
        g.text(label, lx, ly, hot ? 0xFFFFFF55 : 0xFFD0D0D0, true);
    }

    private static void draw(Gfx g, Model m, int bg) {
        int x = m.x, y = m.y, w = m.w;
        g.fill(x, y, x + w, y + m.h, bg);
        g.text(m.title, x + 4, y + 3, 0xFFFFFFFF, true);
        int ry = y + 14;
        for (int i = 0; i < m.rows.size(); i++) {
            TodoEntry e = m.rows.get(i);
            int tx = x + 4;
            if (e.item != null) {
                // half-size icon area: draw a coloured marker instead of a full item to keep the HUD compact
                g.fill(tx, ry + 2, tx + 8, ry + 10, e.isDone() ? 0xFF3CB043 : (e.have > 0 ? 0xFFE0C040 : 0xFFB04040));
                tx += 12;
            }
            int col = e.isDone() ? 0xFF808080 : 0xFFE0E0E0;
            g.text((e.isDone() ? "§m" : "") + m.texts.get(i), tx, ry + 2, col, true);
            String c = m.counters.get(i);
            if (!c.isEmpty()) {
                int ccol = e.isDone() ? 0xFF55FF55 : (e.have > 0 ? 0xFFFFFF55 : 0xFFFF7777);
                g.text(c, x + w - 4 - g.textWidth(c), ry + 2, ccol, true);
            }
            ry += ROW_H;
        }
        if (m.moreText != null) g.text(m.moreText, x + 4, ry + 1, 0xFF9090A0, true);
    }
}
