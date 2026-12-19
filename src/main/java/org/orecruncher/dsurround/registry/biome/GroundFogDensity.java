// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.registry.biome;

import javax.annotation.Nullable;
import java.util.Locale;

/**
 * How thick a biome's ground fog is, as {@code groundFog} in the biome configs names it: the 26.x line's FogDensity
 * names and intensities, without its distance fog's ranges (1.12.2's biome fog is its own, {@code fogDensity})
 */
public enum GroundFogDensity {
    NONE(0F),
    LIGHT(0.3F),
    NORMAL(0.47F),
    MEDIUM(0.64F),
    HEAVY(0.8F);

    private final float intensity;

    GroundFogDensity(float intensity) {
        this.intensity = intensity;
    }

    /**
     * How thick the mist is, 0 to 1
     */
    public float getIntensity() {
        return this.intensity;
    }

    public String getName() {
        return this.name().toLowerCase(Locale.ROOT);
    }

    /**
     * The density a config names (none, light, normal, medium or heavy, in any case), or null for any other
     */
    @Nullable
    public static GroundFogDensity of(@Nullable String name) {
        if (name != null)
            for (var density : values())
                if (density.getName().equalsIgnoreCase(name.trim()))
                    return density;
        return null;
    }
}
