package ru.rumap;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;

/** Понемногу переносит загруженные чанки на карту. */
public class Scanner {
    private static final int CHUNKS_PER_TICK = 8;
    private int index = 0;

    public void tick(Minecraft mc, MapData data) {
        ClientLevel level = mc.level;
        int radius = mc.options.getEffectiveRenderDistance();
        int side = radius * 2 + 1;
        ChunkPos center = mc.player.chunkPosition();

        // Чанк под игроком обновляется всегда.
        scan(mc, level, data, center.x, center.z);
        for (int i = 0; i < CHUNKS_PER_TICK; i++) {
            index = (index + 1) % (side * side);
            scan(mc, level, data, center.x - radius + index % side, center.z - radius + index / side);
        }
    }

    private void scan(Minecraft mc, ClientLevel level, MapData data, int cx, int cz) {
        ChunkAccess chunk = level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
        if (chunk == null) return;
        ChunkAccess north = level.getChunkSource().getChunk(cx, cz - 1, ChunkStatus.FULL, false);
        boolean ceiling = level.dimensionType().hasCeiling();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        for (int dx = 0; dx < 16; dx++) {
            int x = cx * 16 + dx;
            int previous = Integer.MIN_VALUE;
            if (north != null) previous = surface(mc, level, north, pos, x, cz * 16 - 1, ceiling);
            for (int dz = 0; dz < 16; dz++) {
                int z = cz * 16 + dz;
                int y = surface(mc, level, chunk, pos, x, z, ceiling);
                pos.set(x, y, z);
                MapColor color = chunk.getBlockState(pos).getMapColor(level, pos);
                MapColor.Brightness shade = MapColor.Brightness.NORMAL;
                if (previous != Integer.MIN_VALUE) {
                    if (y > previous) shade = MapColor.Brightness.HIGH;
                    else if (y < previous) shade = MapColor.Brightness.LOW;
                }
                previous = y;
                if (color != MapColor.NONE) data.setPixel(x, z, color.calculateRGBColor(shade));
            }
        }
    }

    /** Высота верхнего видимого блока. В Незере ищет пол на уровне игрока. */
    private int surface(Minecraft mc, ClientLevel level, ChunkAccess chunk, BlockPos.MutableBlockPos pos,
                        int x, int z, boolean ceiling) {
        int min = level.getMinBuildHeight();
        int y;
        if (ceiling) {
            y = Math.min(mc.player.getBlockY() + 1, level.getMaxBuildHeight() - 1);
            while (y > min && !chunk.getBlockState(pos.set(x, y, z)).isAir()) {
                y--;
                if (y < mc.player.getBlockY() - 16) return mc.player.getBlockY() + 1;
            }
        } else {
            y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15);
        }
        while (y > min && chunk.getBlockState(pos.set(x, y, z)).getMapColor(level, pos) == MapColor.NONE) {
            y--;
        }
        return y;
    }
}
