// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/effects/seasons/LeafPatchesTests.java @ 0656894b4f

package org.orecruncher.dsurround.effects.seasons;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.*;

class LeafPatchesTests {

    @Test
    void theSamePlaceIsAlwaysTheSamePatch() {
        assertEquals(LeafPatches.patch(123, -456), LeafPatches.patch(123, -456));
        assertEquals(LeafPatches.block(1, 70, -3), LeafPatches.block(1, 70, -3));
        assertNotEquals(LeafPatches.block(1, 70, -3), LeafPatches.block(1, 71, -3));
    }

    @Test
    void patchesAreAboutACrownsSize() {
        // Over a 200x200 area, as many patches as cells, give or take, and each of a size a tree's crown could fill
        var sizes = new HashMap<Long, Integer>();
        for (int x = 0; x < 200; x++)
            for (int z = 0; z < 200; z++)
                sizes.merge(LeafPatches.patch(x, z), 1, Integer::sum);
        double cells = (200D / LeafPatches.CELL) * (200D / LeafPatches.CELL);
        assertTrue(sizes.size() > cells * 0.8 && sizes.size() < cells * 1.3, "patches " + sizes.size());
        double mean = 40000D / sizes.size();
        assertTrue(mean > 15 && mean < 35, "mean size " + mean);
    }

    @Test
    void neighborsMostlyShareTheirPatch() {
        int same = 0;
        int total = 0;
        for (int x = -100; x < 100; x++) {
            for (int z = -100; z < 100; z++) {
                total++;
                if (LeafPatches.patch(x, z) == LeafPatches.patch(x + 1, z))
                    same++;
            }
        }
        assertTrue(same > total * 0.7, "shared " + same + " of " + total);
    }

    @Test
    void patchesAreNotSquares() {
        // A cell's blocks don't all belong to one patch
        var patches = new HashSet<Long>();
        for (int x = 0; x < LeafPatches.CELL; x++)
            for (int z = 0; z < LeafPatches.CELL; z++)
                patches.add(LeafPatches.patch(10 * LeafPatches.CELL + x, 7 * LeafPatches.CELL + z));
        assertTrue(patches.size() > 1);
    }

    @Test
    void unitsAreFromZeroUpToOne() {
        for (int i = 0; i < 1000; i++) {
            long hash = LeafPatches.block(i, i * 7, -i);
            for (int shift = 0; shift <= 48; shift += 16) {
                float unit = LeafPatches.unit(hash, shift);
                assertTrue(unit >= 0F && unit < 1F);
            }
        }
    }
}
