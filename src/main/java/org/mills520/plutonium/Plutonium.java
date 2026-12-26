// SPDX-License-Identifier: LGPL-3.0-only
package org.mills520.plutonium;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import org.mills520.plutonium.config.ConfigStore;
import org.mills520.plutonium.config.OptimizationArea;
import org.mills520.plutonium.config.PlutoniumConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.HashSet;

public final class Plutonium implements ModInitializer {
    public static final String MOD_ID = "plutonium";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    private static PlutoniumConfig config = PlutoniumConfig.defaults();

    public static PlutoniumConfig config() {
        return config;
    }

    @Override
    public void onInitialize() {
        var file = FabricLoader.getInstance().getConfigDir().resolve("plutonium.json");
        try {
            var loaded = ConfigStore.load(file);
            config = loaded.config();
            loaded.warning().ifPresent(message -> LOGGER.warn("{} Using defaults.", message));
        } catch (IOException e) {
            config = PlutoniumConfig.defaults();
            LOGGER.warn("Could not read or create {}; using defaults without replacing the file.", file, e);
        }
        if (config.logStartup()) {
            LOGGER.info("Plutonium foundation initialized.");
        }
        var pending = new HashSet<>(config.requestedAreas());
        pending.remove(OptimizationArea.RENDERING);
        pending.remove(OptimizationArea.TERRAIN_DRAWS);
        if (!pending.isEmpty()) {
            LOGGER.warn("Requested areas {} are not implemented in this build.",
                    pending);
        }
    }
}
