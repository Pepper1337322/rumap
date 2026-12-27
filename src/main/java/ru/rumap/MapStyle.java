package ru.rumap;

import net.minecraft.world.level.material.MapColor;

/** Превращает сырые данные о местности в цвет пикселя выбранного стиля. */
public final class MapStyle {
    private MapStyle() {}

    public static int encode(int colorId, int y, int depth) {
        int h = Math.max(0, Math.min(4095, y + 2048));
        return 0xFF000000 | (colorId << 16) | ((h & 0xFF) << 8) | ((h >> 8) << 4) | Math.min(15, depth);
    }

    private static int colorId(int raw) { return (raw >> 16) & 0xFF; }
    private static int height(int raw) { return (((raw >> 4) & 0xF) << 8 | ((raw >> 8) & 0xFF)) - 2048; }
    private static int depth(int raw) { return raw & 0xF; }

    /** north и west равны 0, если соседний блок ещё не изучен. */
    public static int color(int style, int raw, int north, int west) {
        if (raw == 0) return 0;
        int y = height(raw);
        int ny = north == 0 ? y : height(north);
        int wy = west == 0 ? y : height(west);
        MapColor map = MapColor.byId(colorId(raw));
        boolean water = map == MapColor.WATER;
        return switch (style) {
            case 1 -> classic(map, water, y, ny, depth(raw));
            case 2 -> parchment(map, water, y, ny, wy, north, west);
            default -> relief(map, water, y, ny, wy, depth(raw));
        };
    }

    private static int classic(MapColor map, boolean water, int y, int ny, int depth) {
        double f = 220 / 255.0;
        if (water) f = depth <= 2 ? 1.0 : depth <= 6 ? 220 / 255.0 : 180 / 255.0;
        else if (y > ny) f = 1.0;
        else if (y < ny) f = 180 / 255.0;
        return shade(map.col, f);
    }

    private static int relief(MapColor map, boolean water, int y, int ny, int wy, int depth) {
        int base = map.col;
        if (map == MapColor.GRASS) base = 0x6FA044;
        else if (map == MapColor.PLANT) base = 0x3F7A32;
        else if (map == MapColor.SAND) base = 0xDCCB92;
        else if (map == MapColor.STONE) base = 0x8A8A8A;
        else if (map == MapColor.SNOW) base = 0xF2F6F8;
        else if (map == MapColor.DIRT) base = 0x8F6A47;
        if (water) {
            return 0xFF000000 | mix(0x4FA3D9, 0x1B3F7A, Math.min(1.0, depth / 10.0));
        }
        // Свет падает с северо-запада, высокие места чуть светлее.
        double f = 1.0 + (y - ny) * 0.13 + (y - wy) * 0.09 + (y - 64) * 0.0025;
        return shade(base, Math.max(0.6, Math.min(1.3, f)));
    }

    private static int parchment(MapColor map, boolean water, int y, int ny, int wy, int north, int west) {
        boolean coast = (north != 0 && (colorId(north) == MapColor.WATER.id) != water)
                || (west != 0 && (colorId(west) == MapColor.WATER.id) != water);
        if (coast) return 0xFF5A4028;
        if (water) return 0xFFA9B4A4;
        int c = map.col;
        double light = (((c >> 16) & 0xFF) * 0.3 + ((c >> 8) & 0xFF) * 0.59 + (c & 0xFF) * 0.11) / 255.0;
        int rgb = mix(0x9C7A4C, 0xEAD9AE, light);
        // Линии высот через каждые 8 блоков.
        boolean contour = Math.floorDiv(y, 8) != Math.floorDiv(ny, 8) || Math.floorDiv(y, 8) != Math.floorDiv(wy, 8);
        return shade(rgb, contour ? 0.72 : 1.0);
    }

    private static int shade(int rgb, double f) {
        int r = (int) Math.min(255, ((rgb >> 16) & 0xFF) * f);
        int g = (int) Math.min(255, ((rgb >> 8) & 0xFF) * f);
        int b = (int) Math.min(255, (rgb & 0xFF) * f);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    private static int mix(int a, int b, double t) {
        int r = (int) (((a >> 16) & 0xFF) * (1 - t) + ((b >> 16) & 0xFF) * t);
        int g = (int) (((a >> 8) & 0xFF) * (1 - t) + ((b >> 8) & 0xFF) * t);
        int bl = (int) ((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
        return r << 16 | g << 8 | bl;
    }
}
