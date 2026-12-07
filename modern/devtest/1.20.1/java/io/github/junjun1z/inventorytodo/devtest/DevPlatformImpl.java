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
            p.getInventory().add(new ItemStack(BuiltInRegistries.ITEM.get(new ResourceLocation(id)), count));
            p.inventoryMenu.broadcastChanges();
        });
    }

    @Override
    public void screenshot(String name) {
        Screenshot.grab(mc().gameDirectory, name + ".png", mc().getMainRenderTarget(), msg -> {});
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
        return net.minecraft.SharedConstants.getCurrentVersion().getName();
    }

    @Override
    public void focusWindow() {
        long h = mc().getWindow().getWindow();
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
            for (String cmd : new String[] { "difficulty peaceful", "time set 1000", "weather clear 100000", "gamerule doDaylightCycle false", "gamerule announceAdvancements false" }) {
                try {
                    server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), cmd);
                } catch (Throwable ignored) {}
            }
        });
    }

    @Override
    public void clearOverlays() {
        try {
            mc().getToasts().clear();
            mc().gui.getChat().clearMessages(false);
        } catch (Throwable t) {
            io.github.junjun1z.inventorytodo.core.Log.warn("clearOverlays: " + t);
        }
    }

    @Override
    public void loadWorld(String folder) {
        Minecraft mc = mc();
        if (java.nio.file.Files.isDirectory(mc.gameDirectory.toPath().resolve("saves").resolve(folder))) {
            mc.createWorldOpenFlows().loadLevel(new net.minecraft.client.gui.screens.TitleScreen(), folder);
            return;
        }
        net.minecraft.world.level.LevelSettings ls = new net.minecraft.world.level.LevelSettings(folder, net.minecraft.world.level.GameType.CREATIVE, false,
            net.minecraft.world.Difficulty.PEACEFUL, true, new net.minecraft.world.level.GameRules(), net.minecraft.world.level.WorldDataConfiguration.DEFAULT);
        net.minecraft.world.level.levelgen.WorldOptions wo = new net.minecraft.world.level.levelgen.WorldOptions(1234L, false, false);
        mc.createWorldOpenFlows().createFreshLevel(folder, ls, wo, ra -> ra.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET)
            .getHolderOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.FLAT).value().createWorldDimensions());
    }

    @Override
    public void openChat() {
        mc().setScreen(new net.minecraft.client.gui.screens.ChatScreen(""));
    }

    @Override
    public java.util.List<String> chatLines() {
        java.util.List<String> out = new java.util.ArrayList<>();
        try {
            // the message list is private: find it by type (field names are obfuscated in production)
            for (java.lang.reflect.Field f : net.minecraft.client.gui.components.ChatComponent.class.getDeclaredFields()) {
                if (!java.util.List.class.isAssignableFrom(f.getType())) continue;
                f.setAccessible(true);
                java.util.List<?> l = (java.util.List<?>) f.get(mc().gui.getChat());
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
        Minecraft mc = mc();
        int h = mc.getWindow().getGuiScaledHeight();
        for (int y = h - 120; y < h - 12; y += 2) {
            for (int x = 2; x < 320; x += 2) {
                net.minecraft.network.chat.Style st = mc.gui.getChat().getClickedComponentStyleAt(x, y);
                if (st != null && st.getClickEvent() != null && st.getClickEvent().getValue().startsWith(commandPrefix)) return new int[] { x, y };
            }
        }
        return null;
    }

    @Override
    public boolean chatClick(double x, double y) {
        try {
            DevInputApi in = (DevInputApi) Class.forName("io.github.junjun1z.inventorytodo.devtest.DevInput").getDeclaredConstructor().newInstance();
            return in.click(mc().screen, x, y, 0);
        } catch (Throwable t) {
            return false;
        }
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

    @Override
    public int guiScale() {
        return mc().options.guiScale().get();
    }

    @Override
    public void setGuiScale(int scale) {
        mc().options.guiScale().set(scale);
        mc().options.save();
        mc().resizeDisplay();
    }

    // GLFW moves the cursor and sends the move event (field names are obfuscated in production)
    @Override
    public void moveMouse(double x, double y) {
        double s = mc().getWindow().getGuiScale();
        org.lwjgl.glfw.GLFW.glfwSetCursorPos(mc().getWindow().getWindow(), x * s + s / 2, y * s + s / 2);
    }

    @Override
    public void parkMouse() {
        org.lwjgl.glfw.GLFW.glfwSetCursorPos(mc().getWindow().getWindow(), 1, mc().getWindow().getHeight() - 2);
    }
}
