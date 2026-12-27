package ru.rumap;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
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
        final NativeImage raw;    // данные о местности, сохраняются на диск
        final NativeImage image;  // то, что видно на экране
        final TextureResources texture;
        final Identifier id;
        int style = -1;
        boolean needsUpload = true;
        boolean needsSave = false;

        Region(NativeImage raw, Identifier id) {
            this.raw = raw;
            this.image = new NativeImage(SIZE, SIZE, true);
            this.id = id;
            var device = RenderSystem.getDevice();
            // 5 = копирование в текстуру + чтение шейдером (как у ванильных карт)
            GpuTexture gpu = device.createTexture(() -> id.toString(), 5, GpuFormat.RGBA8_UNORM, SIZE, SIZE, 1, 1);
            this.texture = new TextureResources(gpu, device.createTextureView(gpu),
                    RenderSystem.getSamplerCache().getRepeat(FilterMode.NEAREST));
            Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(texture));
        }

        void close() {
            Minecraft.getInstance().getTextureManager().release(id);
            texture.close();
            image.close();
            raw.close();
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
        return safe(world) + "/" + safe(mc.level.dimension().identifier().toString());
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
            Path file = dir.resolve("v2").resolve(rx + "_" + rz + ".png");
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
        r = new Region(image, Identifier.fromNamespaceAndPath("rumap", "region/" + (counter++)));
        regions.put(k, r);
        missing.remove(k);
        return r;
    }

    private int rawAt(int x, int z) {
        Region r = regions.get(pack(Math.floorDiv(x, SIZE), Math.floorDiv(z, SIZE)));
        return r == null ? 0 : r.raw.getPixel(Math.floorMod(x, SIZE), Math.floorMod(z, SIZE));
    }

    private void repaint(int x, int z) {
        Region r = regions.get(pack(Math.floorDiv(x, SIZE), Math.floorDiv(z, SIZE)));
        if (r == null) return;
        int color = MapStyle.color(Settings.get().style, rawAt(x, z), rawAt(x, z - 1), rawAt(x - 1, z));
        r.image.setPixel(Math.floorMod(x, SIZE), Math.floorMod(z, SIZE), color);
        r.needsUpload = true;
    }

    public void set(int x, int z, int value) {
        Region r = region(Math.floorDiv(x, SIZE), Math.floorDiv(z, SIZE), true);
        int px = Math.floorMod(x, SIZE);
        int pz = Math.floorMod(z, SIZE);
        if (r.raw.getPixel(px, pz) != value) {
            r.raw.setPixel(px, pz, value);
            r.needsSave = true;
            repaint(x, z);
            repaint(x, z + 1);
            repaint(x + 1, z);
        }
    }

    /** Перед отрисовкой: перекрашивает участок при смене стиля и отправляет его в видеокарту. */
    public void prepare(Region r, int rx, int rz) {
        int style = Settings.get().style;
        if (r.style != style) {
            r.style = style;
            for (int x = 0; x < SIZE; x++) {
                for (int z = 0; z < SIZE; z++) repaint(rx * SIZE + x, rz * SIZE + z);
            }
        }
        if (r.needsUpload) {
            r.image.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), r.texture.texture());
            r.needsUpload = false;
        }
    }

    public void save() {
        try {
            Path tiles = dir.resolve("v2");
            Files.createDirectories(tiles);
            for (Map.Entry<Long, Region> e : regions.entrySet()) {
                Region r = e.getValue();
                if (!r.needsSave) continue;
                int rx = (int) (e.getKey() >> 32);
                int rz = e.getKey().intValue();
                r.raw.writeToFile(tiles.resolve(rx + "_" + rz + ".png"));
                r.needsSave = false;
            }
        } catch (IOException e) {
            System.err.println("[rumap] не удалось сохранить карту: " + e);
        }
    }

    public void close() {
        save();
        for (Region r : regions.values()) {
            r.close();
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
