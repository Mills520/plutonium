package org.mills520.plutonium.client;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.chunk.DataLayer;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LightBatchTest {
    private static final class Storage implements LightBatch.Storage {
        final Map<Long, DataLayer> layers = new HashMap<>();
        int writes;

        public DataLayer plutonium$read(long section, boolean updating) {
            return layers.get(section);
        }

        public void plutonium$write(long pos, int value) {
            long section = SectionPos.blockToSection(pos);
            DataLayer layer = layers.computeIfAbsent(section, key -> new DataLayer());
            layer.set(BlockPos.getX(pos) & 15, BlockPos.getY(pos) & 15, BlockPos.getZ(pos) & 15, value);
            writes++;
        }
    }

    @Test
    void visitsEveryNeighborFootprintOnce() {
        LightBatch batch = new LightBatch();
        Storage data = new Storage();
        for (var pos : BlockPos.betweenClosed(-16, -32, 16, -1, -17, 31)) {
            batch.write(data, pos.asLong(), pos.getX() & 15);
        }
        assertEquals(27, data.writes);
        for (var pos : BlockPos.betweenClosed(-16, -32, 16, -1, -17, 31)) {
            assertEquals(pos.getX() & 15, batch.level(data, pos.asLong()));
        }
    }

    @Test
    void collisionAndNewBatchRequireFreshWritableLayers() {
        LightBatch batch = new LightBatch();
        Storage data = new Storage();
        long first = BlockPos.asLong(-1, 31, 7);
        long other = BlockPos.asLong(127, 31, 7);
        batch.write(data, first, 3);
        assertEquals(-1, batch.level(data, other));
        batch.write(data, other, 7);
        assertEquals(3, batch.level(data, first));
        batch.write(data, first, 11);
        assertEquals(7, batch.level(data, other));
        batch.clear();
        data.layers.clear();
        assertEquals(-1, batch.level(data, first));
        batch.write(data, first, 5);
        assertEquals(4, data.writes);
        assertEquals(5, batch.level(data, first));
    }
}
