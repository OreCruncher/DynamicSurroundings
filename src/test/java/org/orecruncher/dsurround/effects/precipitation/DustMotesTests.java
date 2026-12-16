// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.effects.precipitation;

import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.lib.random.Randomizer;


import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for the dust storm's motes: their shades and size, as this line's dust sheets had them
 */
public class DustMotesTests {

    private static final int SAND = 0xDBD3A0;

    @Test
    void theShadesAreTheSheetsGrainsTinted() {
        // The sheets' grains on white dust are their own colors
        assertEquals(0xFFFFFF, DustMotes.shadeOf(0xFFFFFF, 0));
        assertEquals(0xBFBFBF, DustMotes.shadeOf(0xFFFFFF, 1));
        assertEquals(0x404040, DustMotes.shadeOf(0xFFFFFF, 3));
        int earth = DustMotes.shadeOf(0xFFFFFF, 4);
        assertEquals(82, earth >> 16, 1);
        assertEquals(74, (earth >> 8) & 0xFF, 1);
        assertEquals(41, earth & 0xFF, 1);
        // Never brighter than the dust
        for (int shade = 0; shade < DustMotes.shades(); shade++) {
            int c = DustMotes.shadeOf(SAND, shade);
            assertTrue((c >> 16) <= (SAND >> 16) && ((c >> 8) & 0xFF) <= ((SAND >> 8) & 0xFF) && (c & 0xFF) <= (SAND & 0xFF));
        }
    }

    @Test
    void mostAreTheDustsOwnColorOrALittleDarker() {
        int[] counts = new int[DustMotes.shades()];
        int n = 0;
        for (int seed = 0; seed < 4000; seed++)
            for (int grain = 0; grain < DustMotes.GRAINS; grain++, n++)
                counts[DustMotes.shadeFor(DustMotes.hash(seed, grain, 3))]++;
        // The sheets' shares
        for (int shade = 0; shade < DustMotes.shades(); shade++)
            assertEquals(DustMotes.WEIGHTS[shade] / (float) DustMotes.TOTAL, counts[shade] / (float) n, 0.01F, "shade " + shade);
    }

    @Test
    void aClustersGrainsAreSpreadAboutItsMote() {
        var random = Randomizer.create(4);
        float[] sums = new float[3];
        int n = 0;
        for (int m = 0; m < 2000; m++) {
            int seed = DustMotes.seed(random.nextFloat());
            for (int grain = 0; grain < DustMotes.GRAINS; grain++, n++) {
                for (int axis = 0; axis < 3; axis++) {
                    float offset = DustMotes.offset(DustMotes.hash(seed, grain, axis));
                    assertTrue(Math.abs(offset) <= DustMotes.CLUSTER_RADIUS);
                    sums[axis] += offset;
                }
            }
        }
        for (float sum : sums)
            assertEquals(0F, sum / n, 0.02F, "centered on the mote");
        // The same mote, the same cluster
        assertEquals(DustMotes.hash(1234, 5, 2), DustMotes.hash(1234, 5, 2));
        assertNotEquals(DustMotes.hash(1234, 5, 2), DustMotes.hash(1235, 5, 2));
    }

    @Test
    void theyAreLitAsTheSheetsWere() {
        // A quarter of the way to full light, sky and block alike
        assertEquals(60 | 60 << 16, DustMotes.brightened(0));
        assertEquals(240 | 240 << 16, DustMotes.brightened(240 | 240 << 16));
        assertEquals(120 | 60 << 16, DustMotes.brightened(80));
    }

    @Test
    void aMoteIsAboutTheSheetsGrain() {
        // A pixel of a 64-pixel sheet a block across
        float grain = 1F / 64F;
        assertEquals(grain, DropRenderer.moteHalfSize(0.5F) * 2F, grain / 2F);
    }

    @Test
    void motesCloseByAreNotDrawn() {
        assertEquals(0F, DropRenderer.moteNearFade(DropRenderer.MOTE_NEAR_HIDDEN * 0.9F, 0F, 0F));
        assertEquals(1F, DropRenderer.moteNearFade(0F, 0F, DropRenderer.MOTE_NEAR_HIDDEN + DropRenderer.MOTE_NEAR_FADE));
    }
}
