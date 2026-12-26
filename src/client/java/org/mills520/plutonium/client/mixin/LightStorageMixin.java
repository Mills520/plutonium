package org.mills520.plutonium.client.mixin;

import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.lighting.LayerLightSectionStorage;
import org.mills520.plutonium.client.LightBatch;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(LayerLightSectionStorage.class)
public interface LightStorageMixin extends LightBatch.Storage {
    @Invoker("getDataLayer")
    DataLayer plutonium$read(long section, boolean updating);

    @Invoker("setStoredLevel")
    void plutonium$write(long pos, int value);
}
