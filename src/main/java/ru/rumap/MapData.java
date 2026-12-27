package ru.rumap;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Изученная местность и метки одного измерения одного мира. */
public class MapData {
    public static final int SIZE = 256;

    public static class Region {
        final NativeImage image;
        final DynamicTexture texture;
        final ResourceLocation id;
        boolean needsUpload = true;
        boolean needsSave = false;

        Region(NativeImage image, ResourceLocation id) {
            this.image = image;
            this.id = id;
            this.texture = new DynamicTexture(image);
            Minecraft.getInstance().getTextureManager().register(id, texture);
        }
    }

    private static int counter = 0;

    public final String key;
    private final Path dir;
    private final Map<Long, Region> regions = new HashMap<>();
    private final Set<Long> missing = new HashSet<>();
    public final List<Waypoint> waypoints = new ArrayList<>();

    public MapData(String key) {
        this.key = key;
        this.dir = Minecraft.getInstance().gameDirectory.toPath().resolve("rumap").resolve(key);
        loadWaypoints();
    }

    public static String currentKey(Minecraft mc) {
        String world = "unknown";
        if (mc.getSingleplayerServer() != null) {
            Path root = mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
            world = "sp_" + root.getFileName();
        } else if (mc.getCurrentServer() != null) {
            world = "mp_" + mc.getCurrentServer().ip;
        }
        return safe(world) + "/" + safe(mc.level.dimension().location().toString());
    }

    private static String safe(String s) {
        return s.replaceAll("[^\\p{L}\\p{N}._-]", "_");
    }

    private static long pack(int rx, int rz) {
        return ((long) rx << 32) | (rz & 0xFFFFFFFFL);
    }

    /** rx, rz: координаты участка 256x256 блоков. */
    public Region region(int rx, int rz, boolean create) {
        long k = pack(rx, rz);
        Region r = regions.get(k);
        if (r != null) return r;

        NativeImage image = null;
        if (!missing.contains(k)) {
            Path file = dir.resolve(rx + "_" + rz + ".png");
            if (Files.exists(file)) {
                try (InputStream in = Files.newInputStream(file)) {
                    image = NativeImage.read(in);
                } catch (IOException e) {
                    System.err.println("[rumap] не удалось прочитать " + file + ": " + e);
                }
            }
            if (image == null) missing.add(k);
        }
        if (image == null) {
            if (!create) return null;
            image = new NativeImage(SIZE, SIZE, true);
        }
        r = new Region(image, ResourceLocation.fromNamespaceAndPath("rumap", "region/" + (counter++)));
        regions.put(k, r);
        missing.remove(k);
        return r;
    }

    public void setPixel(int x, int z, int abgr) {
        Region r = region(Math.floorDiv(x, SIZE), Math.floorDiv(z, SIZE), true);
        int px = Math.floorMod(x, SIZE);
        int pz = Math.floorMod(z, SIZE);
        if (r.image.getPixelRGBA(px, pz) != abgr) {
            r.image.setPixelRGBA(px, pz, abgr);
            r.needsUpload = true;
            r.needsSave = true;
        }
    }

    public void save() {
        try {
            Files.createDirectories(dir);
            for (Map.Entry<Long, Region> e : regions.entrySet()) {
                Region r = e.getValue();
                if (!r.needsSave) continue;
                int rx = (int) (e.getKey() >> 32);
                int rz = e.getKey().intValue();
                r.image.writeToFile(dir.resolve(rx + "_" + rz + ".png"));
                r.needsSave = false;
            }
        } catch (IOException e) {
            System.err.println("[rumap] не удалось сохранить карту: " + e);
        }
    }

    public void close() {
        save();
        for (Region r : regions.values()) {
            Minecraft.getInstance().getTextureManager().release(r.id);
        }
        regions.clear();
    }

    private void loadWaypoints() {
        Path file = dir.resolve("waypoints.json");
        if (!Files.exists(file)) return;
        try {
            String json = Files.readString(file, StandardCharsets.UTF_8);
            List<Waypoint> list = new Gson().fromJson(json, new TypeToken<List<Waypoint>>() {}.getType());
            if (list != null) waypoints.addAll(list);
        } catch (Exception e) {
            System.err.println("[rumap] не удалось прочитать метки: " + e);
        }
    }

    public void saveWaypoints() {
        try {
            Files.createDirectories(dir);
            Files.writeString(dir.resolve("waypoints.json"), new Gson().toJson(waypoints), StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.err.println("[rumap] не удалось сохранить метки: " + e);
        }
    }
}
