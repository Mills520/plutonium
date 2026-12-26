package org.mills520.plutonium.client.mixin;

import com.mojang.blaze3d.vertex.UberGpuBuffer;
import org.mills520.plutonium.client.SliceCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(UberGpuBuffer.class)
abstract class AllocationMixin {
    @ModifyArg(method = "uploadStagedAllocations", at = @At(value = "INVOKE",
            target = "Ljava/util/Map;put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"), index = 0)
    private Object plutonium$allocated(Object key) {
        if (key instanceof SliceCache.Holder holder) holder.plutonium$invalidate();
        return key;
    }

    @Inject(method = "freeAllocation", at = @At("HEAD"))
    private void plutonium$removed(Object key, CallbackInfo info) {
        if (key instanceof SliceCache.Holder holder) holder.plutonium$invalidate();
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void plutonium$closed(CallbackInfo info) {
        SliceCache.closed();
    }
}
