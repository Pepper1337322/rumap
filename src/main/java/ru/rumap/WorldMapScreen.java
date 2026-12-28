package ru.rumap;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;

/** Карта на весь экран. */
public class WorldMapScreen extends Screen {
    private final MapData data;
    private double centerX, centerZ;
    private double scale = 1.0;
    private boolean centered = false;
    private double cursorX, cursorY;
    private boolean dragging = false; // ЛКМ нажата именно на карте

    public WorldMapScreen(MapData data) {
        super(Component.translatable("rumap.title"));
        this.data = data;
    }

    @Override
    protected void init() {
        dragging = false;
        if (!centered) {
            centerX = minecraft.player.getX();
            centerZ = minecraft.player.getZ();
            centered = true;
        }
        int y = height - 26;
        int x = width / 2 - 194;
        button("rumap.waypoints", x, y, b -> minecraft.gui.setScreen(new WaypointListScreen(this, data)));
        button("rumap.settings", x + 78, y, b -> minecraft.gui.setScreen(new SettingsScreen(this)));
        button("rumap.to_player", x + 156, y, b -> {
            centerX = minecraft.player.getX();
            centerZ = minecraft.player.getZ();
        });
        Button toSpawn = button("rumap.to_spawn", x + 234, y, b -> {
            BlockPos spawn = minecraft.level.getRespawnData().pos();
            centerX = spawn.getX();
            centerZ = spawn.getZ();
        });
        toSpawn.active = minecraft.level.dimension() == Level.OVERWORLD;
        button("rumap.close", x + 312, y, b -> onClose());
    }

    private Button button(String key, int x, int y, Button.OnPress action) {
        return addRenderableWidget(Button.builder(Component.translatable(key), action).bounds(x, y, 76, 20).build());
    }

    /** Метка под курсором или null. */
    private Waypoint waypointAt(double mouseX, double mouseY) {
        for (Waypoint w : data.waypoints) {
            double sx = width / 2.0 + (w.x + 0.5 - centerX) * scale;
            double sy = height / 2.0 + (w.z + 0.5 - centerZ) * scale;
            if (w.visible && Math.abs(sx - mouseX) <= 6 && Math.abs(sy - mouseY) <= 6) return w;
        }
        return null;
    }

    private int worldX(double mouseX) {
        return (int) Math.floor(centerX + (mouseX - width / 2.0) / scale);
    }

    private int worldZ(double mouseY) {
        return (int) Math.floor(centerZ + (mouseY - height / 2.0) / scale);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        MapRenderer.draw(g, data, 0, 0, width, height, centerX, centerZ, scale, 0f, true);
        g.fill(0, 0, width, 30, 0xB0000000);
        g.fill(0, height - 32, width, height, 0xB0000000);
        g.centeredText(font, Component.translatable("rumap.help"), width / 2, 6, 0xFFAAAAAA);
        g.centeredText(font, Component.translatable("rumap.help2"), width / 2, 18, 0xFFAAAAAA);
        g.text(font, Component.translatable("rumap.coords", worldX(cursorX), worldZ(cursorY)),
                6, height - 44, 0xFFFFFFFF);
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        cursorX = mouseX;
        cursorY = mouseY;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        if (event.isLeftMouse()) {
            dragging = true;
            return true;
        }
        if (event.isRightMouse() && event.y() > 30 && event.y() < height - 32) {
            Waypoint existing = waypointAt(event.x(), event.y());
            if (existing != null) {
                minecraft.gui.setScreen(new WaypointEditScreen(this, data, existing));
                return true;
            }
            int x = worldX(event.x());
            int z = worldZ(event.y());
            int y = minecraft.player.getBlockY();
            if (minecraft.level.hasChunk(x >> 4, z >> 4) && !minecraft.level.dimensionType().hasCeiling()) {
                y = minecraft.level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
            }
            minecraft.gui.setScreen(new WaypointEditScreen(this, data, x, y, z));
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (event.isLeftMouse()) dragging = false;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (dragging && event.isLeftMouse()) {
            cursorX = event.x();
            cursorY = event.y();
            centerX -= dragX / scale;
            centerZ -= dragY / scale;
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY == 0) return false;
        scale = Math.max(0.25, Math.min(8.0, scale * (scrollY > 0 ? 1.25 : 0.8)));
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (RuMap.mapKey.matches(event)) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
