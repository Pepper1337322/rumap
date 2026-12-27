package ru.rumap;

import com.google.gson.Gson;
import net.minecraft.client.Minecraft;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public class Settings {
    public static final int[] SIZES = {48, 60, 76};
    public static final int STYLES = 4;

    public int size = 1;          // 0 маленькая, 1 средняя, 2 большая
    public int style = 0;         // 0 мультяшный, 1 плавный, 2 классика, 3 пергамент
    public boolean rotate = true;
    public boolean worldMarkers = false;

    private static Settings instance;

    private static Path file() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("rumap").resolve("settings.json");
    }

    public static Settings get() {
        if (instance == null) {
            try {
                if (Files.exists(file())) {
                    instance = new Gson().fromJson(Files.readString(file(), StandardCharsets.UTF_8), Settings.class);
                }
            } catch (Exception e) {
                System.err.println("[rumap] не удалось прочитать настройки: " + e);
            }
            if (instance == null) instance = new Settings();
            instance.size = Math.floorMod(instance.size, SIZES.length);
            instance.style = Math.floorMod(instance.style, STYLES);
        }
        return instance;
    }

    public void save() {
        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), new Gson().toJson(this), StandardCharsets.UTF_8);
        } catch (Exception e) {
            System.err.println("[rumap] не удалось сохранить настройки: " + e);
        }
    }
}
