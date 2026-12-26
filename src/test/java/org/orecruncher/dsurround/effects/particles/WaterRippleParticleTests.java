// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/effects/particles/WaterRippleParticleTests.java @ d3c3c35165

package org.orecruncher.dsurround.effects.particles;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class WaterRippleParticleTests {

    @Test
    void aCameraUnderTheRippleSeesItFromBelow() {
        assertTrue(WaterRippleParticle.isSeenFromBelow(60.5, 62.9));
        assertFalse(WaterRippleParticle.isSeenFromBelow(64.0, 62.9), "from above");
    }

    @Test
    void fromBelowItIsDrawnUnderTheSurface() {
        // Seen from under the water, the ring must be in front of the water's underside, not hidden behind it. A ring
        // is placed 0.21 above the surface and lowers itself 0.2, leaving it 0.01 above; from below it must be under it.
        double aboveSurface = 0.21D - 0.2D;
        assertTrue(aboveSurface > 0D, "above the surface, seen from above");
        assertTrue(aboveSurface - WaterRippleParticle.UNDERSIDE_DROP < 0D, "below the surface, seen from below");
    }

    @Test
    void fromBelowItIsDimmer() {
        assertTrue(WaterRippleParticle.UNDERSIDE_BRIGHTNESS < 1F && WaterRippleParticle.UNDERSIDE_BRIGHTNESS > 0F);
        assertTrue(WaterRippleParticle.UNDERSIDE_ALPHA < 1F && WaterRippleParticle.UNDERSIDE_ALPHA > 0F);
    }

    @Test
    void itFadesOverItsLife() {
        // As 26.x's LifetimeAlpha(0.9, 0, 0, 1), from a fainter start: from START_ALPHA when new to nothing at the end
        assertEquals(WaterRippleParticle.START_ALPHA, WaterRippleParticle.alphaForAge(0, 16, 0F), 1e-6F);
        assertEquals(WaterRippleParticle.START_ALPHA / 2F, WaterRippleParticle.alphaForAge(8, 16, 0F), 1e-6F);
        assertEquals(0F, WaterRippleParticle.alphaForAge(16, 16, 0F), 1e-6F);
        assertEquals(0F, WaterRippleParticle.alphaForAge(20, 16, 0F), 1e-6F, "never below nothing");
    }
}
