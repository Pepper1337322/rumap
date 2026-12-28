package ru.rumap;

import net.minecraft.world.level.material.MapColor;

/** Превращает сырые данные о местности в цвета выбранного стиля. */
public final class MapStyle {
    private MapStyle() {}

    public static final int CARTOON = 0, SMOOTH = 1, CLASSIC = 2, PARCHMENT = 3;

    /** Даёт сырое значение блока по мировым координатам, 0: ещё не изучен. */
    public interface Source {
        int raw(int x, int z);
    }

    public static int encode(int colorId, int y, int depth) {
        int h = Math.max(0, Math.min(4095, y + 2048));
        return 0xFF000000 | (colorId << 16) | ((h & 0xFF) << 8) | ((h >> 8) << 4) | Math.min(15, depth);
    }

    private static int colorId(int raw) { return (raw >> 16) & 0xFF; }
    private static int height(int raw) { return (((raw >> 4) & 0xF) << 8 | ((raw >> 8) & 0xFF)) - 2048; }
    private static int depth(int raw) { return raw & 0xF; }

    /** Пикселей на сторону одного блока. */
    public static final int DETAIL = 4;

    /** Заполняет out (DETAIL x DETAIL, построчно) пикселями одного блока. */
    public static void paint(int style, Source src, int x, int z, int[] out) {
        int raw = src.raw(x, z);
        if (raw == 0) {
            java.util.Arrays.fill(out, 0);
            return;
        }
        if (style == CLASSIC || style == PARCHMENT) {
            int north = src.raw(x, z - 1);
            int west = src.raw(x - 1, z);
            java.util.Arrays.fill(out, style == CLASSIC ? classic(raw, north) : parchment(raw, north, west));
            return;
        }
        // Мягкие стили: убираем одиночные пятна и скругляем углы между цветами.
        int p = smoothId(src, x, z);
        int a = smoothId(src, x, z - 1), b = smoothId(src, x + 1, z);
        int c = smoothId(src, x - 1, z), d = smoothId(src, x, z + 1);
        a = a < 0 ? p : a;
        b = b < 0 ? p : b;
        c = c < 0 ? p : c;
        d = d < 0 ? p : d;
        java.util.Arrays.fill(out, soft(style, src, x, z, p));
        int e = DETAIL - 1;
        if (c == a && c != d && a != b) corner(out, 0, 0, 1, 1, soft(style, src, x, z, a));
        if (a == b && a != c && b != d) corner(out, e, 0, -1, 1, soft(style, src, x, z, b));
        if (d == c && d != b && c != a) corner(out, 0, e, 1, -1, soft(style, src, x, z, c));
        if (b == d && b != a && d != c) corner(out, e, e, -1, -1, soft(style, src, x, z, d));
        if (p != MapColor.WATER.id) {
            // Обрыв: тёмная нижняя кромка, чтобы холмы и деревья читались чётче.
            int south = src.raw(x, z + 1);
            if (south != 0 && height(raw) - height(south) >= 2) {
                double dark = style == CARTOON ? 0.62 : 0.75;
                for (int i = DETAIL * e; i < DETAIL * DETAIL; i++) out[i] = shade(out[i], dark);
            }
        }
    }

    /** Красит треугольник из трёх пикселей в углу блока. */
    private static void corner(int[] out, int px, int py, int stepX, int stepY, int color) {
        out[py * DETAIL + px] = color;
        out[py * DETAIL + px + stepX] = color;
        out[(py + stepY) * DETAIL + px] = color;
    }

