package io.github.junjun1z.inventorytodo.mc;

import java.io.IOException;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ChatAllowedCharacters;

import io.github.junjun1z.inventorytodo.core.ServerSettingsScreen;

/** Plain screen that hosts the server settings screen (1.10.2): forwards drawing, mouse, keys and typed characters. */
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
        GlStateManager.pushMatrix();
        screen.render(new GfxImpl(this), width, height, mouseX, mouseY);
        GlStateManager.popMatrix();
        if (screen.wantsClose()) mc.displayGuiScreen(parent);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) throws IOException {
        screen.mouseDown(button, mouseX, mouseY);
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            int mx = Mouse.getEventX() * width / mc.displayWidth;
            int my = height - Mouse.getEventY() * height / mc.displayHeight - 1;
            screen.scroll(mx, my, wheel);
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (screen.key(keyCode)) return;
        if (ChatAllowedCharacters.isAllowedCharacter(typedChar)) screen.typed(typedChar);
    }
}
