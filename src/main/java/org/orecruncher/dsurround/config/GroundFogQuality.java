// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/config/GroundFogQuality.java @ d3c3c35165

package org.orecruncher.dsurround.config;


/**
 * How finely the ground fog is drawn, named as vanilla's graphics settings are (and shown with their translations):
 * how closely its lines of sight are followed (whether it is drawn at all is {@code fogOptions.enableGroundFog}).
 * The march (see {@link org.orecruncher.dsurround.effects.groundfog.GroundFogVolume}) is the costly part: it is drawn
 * at a share of the screen's size, a pixel for each {@code scale} by {@code scale} of the screen's, taking at most
 * {@code maxSteps} along each line of sight.
 */
public enum GroundFogQuality {
    // Fast's 12 steps rather than 16 cost nothing to see (bench, 2026-10-30: the march 17% cheaper)
    FAST("fast", 3, 12),
    FANCY("fancy", 2, 24),
    FABULOUS("fabulous", 1, 24);

    // Its name in the options
    private final String name;
    private final int scale;
    private final int maxSteps;

    GroundFogQuality(String name, int scale, int maxSteps) {
        this.name = name;
        this.scale = scale;
        this.maxSteps = maxSteps;
    }

    /**
     * The quality an option names (fast, fancy or fabulous), fancy for any other
     */
    public static GroundFogQuality of(String name) {
        for (var quality : values())
            if (quality.name.equalsIgnoreCase(name))
                return quality;
        return FANCY;
    }

    /**
     * The screen's pixels each way for each of the march's: 1 at the screen's size, 2 at half, 3 at a third
     */
    public int scale() {
        return this.scale;
    }

    /**
     * The most steps taken along a line of sight
     */
    public int maxSteps() {
        return this.maxSteps;
    }
}
