// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.effects.precipitation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.orecruncher.dsurround.lib.random.Randomizer;
import org.orecruncher.dsurround.runtime.weather.Wind;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for the dust's quads built on threads of their own: as the 26.x line's DropMeshesTests, for its shares
 */
public class DustQuadsTests {

    private static final class Desert implements IColumnSource {
        @Override
        public int groundHeight(int x, int z) {
            return 64;
        }

        @Override
        public PrecipitationKind precipitation(int x, int y, int z) {
            return PrecipitationKind.DUST;
        }

        @Override
        public int light(int x, int y, int z) {
            return 0xF000F0;
        }

        @Override
        public int dustColor(int x, int y, int z) {
            return 0xC08040;
        }

        @Override
        public int fallbackDustColor(int x, int y, int z) {
            return 0xC08040;
        }
    }

    private static PrecipitationField storm() {
        var field = new PrecipitationField(4000);
        field.setDustMotes(true);
        var random = Randomizer.create(5);
        for (int t = 0; t < 40; t++)
            field.tick(new Desert(), 0.5, 70.5, 0.5, 1F, 1F, new Wind(), random);
        return field;
    }

    @Test
    @Timeout(30)
    void aFrameGivenUpStopsItsBuildsAndTheNextIsBuiltWhole() {
        var field = storm();
        assertTrue(field.moteCount() > 100, "a storm of motes");
        var view = new DropRenderer.View(0.5, 70.5, 0.5, -1F, 0F, 0F, 0F, 1F, 0F, 0F, null, 0F, 1.62F, 0F, 0F);
        var quads = new DustQuads();
        quads.start(field, view, 0.4F, true);
        // Given up: before the field changes, or the next frame's start
        quads.await();
        for (int part = 0; part < DustQuads.PARTS; part++)
            assertTrue(quads.isStopped(part), "part " + part + " stopped");

        // The next frame's builds aren't stopped, and are drawn whole: the grains of one build, in order
        quads.start(field, view, 0.4F, true);
        for (int part = 0; part < DustQuads.PARTS; part++)
            assertFalse(quads.isStopped(part), "part " + part + " stopped");
        quads.prepare(field, view, 0.4F, true);
        var whole = new DropRenderer.Quads();
        DropRenderer.buildMotes(field, whole, view, 0.4F);
        var all = new java.util.ArrayList<Integer>();
        for (int part = 0; part < DustQuads.PARTS; part++)
            for (int value : quads.motes(part).written())
                all.add(value);
        assertArrayEquals(whole.written(), all.stream().mapToInt(Integer::intValue).toArray());
    }

    @Test
    @Timeout(30)
    void aPartForAnotherCameraIsBuiltHereAndItsThreadStopped() {
        var field = storm();
        var view = new DropRenderer.View(0.5, 70.5, 0.5, -1F, 0F, 0F, 0F, 1F, 0F, 0F, null, 0F, 1.62F, 0F, 0F);
        var quads = new DustQuads();
        quads.start(field, view, 0.4F, true);
        // A different partial tick: the builds aren't for this frame, so every part is written here
        int before = quads.builtHere();
        quads.prepare(field, view, 0.6F, true);
        assertEquals(DustQuads.PARTS, quads.builtHere() - before);
        for (int part = 0; part < DustQuads.PARTS; part++)
            assertTrue(quads.isStopped(part), "part " + part + " left to build on");
        var whole = new DropRenderer.Quads();
        DropRenderer.buildMotes(field, whole, view, 0.6F);
        int count = 0;
        for (int part = 0; part < DustQuads.PARTS; part++)
            count += quads.motes(part).count();
        assertEquals(whole.count(), count, "what was written here is the whole");
        quads.await();
    }
}
