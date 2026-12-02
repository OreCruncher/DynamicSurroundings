// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/effects/systems/WaterfallSprayTests.java @ d3c3c35165

package org.orecruncher.dsurround.effects.systems;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class WaterfallSprayTests {

    // 1.12.2's Particles option, in place of 26.x's ParticleStatus
    private static final int ALL = 0;
    private static final int DECREASED = 1;

    @Test
    void theSameMistWhateverTheStrength() {
        assertEquals(WaterfallSpray.MIST_PUFFS, WaterfallSpray.mistCount(ALL, false));
    }

    @Test
    void halfAsMuchMistWithFewerParticlesOrFarAway() {
        assertEquals(WaterfallSpray.MIST_PUFFS / 2, WaterfallSpray.mistCount(DECREASED, false));
        assertEquals(WaterfallSpray.MIST_PUFFS / 2, WaterfallSpray.mistCount(ALL, true));
    }

    @Test
    void moreFoamForABiggerWaterfall() {
        assertEquals(2, WaterfallSpray.foamCount(0, ALL, false));
        assertEquals(3, WaterfallSpray.foamCount(3, ALL, false));
        assertEquals(5, WaterfallSpray.foamCount(10, ALL, false));
        for (int strength = 0; strength < 10; strength++)
            assertTrue(WaterfallSpray.foamCount(strength + 1, ALL, false) >= WaterfallSpray.foamCount(strength, ALL, false));
    }

    @Test
    void reducedFoamIsHalvedButNeverNone() {
        assertEquals(1, WaterfallSpray.foamCount(0, DECREASED, false));
        assertEquals(1, WaterfallSpray.foamCount(0, ALL, true));
        assertEquals(2, WaterfallSpray.foamCount(10, DECREASED, true));
    }

    @Test
    void foamIsThrownFasterByABiggerWaterfall() {
        assertEquals(0.06, WaterfallSpray.foamMinSpeed(0), 1e-9);
        assertEquals(0.16, WaterfallSpray.foamMinSpeed(10), 1e-9);
    }
}
