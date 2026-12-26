package org.mills520.plutonium.client.mixin;

import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.SectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.mills520.plutonium.client.MeshTracking;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SectionRenderDispatcher.class)
abstract class DispatcherMixin {
    @Inject(method = "getRenderSectionSlice", at = @At("RETURN"))
    private void plutonium$slice(SectionMesh mesh, ChunkSectionLayer layer,
            CallbackInfoReturnable<SectionRenderDispatcher.RenderSectionBufferSlice> info) {
        if (info.getReturnValue() != null && mesh instanceof MeshTracking tracked) {
            tracked.plutonium$drawCandidate();
        }
    }
}
