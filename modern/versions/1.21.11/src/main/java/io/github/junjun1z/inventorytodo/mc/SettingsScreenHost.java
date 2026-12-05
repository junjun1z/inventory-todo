package io.github.junjun1z.inventorytodo.mc;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import io.github.junjun1z.inventorytodo.core.ServerSettingsScreen;

/** Plain screen that hosts the server settings screen (1.21.11): forwards drawing, mouse, keys and typed characters. */
public class SettingsScreenHost extends Screen {

    private final Screen parent;
    public final ServerSettingsScreen screen;
    private boolean done;

    public SettingsScreenHost(ServerSettingsScreen screen, Screen parent) {
        super(Component.literal("Inventory ToDo"));
        this.screen = screen;
        this.parent = parent;
    }

    private void finish() {
        if (done) return;
        done = true;
        screen.closed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        finish();
        if (minecraft != null) minecraft.setScreen(parent);
    }

    @Override
    public void removed() {
        finish();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.pose().pushMatrix();
        screen.render(new GfxImpl(g), width, height, mouseX, mouseY);
        g.pose().popMatrix();
        if (screen.wantsClose()) onClose();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        return screen.mouseDown(e.button(), e.x(), e.y()) || super.mouseClicked(e, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double h, double v) {
        return screen.scroll(mouseX, mouseY, v);
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (screen.key(e.key())) return true;
        return super.keyPressed(e);
    }

    @Override
    public boolean charTyped(CharacterEvent e) {
        int c = e.codepoint();
        if (c >= 32 && c != 127 && c != 0xA7 && c <= 0xFFFF) return screen.typed((char) c);
        return false;
    }
}
