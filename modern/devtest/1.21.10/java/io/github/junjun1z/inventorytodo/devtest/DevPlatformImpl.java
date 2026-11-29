package io.github.junjun1z.inventorytodo.devtest;

import java.nio.file.Path;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

public class DevPlatformImpl implements DevPlatform {

    private static Minecraft mc() {
        return Minecraft.getInstance();
    }

    @Override
    public boolean inWorld() {
        return mc().player != null && mc().level != null;
    }

    @Override
    public Object screen() {
        return mc().screen;
    }

    @Override
    public void openInventory() {
        mc().setScreen(new InventoryScreen(mc().player));
    }

    @Override
    public void closeScreen() {
        mc().setScreen(null);
    }

    @Override
    public void give(String id, int count) {
        MinecraftServer server = mc().getSingleplayerServer();
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayers().get(0);
            p.getInventory().add(new ItemStack(BuiltInRegistries.ITEM.getValue(ResourceLocation.parse(id)), count));
            p.inventoryMenu.broadcastChanges();
        });
    }

    @Override
    public void screenshot(String name) {
        Screenshot.grab(mc().gameDirectory, name + ".png", mc().getMainRenderTarget(), 1, msg -> {});
    }

    @Override
    public void stop() {
        mc().stop();
    }

    @Override
    public Path gameDir() {
        return mc().gameDirectory.toPath();
    }

    @Override
    public int windowX() {
        return mc().getWindow().getX();
    }

    @Override
    public int windowY() {
        return mc().getWindow().getY();
    }

    @Override
    public String versionName() {
        return net.minecraft.SharedConstants.getCurrentVersion().name();
    }

    @Override
    public void focusWindow() {
        long h = mc().getWindow().handle();
        org.lwjgl.glfw.GLFW.glfwRestoreWindow(h);
        org.lwjgl.glfw.GLFW.glfwFocusWindow(h);
    }

    @Override
    public void clearInventory() {
        MinecraftServer server = mc().getSingleplayerServer();
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayers().get(0);
            p.getInventory().clearContent();
            p.inventoryMenu.broadcastChanges();
        });
    }

    @Override
    public void prepareShowcase() {
        MinecraftServer server = mc().getSingleplayerServer();
        server.execute(() -> {
            for (String cmd : new String[] { "difficulty peaceful", "time set 1000", "weather clear 100000", "gamerule advance_time false", "gamerule doDaylightCycle false", "gamerule show_advancement_messages false", "gamerule announceAdvancements false" }) {
                try {
                    server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), cmd);
                } catch (Throwable ignored) {}
            }
        });
    }

    @Override
    public void clearOverlays() {
        try {
            mc().getToastManager().clear();
            mc().gui.getChat().clearMessages(false);
        } catch (Throwable t) {
            io.github.junjun1z.inventorytodo.core.Log.warn("clearOverlays: " + t);
        }
    }

    // ---- sharing self-test

    @Override
    public void openChat() {
        mc().setScreen(new net.minecraft.client.gui.screens.ChatScreen("", false));
    }

    @Override
    public java.util.List<String> chatLines() {
        java.util.List<String> out = new java.util.ArrayList<>();
        try {
            Object chat = mc().gui.getChat();
            // the message list is private: find it by element type (field names are obfuscated in production)
            for (java.lang.reflect.Field f : net.minecraft.client.gui.components.ChatComponent.class.getDeclaredFields()) {
                if (!java.util.List.class.isAssignableFrom(f.getType())) continue;
                f.setAccessible(true);
                java.util.List<?> l = (java.util.List<?>) f.get(chat);
                if (l.isEmpty() || !(l.get(0) instanceof net.minecraft.client.GuiMessage)) continue;
                for (Object o : l) out.add(0, ((net.minecraft.client.GuiMessage) o).content().getString());
                break;
            }
        } catch (Throwable t) {
            io.github.junjun1z.inventorytodo.core.Log.warn("chatLines: " + t);
        }
        return out;
    }

    @Override
    public boolean setLanguage(String code) {
        Minecraft mc = mc();
        mc.options.languageCode = code;
        mc.getLanguageManager().setSelected(code);
        mc.reloadResourcePacks();
        mc.options.save();
        return true;
    }

    @Override
    public boolean reloading() {
        return mc().getOverlay() != null;
    }

    @Override
    public int[] findChatButton(String commandPrefix) {
        int h = mc().getWindow().getGuiScaledHeight();
        for (int y = h - 120; y < h - 12; y += 2) {
            for (int x = 2; x < 320; x += 2) {
                String c = io.github.junjun1z.inventorytodo.mc.McImpl.chatCommandAt(x, y);
                if (c != null && c.startsWith(commandPrefix)) return new int[] { x, y };
            }
        }
        return null;
    }

    @Override
    public boolean chatClick(double x, double y) {
        Object screen = mc().screen;
        try {
            DevInputApi in = (DevInputApi) Class.forName("io.github.junjun1z.inventorytodo.devtest.DevInput").getDeclaredConstructor().newInstance();
            if (in.click(screen, x, y, 0)) return true;
        } catch (Throwable t) {
            // no loader input hook: vanilla path below
        }
        if (!(screen instanceof net.minecraft.client.gui.screens.Screen)) return false;
        net.minecraft.client.gui.screens.Screen s = (net.minecraft.client.gui.screens.Screen) screen;
        s.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(x, y, new net.minecraft.client.input.MouseButtonInfo(0, 0)), false);
        return true;
    }

    @Override
    public void serverCommand(String cmd) {
        MinecraftServer server = mc().getSingleplayerServer();
        if (server == null) return;
        server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), cmd));
    }

    @Override
    public void disconnect() {
        mc().stop();
    }
}
