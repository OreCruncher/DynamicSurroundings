// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/effects/actors/ShynessTests.java @ 592a40e649

package org.orecruncher.dsurround.effects.actors;

import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.lib.random.Randomizer;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for how wisps and apparitions keep away from a player, and where they show again
 */
public class ShynessTests {

    @Test
    void itGoesOutAsAPlayerComesNearThenShowsAgain() {
        var shy = new Shyness(10F, 20F);
        assertEquals(1F, shy.shown());
        assertFalse(shy.tick(true));
        int ticks = 1;
        while (!shy.tick(false))
            ticks++;
        // Out over its time going out, then nothing shows, and it shows again over its time showing
        assertEquals(10, ticks);
        assertEquals(0F, shy.shown());
        for (int i = 0; i < 10; i++)
            shy.tick(false);
        assertEquals(0.5F, shy.shown(), 1e-6F);
    }

    @Test
    void itGoesOutQuicklyWhenItHadOnlyJustShown() {
        var shy = new Shyness(10F, 20F);
        shy.tick(true);
        while (!shy.tick(false)) {
            // going out
        }
        shy.tick(false);
        shy.tick(true);
        int ticks = 1;
        while (!shy.tick(false))
            ticks++;
        assertEquals(1, ticks);
    }

    @Test
    void theFarthestHauntComesFirst() {
        var haunts = new Haunts(Randomizer.create(42L), 0D, 0D, 12F, 24F, 600, 1200);
        for (float age : new float[]{0F, 700F, 2000F})
            for (double[] at : new double[][]{{0, 0}, {30, -5}, {-20, 20}}) {
                var order = haunts.farthestFirst(age, at[0], at[1]);
                double last = Double.MAX_VALUE;
                var seen = new boolean[Haunts.COUNT];
                for (int shift : order) {
                    int haunt = haunts.at(age, shift);
                    assertFalse(seen[shift]);
                    seen[shift] = true;
                    double distance = Math.hypot(haunts.x(haunt) - at[0], haunts.z(haunt) - at[1]);
                    assertTrue(distance <= last + 1e-9, "farthest first");
                    last = distance;
                }
            }
    }
}
