// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.client.fx.particle;

import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.lib.mc.RandomSource;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Frost breath as a soft puff is still the game's cloud: its frames, size and life.
 */
public class ParticleFrostBreathTests {

    @Test
    void stepsThroughTheCloudsFramesLargestFirst() {
        for (int lifetime = 17; lifetime <= 66; lifetime++) {
            assertEquals(ParticleFrostBreath.FRAMES - 1, ParticleFrostBreath.frame(0, lifetime), "the largest when new");
            int last = ParticleFrostBreath.FRAMES - 1;
            for (int age = 1; age <= lifetime; age++) {
                final int frame = ParticleFrostBreath.frame(age, lifetime);
                assertTrue(frame <= last && frame >= 0, "never grows back");
                last = frame;
            }
            assertEquals(0, last, "the smallest at the end");
        }
    }

    @Test
    void keepsTheCloudsSizeAndLife() {
        final RandomSource random = RandomSource.create(42L);
        for (int i = 0; i < 1000; i++) {
            final ParticleFrostBreath grown = new ParticleFrostBreath(null, 0D, 64D, 0D, 0D, 0D, 0.01D, false, random);
            final float size = grown.getQuadSize(grown.lifetime() / 32F);
            assertTrue(size >= ParticleFrostBreath.MIN_SIZE && size <= ParticleFrostBreath.MIN_SIZE
                    + ParticleFrostBreath.SIZE_RANGE, "a grown mob's puff, half its width " + size);
            assertTrue(grown.lifetime() >= 17 && grown.lifetime() <= 66, "the cloud's life, " + grown.lifetime());
            assertEquals(size, grown.getQuadSize(1F * grown.lifetime()), 1E-6F, "the same size once grown");
            assertTrue(grown.getQuadSize(0F) < size, "grows to it first");

            final ParticleFrostBreath child = new ParticleFrostBreath(null, 0D, 64D, 0D, 0D, 0D, 0.01D, true, random);
            assertTrue(child.getQuadSize(1F * child.lifetime()) <= (ParticleFrostBreath.MIN_SIZE + ParticleFrostBreath.SIZE_RANGE) / 2F,
                    "a child's is half the size");
        }
    }
}
