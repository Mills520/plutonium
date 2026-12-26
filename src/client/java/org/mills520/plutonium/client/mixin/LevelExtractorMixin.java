package org.mills520.plutonium.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.SectionUpdateTracker.SectionDirtyState;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import net.minecraft.client.renderer.extract.LevelExtractor;
import org.mills520.plutonium.client.TerrainMonitor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelExtractor.class)
abstract class LevelExtractorMixin {
    @Inject(method = "extract", at = @At("HEAD"))
    private void plutonium$begin(DeltaTracker delta, Camera camera, float partial, CallbackInfo info) {
        TerrainMonitor.begin(camera.position());
    }

    @ModifyExpressionValue(method = "extract", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/SectionUpdateTracker$SectionDirtyState;isDirty()Z"))
    private boolean plutonium$process(boolean dirty, @Local RenderSection section, @Local SectionDirtyState state) {
        if (!dirty) {
            return false;
        }
        TerrainMonitor monitor = TerrainMonitor.current;
        return monitor == null || !monitor.hold(state, section);
    }

    @Inject(method = {"setLevel", "onResourceManagerReload", "allChanged"}, at = @At("HEAD"))
    private void plutonium$reset(CallbackInfo info) {
        TerrainMonitor.current = null;
    }
}
