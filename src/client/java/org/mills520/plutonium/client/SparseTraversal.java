package org.mills520.plutonium.client;

import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.renderer.chunk.SectionCopy;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.BitStorage;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.mills520.plutonium.Plutonium;
import org.mills520.plutonium.terrain.PackedSection;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;

public final class SparseTraversal {
    private record Snapshot(VarHandle sections, VarHandle minX, VarHandle minY, VarHandle minZ,
                            VarHandle states, VarHandle data, VarHandle storage) {
        private static VarHandle field(Class<?> owner, String name, Class<?> type) throws ReflectiveOperationException {
            return MethodHandles.privateLookupIn(owner, MethodHandles.lookup()).findVarHandle(owner, name, type);
        }

        static Snapshot resolve() {
            try {
                var data = PalettedContainer.class.getDeclaredField("data").getType();
                return new Snapshot(field(RenderSectionRegion.class, "sections", SectionCopy[].class),
                        field(RenderSectionRegion.class, "minSectionX", int.class),
                        field(RenderSectionRegion.class, "minSectionY", int.class),
                        field(RenderSectionRegion.class, "minSectionZ", int.class),
                        field(SectionCopy.class, "section", PalettedContainer.class),
                        field(PalettedContainer.class, "data", data), field(data, "storage", BitStorage.class));
            } catch (ReflectiveOperationException | SecurityException exception) {
                Plutonium.LOGGER.warn("Terrain snapshot layout unavailable, retaining normal iteration", exception);
                return null;
            }
        }
    }

    private static final Snapshot SNAPSHOT = Snapshot.resolve();

    public static Iterable<BlockPos> positions(RenderSectionRegion region, SectionPos pos,
            Iterable<BlockPos> original, TerrainMonitor monitor) {
        if (SNAPSHOT == null || region.getClass() != RenderSectionRegion.class) {
            return original;
        }
        SectionCopy[] copies = (SectionCopy[]) SNAPSHOT.sections.get(region);
        if (copies.length != 27 || pos.x() != (int) SNAPSHOT.minX.get(region) + 1
                || pos.y() != (int) SNAPSHOT.minY.get(region) + 1 || pos.z() != (int) SNAPSHOT.minZ.get(region) + 1) {
            return original;
        }
        SectionCopy center = copies[RenderSectionRegion.index(0, 0, 0, 1, 1, 1)];
        if (center == null || center.getClass() != SectionCopy.class) {
            return original;
        }
        PalettedContainer<?> states = (PalettedContainer<?>) SNAPSHOT.states.get(center);
        if (states == null) {
            monitor.empty.increment();
            return List.of();
        }
        if (states.getClass() != PalettedContainer.class || states.bitsPerEntry() != 4) {
            return original;
        }
        Object data = SNAPSHOT.data.getVolatile(states);
        BitStorage bits = (BitStorage) SNAPSHOT.storage.get(data);
        if (bits.getClass() != SimpleBitStorage.class || bits.getSize() != 4096 || bits.getBits() != 4) {
            return original;
        }
        long[] words = bits.getRaw();
        if (words.length != 256) {
            return original;
        }
        int stride = (4096 - 1) / (8 - 1);
        for (int index = 0; index < 4096; index += stride) {
            if (states.get(index & 15, index >>> 8, (index >>> 4) & 15) instanceof BlockState state && state.isAir()) {
                int air = bits.get(index);
                monitor.sparse.increment();
                return () -> new Positions(pos, words, air);
            }
        }
        return original;
    }

    private static final class Positions implements Iterator<BlockPos> {
        private final PackedSection packed;
        private final BlockPos origin;
        private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        private int next;

        Positions(SectionPos pos, long[] words, int air) {
            packed = new PackedSection(words, air);
            origin = pos.origin();
            next = packed.nextPosition();
        }

        @Override
        public boolean hasNext() {
            return next != -1;
        }

        @Override
        public BlockPos next() {
            if (next == -1) {
                throw new NoSuchElementException();
            }
            int value = next;
            next = packed.nextPosition();
            return cursor.set(origin.getX() + (value & 15), origin.getY() + ((value >>> 4) & 15),
                    origin.getZ() + (value >>> 8));
        }
    }
}
