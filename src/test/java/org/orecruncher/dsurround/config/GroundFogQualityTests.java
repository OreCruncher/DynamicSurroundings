// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/config/GroundFogQualityTests.java @ d3c3c35165

package org.orecruncher.dsurround.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests that the ground fog's quality settings draw more finely as they go up. (26.x's other test, that each is named by
 * a vanilla translation, isn't here: 1.12.2's option is a word in the config.)
 */
public class GroundFogQualityTests {

    @Test
    void eachDrawsMoreFinelyThanTheOneBelow() {
        // A smaller scale is more of the screen's pixels; the steps never fall
        var drawn = GroundFogQuality.values();
        for (int i = 1; i < drawn.length; i++) {
            assertTrue(drawn[i].scale() < drawn[i - 1].scale(), drawn[i] + " scale");
            assertTrue(drawn[i].maxSteps() >= drawn[i - 1].maxSteps(), drawn[i] + " steps");
        }
        for (var quality : drawn)
            assertTrue(quality.scale() >= 1 && quality.maxSteps() <= 24, quality.name());
    }

    @Test
    void anUnknownNameIsFancy() {
        assertEquals(GroundFogQuality.FAST, GroundFogQuality.of("fast"));
        assertEquals(GroundFogQuality.FANCY, GroundFogQuality.of("nonsense"));
    }
}
