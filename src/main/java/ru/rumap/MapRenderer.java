package ru.rumap;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;

public final class MapRenderer {
    private MapRenderer() {}

    /**
     * Рисует карту в прямоугольнике. centerX/centerZ: блок в середине, scale: пикселей на блок,
     * angle: поворот карты в радианах (по часовой стрелке).
     */
    public static void draw(GuiGraphicsExtractor g, MapData data, int left, int top, int width, int height,
                            double centerX, double centerZ, double scale, float angle, boolean labels) {
        Minecraft mc = Minecraft.getInstance();
        float midX = left + width / 2f;
        float midY = top + height / 2f;
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);

        g.fill(left, top, left + width, top + height, 0xFF151515);
        g.enableScissor(left, top, left + width, top + height);

        double halfW = width / 2.0 / scale;
        double halfH = height / 2.0 / scale;
        if (angle != 0) halfW = halfH = Math.hypot(halfW, halfH);
        int size = MapData.SIZE;
        data.newFrame();
        int minRx = Math.floorDiv((int) Math.floor(centerX - halfW), size);
        int maxRx = Math.floorDiv((int) Math.floor(centerX + halfW), size);
        int minRz = Math.floorDiv((int) Math.floor(centerZ - halfH), size);
        int maxRz = Math.floorDiv((int) Math.floor(centerZ + halfH), size);

        for (int rx = minRx; rx <= maxRx; rx++) {
            for (int rz = minRz; rz <= maxRz; rz++) {
                MapData.Region r = data.region(rx, rz, false);
                if (r == null) continue;
                data.prepare(r, rx, rz);
                g.pose().pushMatrix();
                g.pose().translate(midX, midY);
                g.pose().rotate(angle);
                g.pose().scale((float) scale, (float) scale);
                g.pose().translate((float) (rx * (double) size - centerX), (float) (rz * (double) size - centerZ));
                g.blit(GuiPipeline.TEXTURED, r.id, 0, 0, 0f, 0f, size, size, size, size);
                g.pose().popMatrix();
            }
        }

        // Переводит координаты мира в точку на экране.
        java.util.function.BiFunction<Double, Double, double[]> screen = (wx, wz) -> {
            double dx = (wx - centerX) * scale;
            double dz = (wz - centerZ) * scale;
            return new double[] {midX + dx * cos - dz * sin, midY + dx * sin + dz * cos};
        };

        // Зона спавна: квадрат 21x21, в котором игра возрождает игрока без кровати.
        var respawn = mc.level.getRespawnData();
        if (mc.level.dimension() == Level.OVERWORLD && respawn.dimension() == Level.OVERWORLD) {
            BlockPos spawn = respawn.pos();
            double[] corner = screen.apply(spawn.getX() - 10.0, spawn.getZ() - 10.0);
            int side = Math.max(4, (int) Math.round(21 * scale));
            g.pose().pushMatrix();
            g.pose().translate((float) corner[0], (float) corner[1]);
            g.pose().rotate(angle);
            g.fill(0, 0, side, side, 0x30FFD700);
            g.outline(0, 0, side, side, 0xFFFFD700);
            g.pose().popMatrix();
            double[] p = screen.apply(spawn.getX() + 0.5, spawn.getZ() + 0.5);
            marker(g, p[0], p[1], 0xFFFFD700, null);
            if (labels) {
                // Подпись под точкой, чтобы не налезала на имена меток.
                g.centeredText(mc.font, Component.translatable("rumap.spawn"), (int) p[0], (int) p[1] + 6, 0xFFFFD700);
            }
        }

        for (Waypoint w : data.waypoints) {
            if (!w.visible) continue;
            double[] p = screen.apply(w.x + 0.5, w.z + 0.5);
            if (!labels) {
                // На миникарте далёкие метки прижимаются к краю.
                p[0] = Math.max(left + 3, Math.min(left + width - 3, p[0]));
                p[1] = Math.max(top + 3, Math.min(top + height - 3, p[1]));
            }
            marker(g, p[0], p[1], w.argb(), labels ? Component.literal(w.name) : null);
        }

        // Стрелка игрока.
        double[] me = screen.apply(mc.player.getX(), mc.player.getZ());
        g.pose().pushMatrix();
        g.pose().translate((float) me[0], (float) me[1]);
        g.pose().rotate((float) Math.toRadians(mc.player.getYRot() + 180f) + angle);
        for (int i = 0; i < 5; i++) {
            int half = (i + 1) / 2;
            g.fill(-half - 1, i - 3, half + 1, i - 2, 0xFF000000);
        }
        g.fill(-3, 2, 3, 3, 0xFF000000);
        for (int i = 0; i < 4; i++) {
            int half = i / 2 + 1;
            g.fill(-half, i - 2, half, i - 1, 0xFFFFFFFF);
        }
        g.pose().popMatrix();

        g.disableScissor();
    }

    private static void marker(GuiGraphicsExtractor g, double x, double y, int color, Component label) {
        int ix = (int) Math.round(x);
        int iy = (int) Math.round(y);
        g.fill(ix - 3, iy - 3, ix + 3, iy + 3, 0xFF000000);
        g.fill(ix - 2, iy - 2, ix + 2, iy + 2, color);
        if (label != null) {
            g.centeredText(Minecraft.getInstance().font, label, ix, iy - 13, color);
        }
    }
}
