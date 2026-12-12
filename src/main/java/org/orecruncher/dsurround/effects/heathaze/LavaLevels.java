// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.effects.heathaze;

/**
 * How hot lava is by its level, 1.12.2's liquid level: 0 a source, 1 to 7 flowing thinner away from it, 8 and up
 * falling (which the game draws full height). A source and a fall are as hot as lava gets; a flow cools toward its
 * thin edge, so the trickle at the end of a flow hazes less than a pool.
 */
public final class LavaLevels {

    /**
     * Heat lost a level of flow: a level 7 edge keeps 0.3 of a pool's
     */
    static final float COOLING_PER_LEVEL = 0.1F;
    /**
     * Levels from this up are falling
     */
    public static final int FALLING = 8;

    private LavaLevels() {
    }

    public static boolean isFalling(int level) {
        return level >= FALLING;
    }

    /**
     * How hot lava of a level is, 0 to 1
     */
    public static float heat(int level) {
        if (level <= 0 || isFalling(level))
            return 1F;
        return 1F - COOLING_PER_LEVEL * level;
    }
}
