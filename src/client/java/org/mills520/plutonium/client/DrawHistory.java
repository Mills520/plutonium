package org.mills520.plutonium.client;

import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.chunk.SectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import net.minecraft.util.Util;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

public final class DrawHistory {
    private static final AtomicLong changes = new AtomicLong();
    public static long verified;
    private long revision;
    private SectionRenderDispatcher owner;
    private SectionMesh[] meshes = new SectionMesh[0];
    private long[] nodes = new long[0];
    private int size;
    private boolean mode;
    private List<Object> instances;
    private final Map<ChunkSectionLayer, List<Object>> groups = new EnumMap<>(ChunkSectionLayer.class);
    private int result;

    public static void changed() {
        changes.incrementAndGet();
    }

    public boolean matches(SectionRenderDispatcher dispatcher, List<RenderSection> visible, boolean flag, double fade) {
        int count = visible.size();
        long stamp = changes.get();
        boolean same = instances != null && dispatcher == owner && size == count && mode == flag && revision == stamp;
        if (count > meshes.length) {
            meshes = new SectionMesh[count + 256];
            nodes = new long[meshes.length];
        } else if (count < size) {
            Arrays.fill(meshes, count, size, null);
        }
        long now = Util.getMillis();
        long duration = Util.toMillis(fade);
        boolean stable = true;
        for (int i = 0; i < count; i++) {
            var section = visible.get(i);
            var mesh = section.getSectionMesh();
            long node = section.getSectionNode();
            if (meshes[i] != mesh || nodes[i] != node) {
                same = false;
                meshes[i] = mesh;
                nodes[i] = node;
            }
            if (mesh == CompiledSectionMesh.EMPTY || mesh == CompiledSectionMesh.UNCOMPILED) continue;
            if (mesh.getClass() != CompiledSectionMesh.class || section.getVisibility(now, duration) != 1.0f) stable = false;
        }
        size = count;
        mode = flag;
        owner = dispatcher;
        revision = stamp;
        if (stable && same && stamp == changes.get()) return true;
        instances = null;
        groups.clear();
        if (!stable) owner = null;
        return false;
    }

    public void save(int limit, List<Object> info, Map<ChunkSectionLayer, List<Object>> draws) {
        if (owner == null || revision != changes.get()) return;
        result = limit;
        instances = info;
        groups.putAll(draws);
    }

    public int reuse(List<Object> info, Map<ChunkSectionLayer, List<Object>> draws) {
        info.addAll(instances);
        draws.putAll(groups);
        return result;
    }

    public void verify(int limit, List<Object> info, Map<ChunkSectionLayer, List<Object>> draws) {
        if (limit != result || !instances.equals(info) || !groups.keySet().equals(draws.keySet())) {
            throw new AssertionError("Section instance mismatch");
        }
        for (var entry : groups.entrySet()) {
            if (!Arrays.equals(entry.getValue().toArray(), draws.get(entry.getKey()).toArray())) {
                throw new AssertionError("Draw group mismatch for " + entry.getKey());
            }
        }
        verified++;
    }
}
