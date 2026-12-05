package io.github.junjun1z.inventorytodo.mc;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import io.github.junjun1z.inventorytodo.core.ServerSettingsScreen;

/** Plain screen that hosts the server settings screen (1.21.8): forwards drawing, mouse, keys and typed characters. */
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
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return screen.mouseDown(button, mouseX, mouseY) || super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double h, double delta) {
        return screen.scroll(mouseX, mouseY, delta);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (screen.key(keyCode)) return true;
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char c, int modifiers) {
        if (c >= 32 && c != 127 && c != '\u00a7') return screen.typed(c);
        return false;
    }
}
