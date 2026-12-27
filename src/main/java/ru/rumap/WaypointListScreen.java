package ru.rumap;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class WaypointListScreen extends Screen {
    private final Screen parent;
    private final MapData data;
    private int page = 0;

    public WaypointListScreen(Screen parent, MapData data) {
        super(Component.translatable("rumap.waypoints"));
        this.parent = parent;
        this.data = data;
    }

    private int perPage() {
        return Math.max(1, (height - 80) / 24);
    }

    @Override
    protected void init() {
        int pages = Math.max(1, (data.waypoints.size() + perPage() - 1) / perPage());
        page = Math.max(0, Math.min(page, pages - 1));

        for (int i = 0; i < perPage() && page * perPage() + i < data.waypoints.size(); i++) {
            Waypoint w = data.waypoints.get(page * perPage() + i);
            int y = 32 + i * 24;
            add(Component.translatable(w.visible ? "rumap.show" : "rumap.hide"), width / 2 + 40, y, 70, () -> {
                w.visible = !w.visible;
                changed();
            });
            add(Component.translatable("rumap.delete"), width / 2 + 114, y, 60, () -> {
                data.waypoints.remove(w);
                changed();
            });
        }

        add(Component.literal("<"), width / 2 - 90, height - 28, 30, () -> {
            page--;
            rebuildWidgets();
        });
        add(Component.translatable("rumap.back"), width / 2 - 50, height - 28, 100, this::onClose);
        add(Component.literal(">"), width / 2 + 60, height - 28, 30, () -> {
            page++;
            rebuildWidgets();
        });
    }

    private void add(Component label, int x, int y, int w, Runnable action) {
        addRenderableWidget(Button.builder(label, b -> action.run()).bounds(x, y, w, 20).build());
    }

    private void changed() {
        data.saveWaypoints();
        rebuildWidgets();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        g.drawCenteredString(font, title, width / 2, 12, 0xFFFFFFFF);
        if (data.waypoints.isEmpty()) {
            g.drawCenteredString(font, Component.translatable("rumap.empty"), width / 2, 50, 0xFFAAAAAA);
        }
        for (int i = 0; i < perPage() && page * perPage() + i < data.waypoints.size(); i++) {
            Waypoint w = data.waypoints.get(page * perPage() + i);
            String line = w.name + " (" + w.x + ", " + w.y + ", " + w.z + ")";
            g.drawString(font, font.plainSubstrByWidth(line, 210), width / 2 - 176, 38 + i * 24, w.argb());
        }
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
