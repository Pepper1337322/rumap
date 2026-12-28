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
        // Цвета самого блока и соседей: сверху, справа, слева, снизу.
        int p = id(style, src, x, z);
        int a = id(style, src, x, z - 1), b = id(style, src, x + 1, z);
        int c = id(style, src, x - 1, z), d = id(style, src, x, z + 1);
        a = a < 0 ? p : a;
        b = b < 0 ? p : b;
        c = c < 0 ? p : c;
        d = d < 0 ? p : d;

        // Свет и глубина в 3x3 блоках: потом плавно переходим между ними по пикселям.
        double[][] light = new double[3][3];
        double[][] deep = new double[3][3];
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                int nx = x + i - 1, nz = z + j - 1;
                int r = src.raw(nx, nz);
                if (r == 0) r = raw;
                light[i][j] = slope(src, r, nx, nz);
                deep[i][j] = depth(r);
            }
        }

        int south = src.raw(x, z + 1);
        boolean cliff = south != 0 && height(raw) - height(south) >= 2;
        int e = DETAIL - 1;

        for (int py = 0; py < DETAIL; py++) {
            for (int px = 0; px < DETAIL; px++) {
                // Скругление углов: треугольник из трёх пикселей берёт цвет соседа.
                int color = p;
                if (px + py <= 1 && c == a && c != d && a != b) color = a;
                if ((e - px) + py <= 1 && a == b && a != c && b != d) color = b;
                if (px + (e - py) <= 1 && d == c && d != b && c != a) color = c;
                if ((e - px) + (e - py) <= 1 && b == d && b != a && d != c) color = d;

                double fx = 1 + (px + 0.5) / DETAIL - 0.5;
                double fz = 1 + (py + 0.5) / DETAIL - 0.5;
                boolean water = color == MapColor.WATER.id;
                // Тонкая линия берега: сосед за краем пикселя другой (вода или суша).
                boolean shore = (py == 0 && (a == MapColor.WATER.id) != water)
                        || (py == e && (d == MapColor.WATER.id) != water)
                        || (px == 0 && (c == MapColor.WATER.id) != water)
                        || (px == e && (b == MapColor.WATER.id) != water);
                int wx = x * DETAIL + px, wz = z * DETAIL + py;

                int rgb;
                if (style == PARCHMENT) {
                    rgb = parchment(color, water, shore, sample(light, fx, fz), grain(wx, wz));
                    if (!water && ((py == 0 && contour(src, raw, x, z - 1)) || (px == 0 && contour(src, raw, x - 1, z)))) {
                        rgb = shade(rgb, 0.7);
                    }
                } else if (water) {
                    rgb = water(style, sample(deep, fx, fz), shore, grain(wx, wz));
                } else {
                    double s = sample(light, fx, fz);
                    double f;
                    if (style == CARTOON) {
                        f = s > 1.0 ? 1.12 : s < -1.0 ? 0.82 : 1.0;
                        if (shore) f *= 0.8;
                    } else {
                        f = 1.0 + s * 0.075 + (height(raw) - 64) * 0.0018;
                        f = Math.max(0.68, Math.min(1.25, f));
                        // Лёгкая зернистость передаёт траву, листву и камень.
                        f *= 1.0 + grain(wx, wz) * (style == SMOOTH ? 0.045 : 0.025);
                    }
                    if (cliff && py == e) f *= style == CARTOON ? 0.65 : 0.76;
                    rgb = shade(land(style, color), f);
                }
                out[py * DETAIL + px] = 0xFF000000 | rgb;
            }
        }
    }

    private static int id(int style, Source src, int x, int z) {
        if (style != CLASSIC) return smoothId(src, x, z);
        int raw = src.raw(x, z);
        return raw == 0 ? -1 : colorId(raw);
    }

    /** Насколько блок выше соседей с северо-запада. */
    private static double slope(Source src, int raw, int x, int z) {
        double result = 0;
        for (int i = 1; i <= 2; i++) {
            int r = src.raw(x - i, z - i);
            if (r != 0) result += (double) (height(raw) - height(r)) / i;
        }
        return result;
    }

    /** Плавное значение между центрами блоков; fx, fz в пределах сетки 3x3. */
    private static double sample(double[][] v, double fx, double fz) {
        int i = (int) Math.floor(fx), j = (int) Math.floor(fz);
        double tx = fx - i, tz = fz - j;
        double top = v[i][j] * (1 - tx) + v[i + 1][j] * tx;
        double bottom = v[i][j + 1] * (1 - tx) + v[i + 1][j + 1] * tx;
        return top * (1 - tz) + bottom * tz;
    }

    /** Постоянный для каждого пикселя шум от -1 до 1. */
    private static double grain(int x, int z) {
        int h = x * 374761393 + z * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h >>> 16) & 0xFF) / 127.5 - 1.0;
    }

    private static boolean contour(Source src, int raw, int x, int z) {
        int other = src.raw(x, z);
        return other != 0 && Math.floorDiv(height(raw), 6) != Math.floorDiv(height(other), 6);
    }

    private static int water(int style, double depth, boolean shore, double grain) {
        double t = Math.max(0, Math.min(1.0, depth / 12.0));
        if (style == CARTOON) {
            if (shore) return 0xBDEBFF;
            return mix(0x62C4F6, 0x358AD8, t);
        }
        if (style == CLASSIC) return shade(MapColor.WATER.col, 1.05 - t * 0.35);
        int rgb = mix(0x5FB0DC, 0x1F4880, t);
        return shade(rgb, (shore ? 1.22 : 1.0) * (1.0 + grain * 0.02));
    }

    private static int land(int style, int id) {
        MapColor map = MapColor.byId(id);
        if (style == CLASSIC) return shade(map.col, 0.92);
        boolean cartoon = style == CARTOON;
        if (map == MapColor.GRASS) return cartoon ? 0x92D454 : 0x79A854;
        if (map == MapColor.PLANT) return cartoon ? 0x4EA83D : 0x437A35;
        if (map == MapColor.SAND) return cartoon ? 0xFFE59C : 0xD9CA95;
        if (map == MapColor.STONE) return cartoon ? 0xB6BAC4 : 0x90908E;
        if (map == MapColor.SNOW) return cartoon ? 0xFFFFFF : 0xEEF2F4;
        if (map == MapColor.DIRT) return cartoon ? 0xCB905A : 0x927053;
        if (map == MapColor.WOOD) return cartoon ? 0xC08A4C : 0x8E7047;
        if (map == MapColor.ICE) return cartoon ? 0xC2E8FF : 0xA8C8E8;
        return map.col;
    }

    private static int parchment(int id, boolean water, boolean shore, double slope, double grain) {
        if (shore) return 0x5A4028;
        if (water) return shade(0xA9B4A4, 1.0 + grain * 0.035);
        int c = MapColor.byId(id).col;
        double brightness = (((c >> 16) & 0xFF) * 0.3 + ((c >> 8) & 0xFF) * 0.59 + (c & 0xFF) * 0.11) / 255.0;
        double f = Math.max(0.85, Math.min(1.12, 1.0 + slope * 0.035));
        return shade(mix(0x9C7A4C, 0xEAD9AE, brightness), f * (1.0 + grain * 0.035));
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
