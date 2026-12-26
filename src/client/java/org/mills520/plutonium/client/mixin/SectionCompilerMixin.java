package org.mills520.plutonium.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import org.mills520.plutonium.client.SparseTraversal;
import org.mills520.plutonium.client.TerrainMonitor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SectionCompiler.class)
abstract class SectionCompilerMixin {
    @ModifyExpressionValue(method = "compile", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/core/BlockPos;betweenClosed(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;)Ljava/lang/Iterable;"))
    private Iterable<BlockPos> plutonium$skipAir(Iterable<BlockPos> original, SectionPos pos, RenderSectionRegion region) {
        TerrainMonitor monitor = TerrainMonitor.current;
        if (monitor == null || !monitor.optimize) {
            return original;
        }
        return SparseTraversal.positions(region, pos, original, monitor);
    }
}
