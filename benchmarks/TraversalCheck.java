package smoke.mixin;

import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalLongRef;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.core.SectionPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import smoke.WorldCheck;

@Mixin(SectionCompiler.class)
abstract class TraversalCheck {
    @Inject(method = "compile", at = @At("HEAD"))
    private void verify(SectionPos pos, RenderSectionRegion region, VertexSorting sorting,
            SectionBufferBuilderPack buffers, CallbackInfoReturnable<?> info,
            @Share("sample") LocalRef<WorldCheck.Sample> sample, @Share("start") LocalLongRef start) {
        var current = WorldCheck.measurement();
        sample.set(current);
        if (current != null) {
            start.set(WorldCheck.startCpu());
        }
        if (WorldCheck.VERIFY) {
            WorldCheck.checkTraversal(pos, region);
        }
    }

    @Inject(method = "compile", at = @At("RETURN"))
    private void finish(CallbackInfoReturnable<?> info, @Share("sample") LocalRef<WorldCheck.Sample> sample,
            @Share("start") LocalLongRef start) {
        if (sample.get() != null) {
            sample.get().complete(start.get());
        }
    }
}
