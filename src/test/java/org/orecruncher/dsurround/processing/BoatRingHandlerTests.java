// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/processing/BoatRingHandlerTests.java @ d3c3c35165

package org.orecruncher.dsurround.processing;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class BoatRingHandlerTests {

    @Test
    void boatsTakeTurnsRatherThanKeepingTime() {
        assertTrue(BoatRingHandler.ringDue(40, 0, 40));
        assertFalse(BoatRingHandler.ringDue(40, 1, 40));
        assertTrue(BoatRingHandler.ringDue(39, 1, 40));
    }

    @Test
    void aFasterBoatsRingsComeSoonerAndAtLeastOneTickApart() {
        assertTrue(BoatRingHandler.wakeTicks(0.4D) < BoatRingHandler.wakeTicks(0.1D));
        assertEquals(1, BoatRingHandler.wakeTicks(10D));
    }

    @Test
    void aFasterBoatsRingsSpreadFasterUpToALimit() {
        assertTrue(BoatRingHandler.wakeSize(0.3D) > BoatRingHandler.wakeSize(0.1D));
        assertEquals(BoatRingHandler.wakeSize(5D), BoatRingHandler.wakeSize(50D));
    }
}
