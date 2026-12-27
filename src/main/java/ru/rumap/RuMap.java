package ru.rumap;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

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
        mapKey = key("map", InputConstants.KEY_M);
        waypointKey = key("waypoint", InputConstants.KEY_B);
        toggleKey = key("toggle", InputConstants.KEY_N);
        zoomInKey = key("zoom_in", InputConstants.KEY_EQUALS);
        zoomOutKey = key("zoom_out", InputConstants.KEY_MINUS);

        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
            if (data != null) data.save();
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("rumap", "minimap"), this::renderHud);
    }

    private static final KeyMapping.Category CATEGORY =
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath("rumap", "main"));

    private static KeyMapping key(String name, int code) {
        return KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.rumap." + name, InputConstants.Type.KEYSYM, code, CATEGORY));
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

        while (mapKey.consumeClick()) mc.gui.setScreen(new WorldMapScreen(data));
        while (waypointKey.consumeClick()) {
            mc.gui.setScreen(new WaypointEditScreen(null, data,
                    mc.player.getBlockX(), mc.player.getBlockY(), mc.player.getBlockZ()));
        }
        while (toggleKey.consumeClick()) showMinimap = !showMinimap;
        while (zoomInKey.consumeClick()) zoom = Math.min(4.0, zoom * 2);
        while (zoomOutKey.consumeClick()) zoom = Math.max(0.25, zoom / 2);
    }

    private void renderHud(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        if (!showMinimap || data == null || mc.player == null || mc.gui.screen() instanceof WorldMapScreen
                || mc.gui.hud.isHidden() || mc.getDebugOverlay().showDebugScreen()) {
            return;
        }
        int size = 96;
        int left = g.guiWidth() - size - 6;
        int top = 6;
        g.fill(left - 2, top - 2, left + size + 2, top + size + 2, 0xFF000000);
        MapRenderer.draw(g, data, left, top, size, size, mc.player.getX(), mc.player.getZ(), zoom, false);
        g.centeredText(mc.font, "С", left + size / 2, top + 2, 0xFFFF5555);
        g.centeredText(mc.font,
                Component.translatable("rumap.coords", mc.player.getBlockX(), mc.player.getBlockZ()),
                left + size / 2, top + size + 5, 0xFFFFFFFF);
    }
}
