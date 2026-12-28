package ru.rumap;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.function.Supplier;

public class SettingsScreen extends Screen {
    private final Screen parent;

    public SettingsScreen(Screen parent) {
        super(Component.translatable("rumap.settings"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        Settings s = Settings.get();
        int y = height / 2 - 60;
        option(y, () -> Component.translatable("rumap.set.size", Component.translatable("rumap.size." + s.size)),
                () -> s.size = (s.size + 1) % Settings.SIZES.length);
        option(y + 24, () -> Component.translatable("rumap.set.style", Component.translatable("rumap.style." + s.style)),
                () -> s.style = (s.style + 1) % Settings.STYLES);
        option(y + 48, () -> Component.translatable("rumap.set.rotate", onOff(s.rotate)), () -> s.rotate = !s.rotate);
        option(y + 72, () -> Component.translatable("rumap.set.markers", onOff(s.worldMarkers)),
                () -> s.worldMarkers = !s.worldMarkers);
        addRenderableWidget(Button.builder(Component.translatable("rumap.back"), b -> onClose())
                .bounds(width / 2 - 100, y + 108, 200, 20).build());
    }

    private static Component onOff(boolean value) {
        return Component.translatable(value ? "rumap.on" : "rumap.off");
    }

    private void option(int y, Supplier<Component> label, Runnable change) {
        addRenderableWidget(Button.builder(label.get(), b -> {
            change.run();
            Settings.get().save();
            b.setMessage(label.get());
        }).bounds(width / 2 - 100, y, 200, 20).build());
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        if (parent instanceof WorldMapScreen map) {
            if (map.width != width || map.height != height) map.init(width, height);
            map.extractBackground(g);
            g.fill(width / 2 - 112, height / 2 - 92, width / 2 + 112, height / 2 + 76, 0xD0101010);
        } else {
            super.extractBackground(g);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        super.extractRenderState(g);
        g.centeredText(font, title, width / 2, height / 2 - 82, 0xFFFFFFFF);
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
