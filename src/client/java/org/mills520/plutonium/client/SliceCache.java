package org.mills520.plutonium.client;

import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSectionBufferSlice;

import java.util.concurrent.atomic.AtomicLong;

public final class SliceCache {
    public static boolean enabled;
    public static long verified;
    public interface Holder {
        SliceCache plutonium$slices(SectionRenderDispatcher dispatcher);
        void plutonium$invalidate();
    }

    private static final AtomicLong epoch = new AtomicLong();
    public static final boolean verify = Boolean.getBoolean("plutonium.verifySlices");
    private final RenderSectionBufferSlice[] slices = new RenderSectionBufferSlice[ChunkSectionLayer.values().length];
    private final SectionRenderDispatcher owner;
    private final long generation = epoch.get();

    public SliceCache(SectionRenderDispatcher owner) {
        this.owner = owner;
    }

    public static void closed() {
        epoch.incrementAndGet();
        DrawHistory.changed();
    }

    public boolean valid(SectionRenderDispatcher dispatcher) {
        return dispatcher == owner && generation == epoch.get();
    }

    public RenderSectionBufferSlice resolve(ChunkSectionLayer layer, net.minecraft.client.renderer.chunk.SectionMesh mesh) {
        int index = layer.ordinal();
        var cached = slices[index];
        if (cached == null) {
            slices[index] = cached = owner.getRenderSectionSlice(mesh, layer);
        } else if (verify) {
            if (!cached.equals(owner.getRenderSectionSlice(mesh, layer))) throw new AssertionError("Terrain buffer slice mismatch");
            verified++;
        }
        return cached;
    }
}
