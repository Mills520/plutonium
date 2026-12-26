// SPDX-License-Identifier: LGPL-3.0-only
package org.mills520.plutonium.config;

/** Configuration preferences for planned areas, not a list of active optimizations. */
public enum OptimizationArea {
    TERRAIN_DRAWS("terrainDraws"),
    RENDERING("rendering"),
    NETWORKING("networking"),
    CHUNKS("chunks"),
    MEMORY("memory"),
    LIGHTING("lighting"),
    LOGIC("logic");

    private final String key;

    OptimizationArea(String key) {
        this.key = key;
    }

    public String key() {
        return key;
    }
}
