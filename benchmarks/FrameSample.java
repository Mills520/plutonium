package smoke.mixin;
import smoke.WorldCheck;

import net.minecraft.client.renderer.extract.LevelExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelExtractor.class)
abstract class FrameSample {
    @Inject(method = "extract", at = @At("HEAD"))
    private void sample(CallbackInfo info) {
        WorldCheck.frame();
    }
}
