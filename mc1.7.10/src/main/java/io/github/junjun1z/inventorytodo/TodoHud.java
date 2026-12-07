package io.github.junjun1z.inventorytodo;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.github.junjun1z.inventorytodo.compat.Compat;
import io.github.junjun1z.inventorytodo.share.ShareClient;

/**
 * Shows unfinished rows on the screen while playing (no screen open). While a container screen is open the panel draws
 * a "ghost" of it that can be dragged to a free position.
 */
public final class TodoHud {

    private static final int ROW_H = 10;
    private static final int MAX_W = 170;
    private int ticks;

    private TodoHud() {}

    public static void register() {
        TodoHud hud = new TodoHud();
        MinecraftForge.EVENT_BUS.register(hud);
        FMLCommonHandler.instance()
            .bus()
            .register(hud);
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null) return;
        while (KeyBindings.TOGGLE_HUD.isPressed()) TodoConfig.setHudEnabled(!TodoConfig.hudEnabled);
        if (TodoConfig.hudEnabled && mc.currentScreen == null && ++ticks % 10 == 0) {
            TodoPanel.INSTANCE.refreshForHud();
        }
    }

    @SubscribeEvent
    public void onOverlay(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.ALL) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (!TodoConfig.hudEnabled || mc.thePlayer == null
            || mc.currentScreen != null
            || mc.gameSettings.hideGUI
            || mc.gameSettings.showDebugInfo) return;
        ScaledResolution sr = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
        Model m = model(sr.getScaledWidth(), sr.getScaledHeight(), false);
        if (m != null) draw(m, "NONE".equals(TodoConfig.hudBackground) ? 0 : 0x90000000);
    }

    /** Ghost frame {x, y, w, h} drawn in the last frame of a container screen, or null */
    static int[] ghostBox;

    /** One list in the HUD: a header and its rows */
    private static final class Section {

        String title, moreText;
        final List<TodoEntry> rows = new ArrayList<>();
        final List<String> texts = new ArrayList<>(), counters = new ArrayList<>();
    }

    /** What the HUD shows, measured and placed */
    private static final class Model {

        final List<Section> sections = new ArrayList<>();
        int x, y, w, h;
    }

    /** A list to show: its rows, header and limits */
    private static final class Source {

        final String title;
        final List<TodoEntry> rows;
        final int max;
        final boolean hideDone;

        Source(String title, List<TodoEntry> rows, int max, boolean hideDone) {
            this.title = title;
            this.rows = rows;
            this.max = max;
            this.hideDone = hideDone;
        }
    }

    private static String header(ShareClient sc, ShareClient.SharedList l) {
        if (l == null) return sc.hasServerMod() ? sc.tabName(ShareClient.TAB_MINE)
            : StatCollector.translateToLocal("inventorytodo.hud.title");
        return sc.tabName(l.managed ? ShareClient.TAB_SERVER : ShareClient.TAB_SHARED) + ": " + l.name;
    }

    /** Lists the HUD shows, top to bottom: the forced server list (server setting), then the player's choice */
    static List<Source> sources() {
        ShareClient sc = ShareClient.INSTANCE;
        List<TodoEntry> personal = TodoPanel.INSTANCE.personalForHud();
        List<Source> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        boolean personalOk = !sc.personalOff();
        int max = TodoConfig.hudMaxRows;
        if (sc.hasServerMod() && sc.serverConfig().hudForceServerList) {
            ShareClient.SharedList l = sc.hudServerList();
            if (l != null && seen.add(l.id)) out.add(new Source(header(sc, l), l.rows, max, true));
        }
        if ("PINNED".equals(TodoConfig.hudSource)) {
            for (TodoConfig.Pin p : TodoConfig.hudPins) {
                if ("personal".equals(p.id)) {
                    if (personalOk && seen.add(p.id))
                        out.add(new Source(header(sc, null), personal, p.maxRows, p.hideDone));
                    continue;
                }
                ShareClient.SharedList l = sc.list(p.id);
                if (l != null && seen.add(l.id)) out.add(new Source(header(sc, l), l.rows, p.maxRows, p.hideDone));
            }
        } else {
            ShareClient.SharedList l = sc.active();
            if (l != null) {
                if (seen.add(l.id)) out.add(new Source(header(sc, l), l.rows, max, true));
            } else if (personalOk && seen.add("personal")) out.add(new Source(header(sc, null), personal, max, true));
        }
        return out;
    }

    /** Development: headers of the lists the HUD would show (self-test) */
    public static List<String> devTitles() {
        List<String> out = new ArrayList<>();
        for (Source so : sources()) out.add(so.title);
        return out;
    }

    /** @param ghost true = also when there is nothing to show (titles only) */
    private static Model model(int sw, int sh, boolean ghost) {
        Minecraft mc = Minecraft.getMinecraft();
        FontRenderer fr = mc.fontRenderer;
        Model m = new Model();
        int w = 0, h = 0;
        List<Source> src = sources();
        for (Source so : src) {
            List<TodoEntry> open = new ArrayList<>();
            int done = 0;
            for (TodoEntry e : so.rows) {
                if (e.isDone()) {
                    done++;
                    if (so.hideDone) continue;
                }
                open.add(e);
            }
            if (open.isEmpty() && !ghost) continue;
            Section sec = new Section();
            int rows = Math.min(open.size(), so.max);
            sec.title = fr.trimStringToWidth(so.title, 130) + " "
                + EnumChatFormatting.GRAY
                + done
                + "/"
                + so.rows.size();
            w = Math.max(w, fr.getStringWidth(sec.title));
            for (int i = 0; i < rows; i++) {
                TodoEntry e = open.get(i);
                String c = e.item == null ? "" : (e.target > 0 ? e.have + "/" + e.target : String.valueOf(e.have));
                String t = e.displayText();
                int iconW = e.item != null ? 10 : 0;
                int cw = c.isEmpty() ? 0 : fr.getStringWidth(c) + 6;
                int maxText = MAX_W - iconW - cw;
                if (fr.getStringWidth(t) > maxText)
                    t = fr.trimStringToWidth(t, maxText - fr.getStringWidth("...")) + "...";
                sec.rows.add(e);
                sec.texts.add(t);
                sec.counters.add(c);
                w = Math.max(w, iconW + fr.getStringWidth(t) + cw);
            }
            sec.moreText = open.size() > rows ? "+" + (open.size() - rows) : null;
            h += (m.sections.isEmpty() ? 0 : 3) + ROW_H + rows * ROW_H + (sec.moreText != null ? ROW_H : 0);
            m.sections.add(sec);
        }
        if (m.sections.isEmpty()) {
            if (!ghost) return null;
            Section sec = new Section();
            sec.title = StatCollector
                .translateToLocal(src.isEmpty() ? "inventorytodo.tab.none" : "inventorytodo.hud.title");
            w = fr.getStringWidth(sec.title);
            h = ROW_H;
            m.sections.add(sec);
        }
        m.h = h + 2;
        m.w = w + 6;

        if ("FREE".equals(TodoConfig.hudAnchor)) {
            m.x = Math.round((float) TodoConfig.hudFreeX * Math.max(0, sw - m.w));
            m.y = Math.round((float) TodoConfig.hudFreeY * Math.max(0, sh - m.h));
        } else {
            String anchor = TodoConfig.hudAnchor;
            boolean right = anchor.endsWith("RIGHT");
            boolean bottom = anchor.startsWith("BOTTOM");
            m.x = right ? sw - m.w - TodoConfig.hudOffsetX : TodoConfig.hudOffsetX;
            m.y = bottom ? sh - m.h - TodoConfig.hudOffsetY : TodoConfig.hudOffsetY;
        }
        m.x = Math.max(0, Math.min(m.x, sw - m.w));
        m.y = Math.max(0, Math.min(m.y, sh - m.h));
        return m;
    }

    /** Stores a dragged top-left corner as the FREE position (fractions of the free space, clamped on screen) */
    static void setFreePosition(float x, float y, int w, int h, int sw, int sh) {
        int fw = Math.max(0, sw - w), fh = Math.max(0, sh - h);
        TodoConfig.hudAnchor = "FREE";
        TodoConfig.hudFreeX = fw == 0 ? 0 : Math.max(0, Math.min(1, x / fw));
        TodoConfig.hudFreeY = fh == 0 ? 0 : Math.max(0, Math.min(1, y / fh));
    }

    /**
     * Draws the HUD's frame in a container screen (the only time the mouse is free) so it can be dragged.
     *
     * @param hot hovered or being dragged
     */
    static void renderGhost(int sw, int sh, boolean hot) {
        if (!TodoConfig.hudEnabled) {
            ghostBox = null;
            return;
        }
        Model m = model(sw, sh, true);
        ghostBox = new int[] { m.x, m.y, m.w, m.h };
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT);
        try {
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            drawGhost(m, sw, hot);
        } finally {
            GL11.glPopAttrib();
            GL11.glColor4f(1f, 1f, 1f, 1f);
        }
    }

    private static void drawGhost(Model m, int sw, boolean hot) {
        draw(m, hot ? 0x70000000 : 0x50000000);
        int c = hot ? 0xFFFFFF55 : 0x90FFFFFF;
        int x1 = m.x, y1 = m.y, x2 = m.x + m.w, y2 = m.y + m.h;
        // dashed outline
        for (int x = x1; x < x2; x += 4) {
            Gui.drawRect(x, y1, Math.min(x + 2, x2), y1 + 1, c);
            Gui.drawRect(x, y2 - 1, Math.min(x + 2, x2), y2, c);
        }
        for (int y = y1; y < y2; y += 4) {
            Gui.drawRect(x1, y, x1 + 1, Math.min(y + 2, y2), c);
            Gui.drawRect(x2 - 1, y, x2, Math.min(y + 2, y2), c);
        }
        FontRenderer fr = Minecraft.getMinecraft().fontRenderer;
        String label = StatCollector.translateToLocal("inventorytodo.hud.ghost");
        int lw = fr.getStringWidth(label);
        int lx = Math.max(1, Math.min(x1, sw - lw - 1));
        int ly = y1 >= 11 ? y1 - 10 : y2 + 2;
        Gui.drawRect(lx - 1, ly - 1, lx + lw + 1, ly + 9, 0xA0000000);
        fr.drawStringWithShadow(label, lx, ly, hot ? 0xFFFF55 : 0xD0D0D0);
    }

    private static void draw(Model m, int bg) {
        FontRenderer fr = Minecraft.getMinecraft().fontRenderer;
        int x = m.x, y = m.y, w = m.w;
        GL11.glPushMatrix();
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT);
        try {
            GL11.glDisable(GL11.GL_LIGHTING);
            if ((bg >>> 24) != 0) Gui.drawRect(x, y, x + w, y + m.h, bg);
            int ry = y + 2;
            for (int k = 0; k < m.sections.size(); k++) {
                Section sec = m.sections.get(k);
                if (k > 0) {
                    Gui.drawRect(x + 2, ry, x + w - 2, ry + 1, 0x40FFFFFF);
                    ry += 3;
                }
                fr.drawStringWithShadow(sec.title, x + 3, ry, 0xFFFFFF);
                ry += ROW_H;
                for (int i = 0; i < sec.rows.size(); i++) {
                    TodoEntry e = sec.rows.get(i);
                    int tx = x + 3;
                    if (e.item != null) {
                        GL11.glPushMatrix();
                        GL11.glTranslatef(tx, ry - 1, 0);
                        GL11.glScalef(0.5f, 0.5f, 1f);
                        try {
                            Compat.get()
                                .drawItem(0, 0, TodoEntry.renderable(e.item));
                        } catch (Throwable ignored) {}
                        GL11.glPopMatrix();
                        GL11.glDisable(GL11.GL_LIGHTING);
                        GL11.glDisable(GL11.GL_DEPTH_TEST);
                        tx += 10;
                    }
                    fr.drawStringWithShadow(
                        (e.isDone() ? EnumChatFormatting.STRIKETHROUGH.toString() : "") + sec.texts.get(i),
                        tx,
                        ry,
                        e.isDone() ? 0x808080 : 0xE0E0E0);
                    String c = sec.counters.get(i);
                    if (!c.isEmpty()) {
                        int col = e.isDone() ? 0x55FF55 : e.have > 0 ? 0xFFFF55 : 0xFF7777;
                        fr.drawStringWithShadow(c, x + w - 3 - fr.getStringWidth(c), ry, col);
                    }
                    ry += ROW_H;
                }
                if (sec.moreText != null) {
                    fr.drawStringWithShadow(sec.moreText, x + 3, ry, 0x9090A0);
                    ry += ROW_H;
                }
            }
        } finally {
            GL11.glPopAttrib();
            GL11.glPopMatrix();
            GL11.glColor4f(1f, 1f, 1f, 1f);
        }
    }
}
