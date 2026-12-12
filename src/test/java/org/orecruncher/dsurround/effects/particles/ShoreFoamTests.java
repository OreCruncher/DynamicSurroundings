// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.effects.particles;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A wave's foam: up the shore and back over its life, fading in as it rolls in and out from the top of the wave on
 */
public class ShoreFoamTests {

    @Test
    void itRunsUpTheShoreAndBack() {
        assertEquals(0F, ShoreFoam.reachAt(0F), 1e-6F);
        assertEquals(1F, ShoreFoam.reachAt(0.5F), 1e-3F);
        assertEquals(0F, ShoreFoam.reachAt(1F), 1e-3F);
        assertTrue(ShoreFoam.reachAt(0.25F) > 0.5F, "quickly up, slowing to the top");
    }

    @Test
    void itFadesInAndThinsFromTheTop() {
        assertEquals(0F, ShoreFoam.alphaAt(0F), 1e-6F);
        assertTrue(ShoreFoam.alphaAt(0.4F) > ShoreFoam.alphaAt(0.1F));
        assertTrue(ShoreFoam.alphaAt(0.9F) < ShoreFoam.alphaAt(0.5F));
        assertEquals(0F, ShoreFoam.alphaAt(1F), 1e-6F);
    }
}
