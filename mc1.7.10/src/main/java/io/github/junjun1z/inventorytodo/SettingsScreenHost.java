package io.github.junjun1z.inventorytodo;

import java.util.List;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.ChatAllowedCharacters;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import io.github.junjun1z.inventorytodo.compat.TooltipRenderer;
import io.github.junjun1z.inventorytodo.core.Gfx;
import io.github.junjun1z.inventorytodo.core.ServerSettingsScreen;

/** Plain screen that hosts the server settings screen (1.7.10): forwards drawing, mouse, keys and typed characters. */
public class SettingsScreenHost extends GuiScreen {

    private final GuiScreen parent;
    public final ServerSettingsScreen screen;

    public SettingsScreenHost(ServerSettingsScreen screen, GuiScreen parent) {
        this.screen = screen;
        this.parent = parent;
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        screen.closed();
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        GL11.glPushMatrix();
        screen.render(gfx, width, height, mouseX, mouseY);
        GL11.glPopMatrix();
        if (screen.wantsClose()) mc.displayGuiScreen(parent);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        screen.mouseDown(button, mouseX, mouseY);
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            int mx = Mouse.getEventX() * width / mc.displayWidth;
            int my = height - Mouse.getEventY() * height / mc.displayHeight - 1;
            screen.scroll(mx, my, wheel);
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (screen.key(keyCode)) return;
        if (ChatAllowedCharacters.isAllowedCharacter(typedChar)) screen.typed(typedChar);
    }

    private final Gfx gfx = new Gfx() {

        @Override
        public void fill(int x1, int y1, int x2, int y2, int argb) {
            Gui.drawRect(x1, y1, x2, y2, argb);
        }

        @Override
        public void text(String s, int x, int y, int argb, boolean shadow) {
            if (shadow) fontRendererObj.drawStringWithShadow(s, x, y, argb);
            else fontRendererObj.drawString(s, x, y, argb);
        }

        @Override
        public int textWidth(String s) {
            return fontRendererObj.getStringWidth(s);
        }

        @Override
        public String trim(String s, int w) {
            return fontRendererObj.trimStringToWidth(s, Math.max(0, w));
        }

        @Override
        public void item(Object stack, int x, int y) {}

        @Override
        public void raise() {
            GL11.glTranslatef(0, 0, 300);
        }

        @Override
        public void tooltip(List<String> lines, int mx, int my) {
            TooltipRenderer.INSTANCE.draw(lines, mx, my, width, height, fontRendererObj);
        }

        @Override
        public void itemTooltip(Object stack, List<String> extra, int mx, int my) {
            tooltip(extra, mx, my);
        }
    };
}
