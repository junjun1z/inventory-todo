package io.github.junjun1z.inventorytodo.devtest;

import java.nio.file.Path;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.ScreenShotHelper;

import org.lwjgl.opengl.Display;

public class DevPlatformImpl implements DevPlatform {

    private static Minecraft mc() {
        return Minecraft.getMinecraft();
    }

    @Override
    public boolean inWorld() {
        return mc().player != null && mc().world != null;
    }

    @Override
    public Object screen() {
        return mc().currentScreen;
    }

    @Override
    public void openInventory() {
        mc().displayGuiScreen(new GuiInventory(mc().player));
    }

    @Override
    public void closeScreen() {
        mc().displayGuiScreen(null);
    }

    private static EntityPlayerMP player(MinecraftServer server) {
        return server.getPlayerList().getPlayers().get(0);
    }

    @Override
    public void clearInventory() {
        MinecraftServer server = mc().getIntegratedServer();
        server.addScheduledTask(() -> {
            EntityPlayerMP p = player(server);
            p.inventory.clear();
            p.inventoryContainer.detectAndSendChanges();
        });
    }

    @Override
    public void give(String id, int count) {
        MinecraftServer server = mc().getIntegratedServer();
        server.addScheduledTask(() -> {
            EntityPlayerMP p = player(server);
            p.inventory.addItemStackToInventory(new ItemStack(Item.REGISTRY.getObject(new ResourceLocation(id)), count));
            p.inventoryContainer.detectAndSendChanges();
        });
    }

    @Override
    public void screenshot(String name) {
        ScreenShotHelper.saveScreenshot(mc().gameDir, name + ".png", mc().displayWidth, mc().displayHeight, mc().getFramebuffer());
    }

    @Override
    public void stop() {
        mc().shutdown();
    }

    @Override
    public Path gameDir() {
        return mc().gameDir.toPath();
    }

    @Override
    public int windowX() {
        return Display.getX();
    }

    @Override
    public int windowY() {
        return Display.getY();
    }

    @Override
    public String versionName() {
        return net.minecraftforge.fml.common.Loader.instance().getMCVersionString().replace("Minecraft ", "");
    }

    @Override
    public void focusWindow() {}

    @Override
    public void loadWorld(String folder) {
        // a new flat world when it does not exist yet (null settings only work for existing worlds)
        boolean exists = new java.io.File(new java.io.File(mc().gameDir, "saves"), folder + "/level.dat").exists();
        mc().launchIntegratedServer(folder, folder, exists ? null
            : new net.minecraft.world.WorldSettings(1L, net.minecraft.world.GameType.SURVIVAL, false, false, net.minecraft.world.WorldType.FLAT));
    }

    // ---- sharing self-test

    @Override
    public void openChat() {
        mc().displayGuiScreen(new net.minecraft.client.gui.GuiChat());
    }

    @Override
    public java.util.List<String> chatLines() {
        java.util.List<String> out = new java.util.ArrayList<String>();
        try {
            Object chat = mc().ingameGUI.getChatGUI();
            // the line list is private: find it by element type (names are obfuscated in production)
            for (java.lang.reflect.Field f : net.minecraft.client.gui.GuiNewChat.class.getDeclaredFields()) {
                if (!java.util.List.class.isAssignableFrom(f.getType())) continue;
                f.setAccessible(true);
                java.util.List<?> l = (java.util.List<?>) f.get(chat);
                if (l.isEmpty() || !(l.get(0) instanceof net.minecraft.client.gui.ChatLine)) continue;
                for (Object o : l) out.add(0, ((net.minecraft.client.gui.ChatLine) o).getChatComponent().getUnformattedText());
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
        for (net.minecraft.client.resources.Language l : mc.getLanguageManager().getLanguages()) {
            if (!l.getLanguageCode().equalsIgnoreCase(code)) continue;
            mc.getLanguageManager().setCurrentLanguage(l);
            mc.gameSettings.language = l.getLanguageCode();
            mc.refreshResources();
            mc.gameSettings.saveOptions();
            return true;
        }
        return false;
    }

    @Override
    public int[] findChatButton(String commandPrefix) {
        Minecraft mc = mc();
        int h = new net.minecraft.client.gui.ScaledResolution(mc).getScaledHeight();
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
        // what GuiScreen.handleComponentClick does for a run-command (client commands are run there)
        String c = io.github.junjun1z.inventorytodo.mc.McImpl.chatCommandAt(x, y);
        if (c == null || mc().currentScreen == null) return false;
        mc().currentScreen.sendChatMessage(c, false);
        return true;
    }

    @Override
    public void serverCommand(final String cmd) {
        final net.minecraft.server.MinecraftServer server = mc().getIntegratedServer();
        if (server == null) return;
        server.addScheduledTask(new Runnable() {

            @Override
            public void run() {
                server.getCommandManager().executeCommand(server, cmd);
            }
        });
    }

    @Override
    public void prepareShowcase() {
        for (String c : new String[] { "difficulty 0", "time set 1000", "weather clear 100000", "gamerule doDaylightCycle false" }) serverCommand(c);
    }

    @Override
    public void disconnect() {
        mc().shutdown();
    }

    // ---- hover test

    @Override
    public void moveMouse(double x, double y) {
        net.minecraft.client.gui.ScaledResolution sr = new net.minecraft.client.gui.ScaledResolution(mc());
        int f = sr.getScaleFactor();
        org.lwjgl.input.Mouse.setCursorPosition((int) (x * f + f / 2), mc().displayHeight - (int) (y * f + f / 2) - 1);
    }

    @Override
    public void parkMouse() {
        org.lwjgl.input.Mouse.setCursorPosition(1, 1);
    }

    @Override
    public int guiScale() {
        return mc().gameSettings.guiScale;
    }

    @Override
    public void setGuiScale(int scale) {
        mc().gameSettings.guiScale = scale;
        mc().gameSettings.saveOptions();
    }

    @Override
    public boolean openContainer(final String kind) {
        final MinecraftServer server = mc().getIntegratedServer();
        server.addScheduledTask(() -> {
            EntityPlayerMP p = player(server);
            if (kind.equals("chest")) p.displayGUIChest(new net.minecraft.inventory.InventoryBasic("Chest", false, 27));
            else if (kind.equals("crafting")) {
                // the container closes unless the block is really there (test world only)
                net.minecraft.util.math.BlockPos pos = p.getPosition().down();
                p.world.setBlockState(pos, net.minecraft.init.Blocks.CRAFTING_TABLE.getDefaultState());
                p.displayGui(new net.minecraft.block.BlockWorkbench.InterfaceCraftingTable(p.world, pos));
            } else if (kind.equals("furnace")) {
                net.minecraft.util.math.BlockPos pos = p.getPosition().down().east();
                p.world.setBlockState(pos, net.minecraft.init.Blocks.FURNACE.getDefaultState());
                p.displayGUIChest((net.minecraft.tileentity.TileEntityFurnace) p.world.getTileEntity(pos));
            }
        });
        return true;
    }
}
