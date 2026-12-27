package ru.rumap;

public class Waypoint {
    public static final int[] COLORS = {0xFFFF4040, 0xFF40E060, 0xFF4090FF, 0xFFFFE040, 0xFFC060FF, 0xFFFFFFFF};

    public String name;
    public int x, y, z, color;
    public boolean visible = true;

    public int argb() {
        return COLORS[Math.floorMod(color, COLORS.length)];
    }
}
