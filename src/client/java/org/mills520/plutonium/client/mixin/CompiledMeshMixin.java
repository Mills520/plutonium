package org.mills520.plutonium.client.mixin;

import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import org.mills520.plutonium.client.MeshTracking;
import org.mills520.plutonium.client.SliceCache;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.mills520.plutonium.client.TerrainMonitor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CompiledSectionMesh.class)
abstract class CompiledMeshMixin implements MeshTracking, SliceCache.Holder {
    @Unique private volatile SliceCache plutonium$cache;

    public SliceCache plutonium$slices(SectionRenderDispatcher dispatcher) {
        SliceCache cache = plutonium$cache;
        if (cache == null || !cache.valid(dispatcher)) {
            plutonium$cache = cache = new SliceCache(dispatcher);
        }
        return cache;
    }

    public void plutonium$invalidate() {
        org.mills520.plutonium.client.DrawHistory.changed();
        plutonium$cache = null;
    }

    @Unique private volatile boolean plutonium$uploaded;
    @Unique private volatile boolean plutonium$used;
    @Unique private long plutonium$session;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void plutonium$created(CallbackInfo info) {
        TerrainMonitor monitor = TerrainMonitor.current;
        if (monitor != null) {
            plutonium$session = monitor.id;
        }
    }

    @Inject(method = "setVertexBufferUploaded", at = @At("RETURN"))
    private void plutonium$upload(CallbackInfo info) {
        TerrainMonitor monitor = TerrainMonitor.current;
        if (!plutonium$uploaded && monitor != null && monitor.id == plutonium$session) {
            plutonium$uploaded = true;
            monitor.uploaded.increment();
        }
    }

    @Override
    public boolean plutonium$ready() {
        TerrainMonitor monitor = TerrainMonitor.current;
        return monitor != null && monitor.id == plutonium$session && plutonium$uploaded && plutonium$used;
    }

    @Override
    public void plutonium$drawCandidate() {
        if (!plutonium$used) {
            plutonium$used = true;
            TerrainMonitor monitor = TerrainMonitor.current;
            if (monitor != null && monitor.id == plutonium$session) {
                monitor.drawn.increment();
            }
        }
    }

    @Override
    public void plutonium$replaced() {
        TerrainMonitor monitor = TerrainMonitor.current;
        if (monitor != null && monitor.id == plutonium$session && plutonium$uploaded && !plutonium$used) {
            monitor.unused.increment();
        }
    }
}
