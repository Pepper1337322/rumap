package ru.rumap;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;

public final class MapRenderer {
    private MapRenderer() {}

    /**
     * Рисует карту в прямоугольнике. centerX/centerZ: блок в середине, scale: пикселей на блок.
     */
    public static void draw(GuiGraphics g, MapData data, int left, int top, int width, int height,
                            double centerX, double centerZ, double scale, boolean labels) {
        Minecraft mc = Minecraft.getInstance();
        float midX = left + width / 2f;
        float midY = top + height / 2f;

        g.fill(left, top, left + width, top + height, 0xFF151515);
        g.enableScissor(left, top, left + width, top + height);

        double halfW = width / 2.0 / scale;
        double halfH = height / 2.0 / scale;
        int size = MapData.SIZE;
        int minRx = Math.floorDiv((int) Math.floor(centerX - halfW), size);
        int maxRx = Math.floorDiv((int) Math.floor(centerX + halfW), size);
        int minRz = Math.floorDiv((int) Math.floor(centerZ - halfH), size);
        int maxRz = Math.floorDiv((int) Math.floor(centerZ + halfH), size);

        for (int rx = minRx; rx <= maxRx; rx++) {
            for (int rz = minRz; rz <= maxRz; rz++) {
                MapData.Region r = data.region(rx, rz, false);
                if (r == null) continue;
                if (r.needsUpload) {
                    r.texture.upload();
                    r.needsUpload = false;
                }
                g.pose().pushPose();
                g.pose().translate(midX, midY, 0);
                g.pose().scale((float) scale, (float) scale, 1);
                g.pose().translate((float) (rx * (double) size - centerX), (float) (rz * (double) size - centerZ), 0);
                RenderSystem.enableBlend();
                g.blit(r.id, 0, 0, 0f, 0f, size, size, size, size);
                g.pose().popPose();
            }
        }

        // Точка спавна и её чанк (только в обычном мире).
        if (mc.level.dimension() == Level.OVERWORLD) {
            BlockPos spawn = mc.level.getSharedSpawnPos();
            double chunkX = (spawn.getX() >> 4) * 16;
            double chunkZ = (spawn.getZ() >> 4) * 16;
            int x1 = (int) Math.round(midX + (chunkX - centerX) * scale);
            int y1 = (int) Math.round(midY + (chunkZ - centerZ) * scale);
            int side = Math.max(4, (int) Math.round(16 * scale));
            g.renderOutline(x1, y1, side, side, 0xFFFFD700);
            marker(g, midX + (spawn.getX() + 0.5 - centerX) * scale, midY + (spawn.getZ() + 0.5 - centerZ) * scale,
                    0xFFFFD700, labels ? Component.translatable("rumap.spawn") : null);
        }

        for (Waypoint w : data.waypoints) {
            if (!w.visible) continue;
            double sx = midX + (w.x + 0.5 - centerX) * scale;
            double sy = midY + (w.z + 0.5 - centerZ) * scale;
            if (!labels) {
                // На миникарте далёкие метки прижимаются к краю.
                sx = Math.max(left + 3, Math.min(left + width - 3, sx));
                sy = Math.max(top + 3, Math.min(top + height - 3, sy));
            }
            marker(g, sx, sy, w.argb(), labels ? Component.literal(w.name) : null);
        }

        // Стрелка игрока.
        g.pose().pushPose();
        g.pose().translate((float) (midX + (mc.player.getX() - centerX) * scale),
                (float) (midY + (mc.player.getZ() - centerZ) * scale), 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees(mc.player.getYRot() + 180f));
        for (int i = 0; i < 8; i++) {
            int half = i / 2 + 1;
            g.fill(-half - 1, i - 5, half + 1, i - 4, 0xFF000000);
            g.fill(-half, i - 5, half, i - 4, 0xFFFFFFFF);
        }
        g.pose().popPose();

        g.disableScissor();
    }

    private static void marker(GuiGraphics g, double x, double y, int color, Component label) {
        int ix = (int) Math.round(x);
        int iy = (int) Math.round(y);
        g.fill(ix - 3, iy - 3, ix + 3, iy + 3, 0xFF000000);
        g.fill(ix - 2, iy - 2, ix + 2, iy + 2, color);
        if (label != null) {
            g.drawCenteredString(Minecraft.getInstance().font, label, ix, iy - 13, color);
        }
    }
}
