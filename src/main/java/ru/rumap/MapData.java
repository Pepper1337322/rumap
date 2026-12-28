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
import java.util.BitSet;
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
        final BitSet dirty = new BitSet(SIZE * SIZE); // блоки, которые надо перекрасить
        int style = -1;
        long uploaded = 0;
        boolean pending = false;
        boolean needsSave = false;

        Region(NativeImage raw, Identifier id) {
            this.raw = raw;
            this.image = new NativeImage(SIZE * MapStyle.DETAIL, SIZE * MapStyle.DETAIL, true);
            this.id = id;
            var device = RenderSystem.getDevice();
            // 5 = копирование в текстуру + чтение шейдером (как у ванильных карт)
            GpuTexture gpu = device.createTexture(() -> id.toString(), 5, GpuFormat.RGBA8_UNORM, SIZE * MapStyle.DETAIL, SIZE * MapStyle.DETAIL, 1, 1);
            this.texture = new TextureResources(gpu, device.createTextureView(gpu),
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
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

    private long lastKey;
    private Region lastRegion;

    private int rawAt(int x, int z) {
        long k = pack(Math.floorDiv(x, SIZE), Math.floorDiv(z, SIZE));
        if (k != lastKey || lastRegion == null) {
            lastKey = k;
            lastRegion = regions.get(k);
        }
        Region r = lastRegion;
        return r == null ? 0 : r.raw.getPixel(Math.floorMod(x, SIZE), Math.floorMod(z, SIZE));
    }

    private void markDirty(int x, int z) {
        Region r = regions.get(pack(Math.floorDiv(x, SIZE), Math.floorDiv(z, SIZE)));
        if (r != null) r.dirty.set(Math.floorMod(z, SIZE) * SIZE + Math.floorMod(x, SIZE));
    }

    public void set(int x, int z, int value) {
        Region r = region(Math.floorDiv(x, SIZE), Math.floorDiv(z, SIZE), true);
        int px = Math.floorMod(x, SIZE);
        int pz = Math.floorMod(z, SIZE);
        if (r.raw.getPixel(px, pz) != value) {
            r.raw.setPixel(px, pz, value);
            r.needsSave = true;
            // Цвет соседей тоже зависит от этого блока.
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) markDirty(x + dx, z + dz);
            }
        }
    }

    private static final int BUDGET = 6000; // блоков за кадр, чтобы игра не подвисала
    private int budget = BUDGET;

    /** Вызывается один раз перед отрисовкой карты. */
    public void newFrame() {
        budget = BUDGET;
    }

    /** Перед отрисовкой: перекрашивает изменившиеся блоки и отправляет участок в видеокарту. */
    public void prepare(Region r, int rx, int rz) {
        int style = Settings.get().style;
        if (r.style != style) {
            r.style = style;
            r.dirty.set(0, SIZE * SIZE);
        }
        final int d = MapStyle.DETAIL;
        int[] out = new int[d * d];
        for (int i = r.dirty.nextSetBit(0); i >= 0 && budget > 0; i = r.dirty.nextSetBit(i + 1)) {
            int x = i % SIZE;
            int z = i / SIZE;
            MapStyle.paint(style, this::rawAt, rx * SIZE + x, rz * SIZE + z, out);
            for (int k = 0; k < d * d; k++) r.image.setPixel(x * d + k % d, z * d + k / d, out[k]);
            r.dirty.clear(i);
            r.pending = true;
            budget--;
        }
        // Текстура большая, поэтому отправляем её не чаще нескольких раз в секунду.
        long now = System.currentTimeMillis();
        if (r.pending && now - r.uploaded >= 200) {
            r.image.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), r.texture.texture());
            r.uploaded = now;
            r.pending = false;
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
        lastRegion = null;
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
