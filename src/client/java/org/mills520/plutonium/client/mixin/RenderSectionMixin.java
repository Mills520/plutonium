package org.mills520.plutonium.client.mixin;

import net.minecraft.client.renderer.chunk.SectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import org.mills520.plutonium.client.MeshTracking;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RenderSection.class)
abstract class RenderSectionMixin {
    @Inject(method = "setSectionMesh", at = @At("RETURN"))
    private void plutonium$replacement(CallbackInfoReturnable<SectionMesh> info) {
        org.mills520.plutonium.client.DrawHistory.changed();
        if (info.getReturnValue() instanceof MeshTracking tracked) {
            tracked.plutonium$replaced();
        }
    }
}
