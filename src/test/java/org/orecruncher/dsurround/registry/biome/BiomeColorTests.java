// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.registry.biome;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * A biome rule's colors (fogColor, dustColor): 1.12.2's "r,g,b" and the 26.x line's "#RRGGBB" are the same color
 */
public class BiomeColorTests {

    static {
        org.orecruncher.dsurround.testing.GameStandIn.setUp();
    }

    @Test
    public void bothWaysOfWritingAColorAreRead() {
        assertEquals(BiomeInfo.parseColor("64,96,64").toString(), BiomeInfo.parseColor("#406040").toString());
        assertEquals(BiomeInfo.parseColor("255, 128, 0").toString(), BiomeInfo.parseColor("#ff8000").toString());
    }

    @Test
    public void whatIsntAColorIsNone() {
        assertNull(BiomeInfo.parseColor("#40604"));
        assertNull(BiomeInfo.parseColor("green"));
    }
}
