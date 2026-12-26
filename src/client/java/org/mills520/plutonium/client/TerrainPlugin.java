package org.mills520.plutonium.client;

import net.fabricmc.loader.api.FabricLoader;
import org.mills520.plutonium.config.ConfigStore;
import org.mills520.plutonium.config.OptimizationArea;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.io.IOException;
import java.util.List;
import java.util.Set;

public final class TerrainPlugin implements IMixinConfigPlugin {
    private boolean enabled;
    private boolean draws;

    @Override
    public void onLoad(String mixinPackage) {
        var loader = FabricLoader.getInstance();
        var file = loader.getConfigDir().resolve("plutonium.json");
        if (loader.isModLoaded("sodium")) {
            return;
        }
        try {
            var areas = ConfigStore.loadClient(file).config().requestedAreas();
            enabled = areas.contains(OptimizationArea.RENDERING);
            draws = areas.contains(OptimizationArea.TERRAIN_DRAWS);
        } catch (IOException ignored) {
            enabled = false;
        }
    }

    @Override
    public boolean shouldApplyMixin(String target, String mixin) {
        return enabled || draws && (mixin.endsWith(".AllocationMixin") || mixin.endsWith(".DrawGroupMixin")
                || mixin.endsWith(".RenderSectionMixin") || mixin.endsWith(".CompiledMeshMixin"));
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public List<String> getMixins() {
        return List.of();
    }

    @Override
    public void acceptTargets(Set<String> own, Set<String> others) {
    }

    @Override
    public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {
    }

    @Override
    public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {
    }
}
