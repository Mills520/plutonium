// SPDX-License-Identifier: LGPL-3.0-only
package org.mills520.plutonium;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class Plutonium implements ModInitializer {
    public static final String MOD_ID = "plutonium";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        LOGGER.info("Plutonium foundation initialized; no optimization modules are implemented yet.");
    }
}
