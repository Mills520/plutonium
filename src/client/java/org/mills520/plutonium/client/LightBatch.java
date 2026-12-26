package org.mills520.plutonium.client;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.chunk.DataLayer;

import java.util.Arrays;

public final class LightBatch {
    public interface Engine {
        void plutonium$activate(LightBatch batch);
    }

    public interface Storage {
        DataLayer plutonium$read(long section, boolean updating);
        void plutonium$write(long pos, int value);
    }

    private static final long ORIGIN_MASK = ~BlockPos.asLong(15, 15, 15);
    private final long[] origins = new long[512];
    private final DataLayer[] layers = new DataLayer[512];
    private final int[] notified = new int[512];

    private static int slot(long pos) {
        return ((BlockPos.getX(pos) >> 4) & 7) | ((BlockPos.getZ(pos) >> 1) & 56) | ((BlockPos.getY(pos) << 2) & 448);
    }

    private static int edge(int coordinate) {
        return coordinate == 0 ? 1 : coordinate == 15 ? 2 : 0;
    }

    public int level(Storage storage, long pos) {
        int index = slot(pos);
        DataLayer layer = layers[index];
        if (layer == null || origins[index] != (pos & ORIGIN_MASK)) {
            layer = storage.plutonium$read(SectionPos.blockToSection(pos), true);
            if (layer == null) return -1;
        }
        return layer.get(BlockPos.getX(pos) & 15, BlockPos.getY(pos) & 15, BlockPos.getZ(pos) & 15);
    }

    public void write(Storage storage, long pos, int value) {
        int index = slot(pos);
        long origin = pos & ORIGIN_MASK;
        int x = BlockPos.getX(pos) & 15;
        int y = BlockPos.getY(pos) & 15;
        int z = BlockPos.getZ(pos) & 15;
        int footprint = 1 << (edge(x) + 3 * edge(y) + 9 * edge(z));
        DataLayer layer = layers[index];
        boolean hit = layer != null && origins[index] == origin;
        if (hit && (notified[index] & footprint) != 0) {
            layer.set(x, y, z, value);
            return;
        }
        storage.plutonium$write(pos, value);
        if (!hit) {
            origins[index] = origin;
            layers[index] = storage.plutonium$read(SectionPos.blockToSection(pos), true);
            notified[index] = 0;
        }
        notified[index] |= footprint;
    }

    public void clear() {
        Arrays.fill(layers, null);
    }
}