    /** Самый частый цвет в квадрате 3x3, или -1 для неизученного блока. */
    private static int smoothId(Source src, int x, int z) {
        int raw = src.raw(x, z);
        if (raw == 0) return -1;
        int own = colorId(raw);
        int[] ids = new int[9];
        int n = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int r = src.raw(x + dx, z + dz);
                if (r != 0) ids[n++] = colorId(r);
            }
        }
        int best = own, bestCount = 0, ownCount = 0;
        for (int i = 0; i < n; i++) {
            int count = 0;
            for (int j = 0; j < n; j++) if (ids[j] == ids[i]) count++;
            if (ids[i] == own) ownCount = count;
            if (count > bestCount) {
                best = ids[i];
                bestCount = count;
            }
        }
        // Меняем цвет только у одиночек, чтобы не пропадали тропинки и реки.
        return ownCount <= 2 && bestCount >= 5 ? best : own;
    }

    private static int soft(int style, Source src, int x, int z, int id) {
        boolean cartoon = style == CARTOON;
        MapColor map = MapColor.byId(id);
        int raw = src.raw(x, z);
        if (map == MapColor.WATER) {
            int sum = 0, n = 0;
            boolean coast = false;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    int r = src.raw(x + dx, z + dz);
                    if (r == 0) continue;
                    sum += depth(r);
                    n++;
                    if (colorId(r) != MapColor.WATER.id) coast = true;
                }
            }
            double depth = n == 0 ? 0 : (double) sum / n;
            if (cartoon) {
                if (coast) return 0xFFBDEBFF; // белая пена у берега
                return depth > 5 ? 0xFF3A8FDB : 0xFF55B8F2;
            }
            return 0xFF000000 | mix(0x5AA7D6, 0x23508C, Math.min(1.0, depth / 12.0));
        }

        int base = map.col;
        if (map == MapColor.GRASS) base = cartoon ? 0x92D454 : 0x79A854;
        else if (map == MapColor.PLANT) base = cartoon ? 0x4EA83D : 0x487F3A;
        else if (map == MapColor.SAND) base = cartoon ? 0xFFE59C : 0xD9CA95;
        else if (map == MapColor.STONE) base = cartoon ? 0xB6BAC4 : 0x90908E;
        else if (map == MapColor.SNOW) base = cartoon ? 0xFFFFFF : 0xEEF2F4;
        else if (map == MapColor.DIRT) base = cartoon ? 0xCB905A : 0x927053;
        else if (map == MapColor.WOOD) base = cartoon ? 0xC08A4C : 0x8E7047;
        else if (map == MapColor.ICE) base = cartoon ? 0xC2E8FF : 0xA8C8E8;

        // Наклон считаем по нескольким соседям, поэтому тени получаются плавными.
        int y = height(raw);
        double slope = 0;
        for (int i = 1; i <= 2; i++) {
            int r = src.raw(x - i, z - i);
            if (r != 0) slope += (double) (y - height(r)) / i;
        }
        double f;
        if (cartoon) {
            f = slope > 1.2 ? 1.12 : slope < -1.2 ? 0.82 : 1.0; // три ровных тона
        } else {
            f = Math.max(0.75, Math.min(1.2, 1.0 + slope * 0.06 + (y - 64) * 0.0018));
        }
        return shade(base, f);
    }

    private static int classic(int raw, int north) {
        MapColor map = MapColor.byId(colorId(raw));
        int y = height(raw);
        int ny = north == 0 ? y : height(north);
        double f = 220 / 255.0;
        if (map == MapColor.WATER) f = depth(raw) <= 2 ? 1.0 : depth(raw) <= 6 ? 220 / 255.0 : 180 / 255.0;
        else if (y > ny) f = 1.0;
        else if (y < ny) f = 180 / 255.0;
        return shade(map.col, f);
    }

    private static int parchment(int raw, int north, int west) {
        boolean water = colorId(raw) == MapColor.WATER.id;
        boolean coast = (north != 0 && (colorId(north) == MapColor.WATER.id) != water)
                || (west != 0 && (colorId(west) == MapColor.WATER.id) != water);
        if (coast) return 0xFF5A4028;
        if (water) return 0xFFA9B4A4;
        int c = MapColor.byId(colorId(raw)).col;
        double light = (((c >> 16) & 0xFF) * 0.3 + ((c >> 8) & 0xFF) * 0.59 + (c & 0xFF) * 0.11) / 255.0;
        int level = Math.floorDiv(height(raw), 8);
        // Линии высот через каждые 8 блоков.
        boolean contour = (north != 0 && level != Math.floorDiv(height(north), 8))
                || (west != 0 && level != Math.floorDiv(height(west), 8));
        return shade(mix(0x9C7A4C, 0xEAD9AE, light), contour ? 0.72 : 1.0);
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
