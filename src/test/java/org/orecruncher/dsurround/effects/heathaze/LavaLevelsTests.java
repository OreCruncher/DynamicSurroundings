// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.effects.heathaze;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for how hot lava is by its level.
 */
public class LavaLevelsTests {

    @Test
    void aSourceAndAFallAreAsHotAsLavaGets() {
        assertEquals(1F, LavaLevels.heat(0));
        for (int level = LavaLevels.FALLING; level < 16; level++)
            assertEquals(1F, LavaLevels.heat(level), "level " + level);
    }

    @Test
    void aFlowCoolsTowardItsEdge() {
        float last = LavaLevels.heat(0);
        for (int level = 1; level < LavaLevels.FALLING; level++) {
            float heat = LavaLevels.heat(level);
            assertTrue(heat < last, "level " + level);
            last = heat;
        }
        assertEquals(0.3F, LavaLevels.heat(7), 1e-6F);
    }

    @Test
    void fallingIsFromLevelEight() {
        assertFalse(LavaLevels.isFalling(7));
        assertTrue(LavaLevels.isFalling(8));
        assertTrue(LavaLevels.isFalling(15));
    }
}
