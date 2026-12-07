package io.github.junjun1z.inventorytodo.devtest;

import java.nio.file.Path;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

public class DevPlatformImpl implements DevPlatform {

    private static Minecraft mc() {
        return Minecraft.getInstance();
    }

    // 26.2 moved screen / toasts / chat into Minecraft.gui; 26.1 still has them on Minecraft (reflection: one devtest for all 26.x)
    private static void setScreen(net.minecraft.client.gui.screens.Screen s) {
        try {
            Object gui = Minecraft.class.getField("gui").get(mc());
            try {
                gui.getClass().getMethod("setScreen", net.minecraft.client.gui.screens.Screen.class).invoke(gui, s);
                return;
            } catch (NoSuchMethodException e) {
                Minecraft.class.getMethod("setScreen", net.minecraft.client.gui.screens.Screen.class).invoke(mc(), s);
            }
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    /** Follows a dotted path of fields / no-arg methods; tries each alternative path in turn */
    private static Object call(Object root, String... paths) {
        for (String path : paths) {
            try {
                Object o = root;
                for (String name : path.split("\\.")) {
                    try {
                        o = o.getClass().getField(name).get(o);
                    } catch (NoSuchFieldException e) {
                        o = o.getClass().getMethod(name).invoke(o);
                    }
                }
                return o;
            } catch (Exception ignored) {}
        }
        throw new IllegalStateException("none of " + String.join(", ", paths));
    }

    @Override
    public boolean inWorld() {
        return mc().player != null && mc().level != null;
    }

    @Override
    public Object screen() {
        return io.github.junjun1z.inventorytodo.mc.McImpl.currentScreen();
    }

    @Override
    public void openInventory() {
        setScreen(new InventoryScreen(mc().player));
    }

    @Override
    public void closeScreen() {
        setScreen(null);
    }

    @Override
    public void give(String id, int count) {
        MinecraftServer server = mc().getSingleplayerServer();
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayers().get(0);
            p.getInventory().add(new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(id)), count));
            p.inventoryMenu.broadcastChanges();
        });
    }

    @Override
    public void screenshot(String name) {
        Screenshot.grab(mc().gameDirectory, name + ".png", (com.mojang.blaze3d.pipeline.RenderTarget) call(mc(), "gameRenderer.mainRenderTarget", "getMainRenderTarget"), 1, msg -> {});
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
        try {
            Class.forName("org.lwjgl.sdl.SDLVideo").getMethod("SDL_RaiseWindow", long.class).invoke(null, mc().getWindow().handle());
        } catch (ClassNotFoundException e) {
            // 26.1 / 26.2 still use GLFW
            try {
                Class.forName("org.lwjgl.glfw.GLFW").getMethod("glfwFocusWindow", long.class).invoke(null, mc().getWindow().handle());
            } catch (Throwable t) {
                io.github.junjun1z.inventorytodo.core.Log.warn("focusWindow failed: " + t);
            }
        } catch (Throwable t) {
            io.github.junjun1z.inventorytodo.core.Log.warn("focusWindow failed: " + t);
        }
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
            ((net.minecraft.client.gui.components.toasts.ToastManager) call(mc(), "gui.toastManager", "getToastManager")).clear();
            ((net.minecraft.client.gui.components.ChatComponent) call(mc(), "gui.hud.getChat", "gui.getChat")).clearMessages(false);
        } catch (Throwable t) {
            io.github.junjun1z.inventorytodo.core.Log.warn("clearOverlays: " + t);
        }
    }

    // ---- GIF scene (development only)

    @Override
    public void loadWorld(String folder) {
        if (new java.io.File(mc().gameDirectory, "saves/" + folder + "/level.dat").exists()) {
            mc().createWorldOpenFlows().openWorld(folder, () -> {});
            return;
        }
        net.minecraft.world.level.LevelSettings ls = new net.minecraft.world.level.LevelSettings(folder, net.minecraft.world.level.GameType.SURVIVAL,
            new net.minecraft.world.level.LevelSettings.DifficultySettings(net.minecraft.world.Difficulty.PEACEFUL, false, false), true,
            net.minecraft.world.level.WorldDataConfiguration.DEFAULT);
        mc().createWorldOpenFlows().createFreshLevel(folder, ls, new net.minecraft.world.level.levelgen.WorldOptions(4242L, true, false),
            access -> access.lookupOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET).getOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.NORMAL).value().createWorldDimensions(),
            (net.minecraft.client.gui.screens.Screen) screen());
    }

    static boolean gifShow;
    static double gifX, gifY;
    private static boolean gifHooked;

    @Override
    public void gifCursor(boolean show, double x, double y) {
        gifShow = show;
        gifX = x;
        gifY = y;
        if (!gifHooked) {
            gifHooked = true;
            try {
                Class.forName("io.github.junjun1z.inventorytodo.devtest.GifHook").getMethod("install").invoke(null);
            } catch (Throwable t) {
                io.github.junjun1z.inventorytodo.core.Log.warn("GIF hook: " + t);
            }
        }
        if (!show || screen() == null) return;
        try {
            double s = mc().getWindow().getGuiScale();
            java.lang.reflect.Field fx = net.minecraft.client.MouseHandler.class.getDeclaredField("xpos");
            java.lang.reflect.Field fy = net.minecraft.client.MouseHandler.class.getDeclaredField("ypos");
            fx.setAccessible(true);
            fy.setAccessible(true);
            fx.setDouble(mc().mouseHandler, x * s);
            fy.setDouble(mc().mouseHandler, y * s);
        } catch (Throwable t) {
            io.github.junjun1z.inventorytodo.core.Log.warn("GIF mouse: " + t);
        }
    }

    @Override
    public void parkMouse() {
        try {
            double s = mc().getWindow().getGuiScale();
            java.lang.reflect.Field fx = net.minecraft.client.MouseHandler.class.getDeclaredField("xpos");
            java.lang.reflect.Field fy = net.minecraft.client.MouseHandler.class.getDeclaredField("ypos");
            fx.setAccessible(true);
            fy.setAccessible(true);
            fx.setDouble(mc().mouseHandler, 1);
            fy.setDouble(mc().mouseHandler, (mc().getWindow().getGuiScaledHeight() - 1) * s);
        } catch (Throwable t) {
            io.github.junjun1z.inventorytodo.core.Log.warn("park mouse: " + t);
        }
    }

    /** Draws the pointer (the real one is not in the framebuffer) */
    static void drawCursor(net.minecraft.client.gui.GuiGraphicsExtractor g) {
        if (!gifShow) return;
        String[] art = {"B", "BB", "BWB", "BWWB", "BWWWB", "BWWWWB", "BWWWWWB", "BWWWWWWB", "BWWWWWWWB", "BWWWWWBBBB", "BWWBWWB", "BWB BWWB", "BB  BWWB",
            "B    BWWB", "     BWWB", "      BB"};
        io.github.junjun1z.inventorytodo.mc.GfxImpl gfx = new io.github.junjun1z.inventorytodo.mc.GfxImpl(g);
        gfx.raise();
        int x0 = (int) Math.round(gifX), y0 = (int) Math.round(gifY);
        for (int r = 0; r < art.length; r++) {
            for (int c = 0; c < art[r].length(); c++) {
                char ch = art[r].charAt(c);
                if (ch != ' ') gfx.fill(x0 + c, y0 + r, x0 + c + 1, y0 + r + 1, ch == 'B' ? 0xFF000000 : 0xFFFFFFFF);
            }
        }
    }

    @Override
    public void gifPlace() {
        MinecraftServer server = mc().getSingleplayerServer();
        server.execute(() -> {
            try {
                ServerPlayer p = server.getPlayerList().getPlayers().get(0);
                net.minecraft.server.level.ServerLevel level = (net.minecraft.server.level.ServerLevel) p.level();
                com.mojang.datafixers.util.Pair<net.minecraft.core.BlockPos, net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome>> found = level.findClosestBiome3d(
                    h -> h.is(net.minecraft.world.level.biome.Biomes.CHERRY_GROVE), p.blockPosition(), 6400, 32, 64);
                if (found == null) return;
                int cx = found.getFirst().getX(), cz = found.getFirst().getZ();
                // an open grass spot (no leaves above) a few blocks from the grove, looking at it
                for (int r = 6; r <= 40; r += 2) {
                    for (int i = 0; i < 16; i++) {
                        double ang = Math.PI * 2 * i / 16;
                        int x = cx + (int) Math.round(Math.cos(ang) * r), z = cz + (int) Math.round(Math.sin(ang) * r);
                        level.getChunk(x >> 4, z >> 4); // generate it before reading the height
                        int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                        int yl = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z);
                        if (y != yl || y <= level.getMinY() + 2) continue;
                        if (!level.getBlockState(new net.minecraft.core.BlockPos(x, y - 1, z)).is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK)) continue;
                        float yaw = (float) Math.toDegrees(Math.atan2(cz - z, cx - x)) - 90f;
                        // the first blocks towards the grove must be open (no trunk or leaves right in front)
                        double len = Math.max(1, Math.hypot(cx - x, cz - z));
                        boolean open = true;
                        for (int d = 1; d <= 8 && open; d++) {
                            int bx = x + (int) Math.round((cx - x) / len * d), bz = z + (int) Math.round((cz - z) / len * d);
                            for (int dy = 0; dy <= 2; dy++) if (!level.getBlockState(new net.minecraft.core.BlockPos(bx, y + dy, bz)).isAir()) open = false;
                        }
                        if (!open) continue;
                        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "tp @p " + (x + 0.5) + " " + y + " " + (z + 0.5) + " " + yaw + " 5");
                        return;
                    }
                }
            } catch (Throwable t) {
                io.github.junjun1z.inventorytodo.core.Log.warn("GIF place: " + t);
            }
        });
    }

    // ---- sharing self-test

    @Override
    public void openChat() {
        setScreen(new net.minecraft.client.gui.screens.ChatScreen("", false));
    }

    @Override
    public java.util.List<String> chatLines() {
        java.util.List<String> out = new java.util.ArrayList<>();
        try {
            Object chat = io.github.junjun1z.inventorytodo.mc.McImpl.chatComponent();
            // 26.x is not obfuscated; GuiMessage moved packages in 26.2, so plain reflection
            java.lang.reflect.Field f = net.minecraft.client.gui.components.ChatComponent.class.getDeclaredField("allMessages");
            f.setAccessible(true);
            for (Object o : (java.util.List<?>) f.get(chat))
                out.add(0, ((net.minecraft.network.chat.Component) o.getClass().getMethod("content").invoke(o)).getString());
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
        try {
            return call(mc(), "gui.overlay", "getOverlay") != null;
        } catch (IllegalStateException e) {
            return false;
        }
    }

    @Override
    public void moveMouse(double x, double y) {
        try {
            double s = mc().getWindow().getGuiScale();
            java.lang.reflect.Field fx = net.minecraft.client.MouseHandler.class.getDeclaredField("xpos");
            java.lang.reflect.Field fy = net.minecraft.client.MouseHandler.class.getDeclaredField("ypos");
            fx.setAccessible(true);
            fy.setAccessible(true);
            fx.setDouble(mc().mouseHandler, x * s);
            fy.setDouble(mc().mouseHandler, y * s);
        } catch (Throwable t) {
            io.github.junjun1z.inventorytodo.core.Log.warn("move mouse: " + t);
        }
    }

    @Override
    public int[] findChatSuggest(String prefix) {
        try {
            java.lang.reflect.Method ticks = io.github.junjun1z.inventorytodo.mc.McImpl.class.getDeclaredMethod("guiTicks");
            ticks.setAccessible(true);
            int t = (Integer) ticks.invoke(null);
            int h = mc().getWindow().getGuiScaledHeight();
            for (int y = 20; y < h - 12; y += 2) {
                for (int x = 2; x < 320; x += 2) {
                    net.minecraft.client.gui.ActiveTextCollector.ClickableStyleFinder f = new net.minecraft.client.gui.ActiveTextCollector.ClickableStyleFinder(mc().font, x, y);
                    io.github.junjun1z.inventorytodo.mc.McImpl.chatComponent().captureClickableText(f, h, t,
                        net.minecraft.client.gui.components.ChatComponent.DisplayMode.FOREGROUND);
                    net.minecraft.network.chat.Style st = f.result();
                    if (st != null && st.getClickEvent() instanceof net.minecraft.network.chat.ClickEvent.SuggestCommand sc && sc.command().startsWith(prefix))
                        return new int[] { x, y };
                }
            }
        } catch (Throwable e) {
            io.github.junjun1z.inventorytodo.core.Log.warn("findChatSuggest: " + e);
        }
        return null;
    }

    @Override
    public String chatInput() {
        Object s = io.github.junjun1z.inventorytodo.mc.McImpl.currentScreen();
        if (!(s instanceof net.minecraft.client.gui.screens.ChatScreen)) return null;
        try {
            for (Class<?> c = s.getClass(); c != null; c = c.getSuperclass())
                for (java.lang.reflect.Field f : c.getDeclaredFields())
                    if (f.getType() == net.minecraft.client.gui.components.EditBox.class) {
                        f.setAccessible(true);
                        return ((net.minecraft.client.gui.components.EditBox) f.get(s)).getValue();
                    }
        } catch (Throwable e) {
            io.github.junjun1z.inventorytodo.core.Log.warn("chatInput: " + e);
        }
        return null;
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
        Object screen = io.github.junjun1z.inventorytodo.mc.McImpl.currentScreen();
        try {
            DevInputApi in = (DevInputApi) Class.forName("io.github.junjun1z.inventorytodo.devtest.DevInput").getDeclaredConstructor().newInstance();
            if (in.click(screen, x, y, 0)) return true;
        } catch (Throwable t) {
            // no loader input hook: vanilla path below
        }
        if (!(screen instanceof net.minecraft.client.gui.screens.Screen)) return false;
        net.minecraft.client.gui.screens.Screen s = (net.minecraft.client.gui.screens.Screen) screen;
        s.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(x, y, new net.minecraft.client.input.MouseButtonInfo(io.github.junjun1z.inventorytodo.mc.McImpl.sdlButton(0), 0)), false);
        return true;
    }

    @Override
    public boolean openChest(java.util.Map<String, Integer> items) {
        MinecraftServer server = mc().getSingleplayerServer();
        if (server == null) return false;
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayers().get(0);
            net.minecraft.world.SimpleContainer box = new net.minecraft.world.SimpleContainer(27);
            int slot = 0;
            for (java.util.Map.Entry<String, Integer> e : items.entrySet())
                box.setItem(slot++, new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(e.getKey())), e.getValue()));
            p.openMenu(new net.minecraft.world.SimpleMenuProvider(
                (id, inv, pl) -> net.minecraft.world.inventory.ChestMenu.threeRows(id, inv, box),
                net.minecraft.network.chat.Component.translatable("container.chest")));
        });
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

    @Override
    public int guiScale() {
        return mc().options.guiScale().get();
    }

    @Override
    public void setGuiScale(int scale) {
        mc().options.guiScale().set(scale);
        mc().options.save();
        mc().resizeGui();
    }
}
