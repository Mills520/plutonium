// SPDX-License-Identifier: LGPL-3.0-only
package org.mills520.plutonium.client;

import net.fabricmc.api.ClientModInitializer;
import org.mills520.plutonium.Plutonium;

public final class PlutoniumClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        if (Plutonium.config().logStartup()) {
            Plutonium.LOGGER.info("Plutonium client initialized; Vulkan rendering validation is pending.");
        }
    }
}
