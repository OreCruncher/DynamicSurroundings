// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/effects/debris/DebrisKindTests.java @ 9c8a959433

package org.orecruncher.dsurround.effects.debris;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for the wind each kind of debris is picked up by
 */
public class DebrisKindTests {

    // A breeze's steady wind, and its strongest gust (Wind: BREEZE over MAX_SPEED, times 1 + MIN_GUST + GUST_RANGE)
    private static final float BREEZE = 0.12F;
    private static final float BREEZE_GUST = 0.264F;

    @Test
    void noneArePickedUpBelowTheirStartAndAllFromFull() {
        for (var kind : DebrisKind.values()) {
            assertEquals(0F, kind.liftShare(kind.start() - 0.01F), kind.name());
            assertEquals(0F, kind.liftShare(kind.start()), kind.name());
            assertEquals(1F, kind.liftShare(kind.full()), kind.name());
            assertEquals(1F, kind.liftShare(kind.full() * 3F), kind.name());
        }
    }

    @Test
    void moreWindPicksUpMore() {
        for (var kind : DebrisKind.values()) {
            float last = 0F;
            for (float s = 0F; s <= 1.5F; s += 0.01F) {
                float share = kind.liftShare(s);
                assertTrue(share >= last, kind.name() + " at " + s);
                last = share;
            }
        }
    }

    @Test
    void aBreezeLiftsNothingAndItsStrongestGustsOnlyPetals() {
        for (var kind : DebrisKind.values())
            assertEquals(0F, kind.liftShare(BREEZE), kind.name());
        assertTrue(DebrisKind.PETALS.liftShare(BREEZE_GUST) > 0F);
        assertEquals(0F, DebrisKind.LITTER.liftShare(BREEZE_GUST));
        assertEquals(0F, DebrisKind.BLADES.liftShare(BREEZE_GUST));
        assertEquals(0F, DebrisKind.TWIGS.liftShare(BREEZE_GUST));
        assertEquals(DebrisKind.PETALS.start(), DebrisKind.lowestStart());
    }

    @Test
    void heavierKindsWaitForMoreWindFallFasterAndRiseLess() {
        var kinds = DebrisKind.values();
        for (int i = 1; i < kinds.length; i++) {
            var lighter = kinds[i - 1];
            var heavier = kinds[i];
            assertTrue(heavier.start() > lighter.start(), heavier.name());
            assertTrue(heavier.flight() > lighter.flight(), heavier.name());
            assertTrue(heavier.fall() > lighter.fall(), heavier.name());
            assertTrue(heavier.loft() < lighter.loft(), heavier.name());
        }
    }

    @Test
    void theWindPicksEachUpBeforeItCanHoldItUp() {
        // Or a piece would be lifted straight into the air, with no tumbling along the ground first
        for (var kind : DebrisKind.values())
            assertTrue(kind.flight() > kind.start(), kind.name());
    }

    @Test
    void wetGroundHoldsGrassAndTwigsMoreThanPetals() {
        for (var kind : DebrisKind.values()) {
            assertEquals(kind.liftShare(0.9F), kind.liftShare(0.9F, 0F), 1.0E-6F);
            assertEquals(kind.liftShare(0.9F) * kind.wetLift(), kind.liftShare(0.9F, 1F), 1.0E-6F);
            // Out of range wetness is taken as its nearest end
            assertEquals(kind.liftShare(0.9F, 1F), kind.liftShare(0.9F, 5F), 1.0E-6F);
        }
        assertTrue(DebrisKind.PETALS.wetLift() > DebrisKind.BLADES.wetLift());
        assertTrue(DebrisKind.LITTER.wetLift() > DebrisKind.TWIGS.wetLift());
    }

    @Test
    void anUnknownWindLiftsNothing() {
        for (var kind : DebrisKind.values()) {
            assertEquals(0F, kind.liftShare(Float.NaN), kind.name());
            assertEquals(0F, kind.liftShare(Float.NaN, 0.5F), kind.name());
            assertEquals(kind.liftShare(0.9F), kind.liftShare(0.9F, Float.NaN), kind.name() + ": unknown wetness is dry");
        }
    }
}
