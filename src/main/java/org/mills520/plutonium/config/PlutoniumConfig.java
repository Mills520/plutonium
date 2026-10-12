// SPDX-License-Identifier: LGPL-3.0-only
package org.mills520.plutonium.config;

import java.util.Set;

public record PlutoniumConfig(boolean logStartup, boolean experimental,
                             Set<OptimizationArea> requestedAreas) {
    public static final int SCHEMA_VERSION = 1;

    public PlutoniumConfig {
        requestedAreas = Set.copyOf(requestedAreas);
    }

    public static PlutoniumConfig defaults() {
        return new PlutoniumConfig(true, false, Set.of());
    }
}
