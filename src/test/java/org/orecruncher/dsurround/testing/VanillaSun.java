// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/testing/VanillaSun.java @ d3c3c35165

package org.orecruncher.dsurround.testing;

/**
 * The sun's angle at a time of vanilla's day, as its day timeline gives it, for tests of what follows the sun rather
 * than the clock: 0 to 360 degrees from noon (6000 ticks) to noon, eased by the timeline's cubic Bézier
 * (data/minecraft/timeline/day.json).
 */
/**
 * The sun's angle as 1.12.2 works it out (WorldProvider.calculateCelestialAngle), for tests of what goes by it. 26.x's
 * helper follows its own day's eased curve; 1.12.2's is the cosine one below, which lands within a tenth of a degree
 * of it where the ground fog's thresholds are (11000 ticks: 62.4 degrees here, 62.45 there).
 */
public final class VanillaSun {

    private VanillaSun() {
    }

    /**
     * The sun's angle, in degrees (0 at noon, 180 at midnight), at a time of vanilla's day, in ticks
     */
    public static float angle(long ticks) {
        float f = (float) Math.floorMod(ticks, 24000L) / 24000F - 0.25F;
        if (f < 0F)
            f++;
        if (f > 1F)
            f--;
        float f1 = 1F - (float) ((Math.cos(f * Math.PI) + 1D) / 2D);
        f = f + (f1 - f) / 3F;
        return f * 360F;
    }
}
