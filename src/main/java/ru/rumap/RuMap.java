package ru.rumap;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

public class RuMap implements ClientModInitializer {
    public static MapData data;
    public static KeyMapping mapKey;
    private KeyMapping waypointKey, toggleKey, zoomInKey, zoomOutKey;

    private final Scanner scanner = new Scanner();
    private boolean showMinimap = true;
    private double zoom = 1.0;
    private int saveTimer = 0;

    @Override
    public void onInitializeClient() {
        mapKey = key("map", GLFW.GLFW_KEY_M);
        waypointKey = key("waypoint", GLFW.GLFW_KEY_B);
        toggleKey = key("toggle", GLFW.GLFW_KEY_N);
        zoomInKey = key("zoom_in", GLFW.GLFW_KEY_EQUAL);
        zoomOutKey = key("zoom_out", GLFW.GLFW_KEY_MINUS);

        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
            if (data != null) data.save();
        });
        HudRenderCallback.EVENT.register((g, delta) -> renderHud(g));
    }

    private static KeyMapping key(String name, int code) {
        return KeyBindingHelper.registerKeyBinding(
                new KeyMapping("key.rumap." + name, InputConstants.Type.KEYSYM, code, "category.rumap"));
    }

    private void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            if (data != null) {
                data.close();
                data = null;
            }
            return;
        }
        String current = MapData.currentKey(mc);
        if (data == null || !data.key.equals(current)) {
            if (data != null) data.close();
            data = new MapData(current);
        }

        scanner.tick(mc, data);
        if (++saveTimer >= 600) {
            saveTimer = 0;
            data.save();
        }

        while (mapKey.consumeClick()) mc.setScreen(new WorldMapScreen(data));
        while (waypointKey.consumeClick()) {
            mc.setScreen(new WaypointEditScreen(null, data,
                    mc.player.getBlockX(), mc.player.getBlockY(), mc.player.getBlockZ()));
        }
        while (toggleKey.consumeClick()) showMinimap = !showMinimap;
        while (zoomInKey.consumeClick()) zoom = Math.min(4.0, zoom * 2);
        while (zoomOutKey.consumeClick()) zoom = Math.max(0.25, zoom / 2);
    }

    private void renderHud(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (!showMinimap || data == null || mc.player == null || mc.screen instanceof WorldMapScreen
                || mc.options.hideGui || mc.getDebugOverlay().showDebugScreen()) {
            return;
        }
        int size = 96;
        int left = g.guiWidth() - size - 6;
        int top = 6;
        g.fill(left - 2, top - 2, left + size + 2, top + size + 2, 0xFF000000);
        MapRenderer.draw(g, data, left, top, size, size, mc.player.getX(), mc.player.getZ(), zoom, false);
        g.drawCenteredString(mc.font, "С", left + size / 2, top + 2, 0xFFFF5555);
        g.drawCenteredString(mc.font,
                Component.translatable("rumap.coords", mc.player.getBlockX(), mc.player.getBlockZ()),
                left + size / 2, top + size + 5, 0xFFFFFFFF);
    }
}
