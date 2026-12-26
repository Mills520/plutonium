package org.mills520.plutonium.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.LightEngine;
import org.mills520.plutonium.client.LightBatch;
import org.mills520.plutonium.client.TerrainMonitor;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(LightEngine.class)
abstract class LightEngineMixin {
    @Shadow @Final protected LightChunkGetter chunkSource;
    @Unique private LightBatch plutonium$cache;

    @WrapMethod(method = "runLightUpdates")
    private int plutonium$propagate(Operation<Integer> original) {
        if (!(chunkSource instanceof ClientChunkCache) || !(this instanceof LightBatch.Engine engine)) return original.call();
        TerrainMonitor monitor = TerrainMonitor.current;
        if (monitor == null || !monitor.optimize) return original.call();
        if (plutonium$cache == null) plutonium$cache = new LightBatch();
        engine.plutonium$activate(plutonium$cache);
        try {
            return original.call();
        } finally {
            engine.plutonium$activate(null);
            plutonium$cache.clear();
        }
    }
}
