package org.mills520.plutonium.client;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import net.minecraft.client.renderer.DynamicGpuData;
import net.minecraft.client.renderer.DynamicGpuData.ChunkSectionInfo;
import net.minecraft.client.renderer.DynamicGpuData.IndexedDraw;
import net.minecraft.client.renderer.DynamicGpuDataStorageMapped;
import net.minecraft.client.renderer.DynamicGpuDataStorageNonMapped;

import java.util.List;

public final class TerrainUploads implements AutoCloseable {
    public static long checked;
    private DynamicGpuDataStorageMapped<IndexedDraw> commands;
    private DynamicGpuDataStorageNonMapped<ChunkSectionInfo> instances;
    private GpuBufferSlice[] commandSlices;
    private GpuBufferSlice instanceSlice;
    private List<List<IndexedDraw>> previousCommands;
    private List<ChunkSectionInfo> previousInstances;

    public void invalidate() {
        if (commandSlices != null) commands.endFrame();
        if (instanceSlice != null) instances.endFrame();
        commandSlices = null;
        instanceSlice = null;
        previousCommands = null;
        previousInstances = null;
    }

    public GpuBufferSlice[] commands(List<List<IndexedDraw>> draws) {
        if (commandSlices == null) {
            if (commands == null) {
                commands = new DynamicGpuDataStorageMapped<>("Plutonium terrain commands", 5 * Integer.BYTES,
                        GpuBuffer.USAGE_INDIRECT_PARAMETERS, 1024);
            }
            commandSlices = commands.writeDataBatchedMultiple(draws);
            if (SliceCache.verify) previousCommands = draws.stream().map(List::copyOf).toList();
        } else if (SliceCache.verify && !previousCommands.equals(draws)) {
            throw new AssertionError("Terrain command order changed");
        }
        return commandSlices;
    }

    public GpuBufferSlice instances(List<ChunkSectionInfo> sections) {
        if (instanceSlice == null) {
            if (instances == null) {
                instances = new DynamicGpuDataStorageNonMapped<>("Plutonium terrain instances",
                        DynamicGpuData.CHUNK_SECTION_UBO_SIZE, GpuBuffer.USAGE_VERTEX, 1024);
            }
            instanceSlice = instances.writeDataBatched(sections);
            if (SliceCache.verify) previousInstances = List.copyOf(sections);
        } else if (SliceCache.verify) {
            if (!previousInstances.equals(sections)) throw new AssertionError("Terrain instance data changed");
            checked++;
        }
        return instanceSlice;
    }

    public void close() {
        if (commands != null) commands.close();
        if (instances != null) instances.close();
    }
}
