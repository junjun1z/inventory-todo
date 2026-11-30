package io.github.junjun1z.inventorytodo;

import java.util.ArrayList;
import java.util.List;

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
        if (m != null) draw(m, 0x90000000);
    }

    /** Ghost frame {x, y, w, h} drawn in the last frame of a container screen, or null */
    static int[] ghostBox;

    /** What the HUD shows, measured and placed */
    private static final class Model {

        String title, moreText;
        final List<TodoEntry> rows = new ArrayList<>();
        final List<String> texts = new ArrayList<>(), counters = new ArrayList<>();
        int x, y, w, h;
    }

    /** @param ghost true = also when there is nothing to show (title only) */
    private static Model model(int sw, int sh, boolean ghost) {
        Minecraft mc = Minecraft.getMinecraft();
        List<TodoEntry> all = TodoPanel.INSTANCE.entriesForHud();
        List<TodoEntry> open = new ArrayList<>();
        for (TodoEntry e : all) if (!e.isDone()) open.add(e);
        if (open.isEmpty() && !ghost) return null;

        Model m = new Model();
        FontRenderer fr = mc.fontRenderer;
        int rows = Math.min(open.size(), TodoConfig.hudMaxRows);
        io.github.junjun1z.inventorytodo.share.ShareClient.SharedList shared = io.github.junjun1z.inventorytodo.share.ShareClient.INSTANCE
            .active();
        String name = shared != null ? fr.trimStringToWidth(shared.name, 130)
            : StatCollector.translateToLocal("inventorytodo.hud.title");
        m.title = name + " " + EnumChatFormatting.GRAY + (all.size() - open.size()) + "/" + all.size();
        int w = fr.getStringWidth(m.title);
        for (int i = 0; i < rows; i++) {
            TodoEntry e = open.get(i);
            String c = e.item == null ? "" : (e.target > 0 ? e.have + "/" + e.target : String.valueOf(e.have));
            String t = e.displayText();
            int iconW = e.item != null ? 10 : 0;
            int cw = c.isEmpty() ? 0 : fr.getStringWidth(c) + 6;
            int maxText = MAX_W - iconW - cw;
            if (fr.getStringWidth(t) > maxText) t = fr.trimStringToWidth(t, maxText - fr.getStringWidth("...")) + "...";
            m.rows.add(e);
            m.texts.add(t);
            m.counters.add(c);
            w = Math.max(w, iconW + fr.getStringWidth(t) + cw);
        }
        m.moreText = open.size() > rows ? "+" + (open.size() - rows) : null;
        m.h = ROW_H + rows * ROW_H + (m.moreText != null ? ROW_H : 0) + 2;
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
            Gui.drawRect(x, y, x + w, y + m.h, bg);
            fr.drawStringWithShadow(m.title, x + 3, y + 2, 0xFFFFFF);
            for (int i = 0; i < m.rows.size(); i++) {
                TodoEntry e = m.rows.get(i);
                int ry = y + ROW_H + 1 + i * ROW_H;
                int tx = x + 3;
                if (e.item != null) {
                    GL11.glPushMatrix();
                    GL11.glTranslatef(tx, ry, 0);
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
                fr.drawStringWithShadow(m.texts.get(i), tx, ry, 0xE0E0E0);
                String c = m.counters.get(i);
                if (!c.isEmpty()) {
                    int col = e.have > 0 ? 0xFFFF55 : 0xFF7777;
                    fr.drawStringWithShadow(c, x + w - 3 - fr.getStringWidth(c), ry, col);
                }
            }
            if (m.moreText != null)
                fr.drawStringWithShadow(m.moreText, x + 3, y + ROW_H + 1 + m.rows.size() * ROW_H, 0x9090A0);
        } finally {
            GL11.glPopAttrib();
            GL11.glPopMatrix();
            GL11.glColor4f(1f, 1f, 1f, 1f);
        }
    }
}
