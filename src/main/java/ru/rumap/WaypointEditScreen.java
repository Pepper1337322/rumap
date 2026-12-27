package ru.rumap;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class WaypointEditScreen extends Screen {
    private final Screen parent;
    private final MapData data;
    private final int x, y, z;
    private EditBox name;
    private String text;
    private int color = 0;

    public WaypointEditScreen(Screen parent, MapData data, int x, int y, int z) {
        super(Component.translatable("rumap.new"));
        this.parent = parent;
        this.data = data;
        this.x = x;
        this.y = y;
        this.z = z;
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
    }

    private Component colorLabel() {
        return Component.translatable("rumap.color", Component.translatable("rumap.color." + color));
    }

    private void save() {
        Waypoint w = new Waypoint();
        w.name = text.isBlank() ? Component.translatable("rumap.new").getString() : text.trim();
        w.x = x;
        w.y = y;
        w.z = z;
        w.color = color;
        data.waypoints.add(w);
        data.saveWaypoints();
        onClose();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        g.drawCenteredString(font, title, width / 2, height / 2 - 60, 0xFFFFFFFF);
        g.drawCenteredString(font, "X: " + x + "  Y: " + y + "  Z: " + z, width / 2, height / 2 - 46, 0xFFAAAAAA);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 257 || keyCode == 335) { // Enter
            save();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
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
