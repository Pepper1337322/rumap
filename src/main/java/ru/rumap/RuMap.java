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
import net.minecraft.world.phys.Vec3;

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
                new KeyMapping("key.rumap." + name, code, CATEGORY));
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
        if (data == null || mc.player == null || mc.gui.screen() instanceof WorldMapScreen
                || mc.gui.hud.isHidden() || mc.getDebugOverlay().showDebugScreen()) {
            return;
        }
        Settings settings = Settings.get();
        if (settings.worldMarkers) renderWorldMarkers(g, mc);
        if (!showMinimap) return;

        int size = Settings.SIZES[settings.size];
        int border = 1;
        int left = 8;
        int top = 8;

        // Тонкая чёрная рамка в один пиксель.
        g.fill(left - border, top - border, left + size + border, top + size + border, 0xFF000000);

        float angle = settings.rotate ? (float) -Math.toRadians(mc.player.getYRot() + 180f) : 0f;
        MapRenderer.draw(g, data, left, top, size, size, mc.player.getX(), mc.player.getZ(), zoom, angle, false);

        // Стороны света на рамке.
        String[] letters = {"С", "В", "Ю", "З"};
        float midX = left + size / 2f;
        float midY = top + size / 2f;
        float reach = size / 2f;
        for (int i = 0; i < 4; i++) {
            double a = angle + i * Math.PI / 2;
            double x = Math.sin(a);
            double y = -Math.cos(a);
            double k = reach / Math.max(Math.abs(x), Math.abs(y));
            g.centeredText(mc.font, letters[i], (int) Math.round(midX + x * k), (int) Math.round(midY + y * k) - 4,
                    i == 0 ? 0xFFFF5555 : 0xFFFFFFFF);
        }

        Component coords = Component.translatable("rumap.coords", mc.player.getBlockX(), mc.player.getBlockZ());
        // Мелкий шрифт: на один экранный пиксель меньше обычного, чтобы буквы не искажались.
        double guiScale = mc.getWindow().getGuiScale();
        float textScale = guiScale > 1 ? (float) ((guiScale - 1) / guiScale) : 1f;
        float textX = Math.max(midX, mc.font.width(coords) * textScale / 2 + 2);
        g.pose().pushMatrix();
        g.pose().translate(textX, top + size + border + 6);
        g.pose().scale(textScale, textScale);
        g.centeredText(mc.font, coords, 0, 0, 0xFFFFFFFF);
        g.pose().popMatrix();
    }

    /** Значки меток прямо в мире: имя и расстояние. */
    private void renderWorldMarkers(GuiGraphicsExtractor g, Minecraft mc) {
        var camera = mc.gameRenderer.mainCamera();
        Vec3 eye = camera.position();
        var forward = camera.forwardVector();
        for (Waypoint w : data.waypoints) {
            if (!w.visible) continue;
            Vec3 target = new Vec3(w.x + 0.5, w.y + 1.0, w.z + 0.5);
            Vec3 to = target.subtract(eye);
            if (to.x * forward.x() + to.y * forward.y() + to.z * forward.z() <= 0.1) continue; // за спиной
            Vec3 ndc = mc.gameRenderer.projectPointToScreen(target);
            if (Math.abs(ndc.x) > 1 || Math.abs(ndc.y) > 1) continue;
            int x = (int) ((ndc.x + 1) / 2 * g.guiWidth());
            int y = (int) ((1 - ndc.y) / 2 * g.guiHeight());
            g.fill(x - 3, y - 3, x + 3, y + 3, 0xFF000000);
            g.fill(x - 2, y - 2, x + 2, y + 2, w.argb());
            g.centeredText(mc.font, w.name + " (" + (int) to.length() + " м)", x, y - 14, w.argb());
        }
    }
}
