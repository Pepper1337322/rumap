package ru.rumap;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

public class WaypointEditScreen extends Screen {
    private final Screen parent;
    private final MapData data;
    private final int x, y, z;
    private EditBox name;
    private String text;
    private int color = 0;
    private Waypoint existing;

    public WaypointEditScreen(Screen parent, MapData data, int x, int y, int z) {
        super(Component.translatable("rumap.new"));
        this.parent = parent;
        this.data = data;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public WaypointEditScreen(Screen parent, MapData data, Waypoint existing) {
        this(parent, data, existing.x, existing.y, existing.z);
        this.existing = existing;
        this.text = existing.name;
        this.color = existing.color;
    }

    @Override
    protected void init() {
        if (text == null) {
            text = Component.translatable("rumap.default_name", data.waypoints.size() + 1).getString();
        }
        name = new EditBox(font, width / 2 - 100, height / 2 - 30, 200, 20, Component.translatable("rumap.name"));
        name.setMaxLength(32);
        name.setValue(text);
        name.setResponder(value -> text = value);
        addRenderableWidget(name);
        setInitialFocus(name);

        addRenderableWidget(Button.builder(colorLabel(), b -> {
            color = (color + 1) % Waypoint.COLORS.length;
            b.setMessage(colorLabel());
        }).bounds(width / 2 - 100, height / 2, 200, 20).build());

        addRenderableWidget(Button.builder(Component.translatable("rumap.save"), b -> save())
                .bounds(width / 2 - 100, height / 2 + 30, 98, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("rumap.cancel"), b -> onClose())
                .bounds(width / 2 + 2, height / 2 + 30, 98, 20).build());
        if (existing != null) {
            addRenderableWidget(Button.builder(Component.translatable("rumap.delete_waypoint"), b -> {
                data.waypoints.remove(existing);
                data.saveWaypoints();
                onClose();
            }).bounds(width / 2 - 100, height / 2 + 54, 200, 20).build());
        }
    }

    private Component colorLabel() {
        return Component.translatable("rumap.color", Component.translatable("rumap.color." + color));
    }

    private void save() {
        Waypoint w = existing != null ? existing : new Waypoint();
        w.name = text.isBlank() ? Component.translatable("rumap.new").getString() : text.trim();
        w.x = x;
        w.y = y;
        w.z = z;
        w.color = color;
        if (existing == null) data.waypoints.add(w);
        data.saveWaypoints();
        onClose();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        if (parent instanceof WorldMapScreen map) {
            if (map.width != width || map.height != height) map.init(width, height);
            map.extractBackground(g);
            g.fill(width / 2 - 112, height / 2 - 68, width / 2 + 112, height / 2 + 80, 0xD0101010);
        } else {
            super.extractBackground(g);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        super.extractRenderState(g);
        g.centeredText(font, title, width / 2, height / 2 - 60, 0xFFFFFFFF);
        g.centeredText(font, "X: " + x + "  Y: " + y + "  Z: " + z, width / 2, height / 2 - 46, 0xFFAAAAAA);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isConfirmation()) { // Enter
            save();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
