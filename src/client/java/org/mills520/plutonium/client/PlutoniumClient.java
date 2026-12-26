// SPDX-License-Identifier: LGPL-3.0-only
package org.mills520.plutonium.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import org.mills520.plutonium.config.OptimizationArea;
import org.mills520.plutonium.Plutonium;

public final class PlutoniumClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        var config = Plutonium.config();
        boolean requested = config.requestedAreas().contains(OptimizationArea.RENDERING);
        boolean sodium = FabricLoader.getInstance().isModLoaded("sodium");
        SliceCache.enabled = !sodium && config.requestedAreas().contains(OptimizationArea.TERRAIN_DRAWS);
        TerrainMonitor.configure(requested && !sodium, config.experimental());
        if (requested && sodium) {
            Plutonium.LOGGER.warn("Terrain scheduling disabled because Sodium owns the renderer.");
        } else if (config.logStartup()) {
            Plutonium.LOGGER.info("Plutonium client initialized, Vulkan terrain monitoring requested={}", requested);
        }
    }
}
