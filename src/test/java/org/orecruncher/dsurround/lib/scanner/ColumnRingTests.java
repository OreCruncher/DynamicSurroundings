// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/lib/scanner/ColumnRingTests.java @ f6cf127207

package org.orecruncher.dsurround.lib.scanner;

import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.lib.random.Randomizer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ColumnRingTests {

    private static long pack(int x, int z) {
        return (long) x << 32 | (z & 0xFFFFFFFFL);
    }

    /**
     * The columns of the area with its corner at (originX, originZ), worked out plainly
     */
    private static Set<Long> area(boolean disc, int radius, int originX, int originZ) {
        var columns = new HashSet<Long>();
        for (int dz = -radius; dz <= radius; dz++)
            for (int dx = -radius; dx <= radius; dx++)
                if (!disc || ColumnRing.inDisc(dx, dz, radius))
                    columns.add(pack(originX + radius + dx, originZ + radius + dz));
        return columns;
    }

    private static void checkMoves(boolean disc, int radius) {
        var ring = disc ? ColumnRing.disc(radius) : ColumnRing.square(radius);
        var random = Randomizer.create(radius * 31L + (disc ? 1 : 0));
        Set<Long> held = new HashSet<>();
        int originX = 0, originZ = 0;
        for (int step = 0; step < 400; step++) {
            // Mostly a block or two, sometimes diagonally, now and then a jump past the area's width
            int roll = random.nextInt(20);
            int dx, dz;
            if (roll == 0) {
                dx = radius * 3 + random.nextInt(50);
                dz = -random.nextInt(radius * 3);
            } else {
                dx = random.nextInt(5) - 2;
                dz = random.nextInt(5) - 2;
            }
            if (step == 0) {
                dx = 1000;
                dz = -1000;
            }
            originX += dx;
            originZ += dz;
            var expected = area(disc, radius, originX, originZ);

            List<Long> entered = new ArrayList<>();
            List<Long> left = new ArrayList<>();
            boolean moved = ring.moveTo(originX, originZ,
                    (slot, x, z) -> {
                        assertFalse(ring.holds(slot, x, z), "an entering column isn't in its slot yet");
                        assertEquals(ring.slot(x, z), slot);
                        entered.add(pack(x, z));
                    },
                    (slot, x, z) -> {
                        assertTrue(ring.holds(slot, x, z), "a leaving column is still in its slot");
                        left.add(pack(x, z));
                    });
            assertEquals(dx != 0 || dz != 0, moved);

            var wantEntered = new HashSet<>(expected);
            wantEntered.removeAll(held);
            var wantLeft = new HashSet<>(held);
            wantLeft.removeAll(expected);
            assertEquals(wantEntered.size(), entered.size(), "each entering column once, step " + step);
            assertEquals(wantEntered, new HashSet<>(entered), "step " + step);
            assertEquals(wantLeft.size(), left.size(), "each leaving column once, step " + step);
            assertEquals(wantLeft, new HashSet<>(left), "step " + step);

            held = expected;
            int count = 0;
            for (int z = originZ - 2; z < originZ + ring.size() + 2; z++)
                for (int x = originX - 2; x < originX + ring.size() + 2; x++) {
                    boolean in = expected.contains(pack(x, z));
                    assertEquals(in, ring.inArea(x, z), x + ", " + z);
                    if (in) {
                        count++;
                        assertTrue(ring.holds(ring.index(x, z), x, z), "held " + x + ", " + z);
                    }
                }
            assertEquals(ring.columns(), count);
        }
    }

    @Test
    void theSquareFollowsTheCamera() {
        checkMoves(false, 1);
        checkMoves(false, 5);
        checkMoves(false, 12);
    }

    @Test
    void theDiscFollowsTheCamera() {
        checkMoves(true, 1);
        checkMoves(true, 6);
        checkMoves(true, 16);
    }

    @Test
    void refreshingLeavesOutWhatJustCameIn() {
        int radius = 4;
        var ring = ColumnRing.square(radius);
        int size = ring.size();
        ring.moveTo(0, 0, (slot, x, z) -> {
        }, null);
        // Every row, the tick everything came in: none visited
        Set<Long> visited = new HashSet<>();
        ring.refreshRows(size, (slot, x, z) -> visited.add(pack(x, z)));
        assertTrue(visited.isEmpty());

        // A column east: every row but the new column
        ring.moveTo(1, 0, (slot, x, z) -> {
        }, null);
        ring.refreshRows(size, (slot, x, z) -> visited.add(pack(x, z)));
        assertEquals(size * (size - 1), visited.size());
        for (int z = 0; z < size; z++)
            assertFalse(visited.contains(pack(size, z)));

        // Standing still: the rows taken in turn, all of them within the turns
        visited.clear();
        int rows = ColumnRing.rowsPerTick(size, 3);
        for (int t = 0; t < 3; t++) {
            ring.moveTo(1, 0, (slot, x, z) -> fail("didn't move"), null);
            ring.refreshRows(rows, (slot, x, z) -> assertTrue(visited.add(pack(x, z)), "once each"));
        }
        assertEquals(size * size, visited.size());
    }

    @Test
    void flagsAreGoneThroughOnceAndLostWithTheColumn() {
        var ring = ColumnRing.square(3);
        ring.moveTo(0, 0, (slot, x, z) -> {
        }, null);
        ring.flag(1, 1, 1);
        ring.flag(1, 1, 2);
        ring.flag(2, 2, 1);
        ring.flag(0, 0, 1);
        ring.flag(100, 100, 1); // outside: ignored
        ring.unflag(ring.slot(2, 2), 1);

        // The corner column leaves as the area moves east, and its slot takes a new one
        ring.moveTo(1, 0, (slot, x, z) -> {
        }, null);
        List<String> seen = new ArrayList<>();
        ring.drainFlags((slot, x, z, flags) -> seen.add(x + "," + z + ":" + flags));
        assertEquals(Collections.singletonList("1,1:3"), seen);
        ring.drainFlags((slot, x, z, flags) -> fail("drained already"));

        // A chunk's columns in the area
        ring.flagChunk(0, 0, 4);
        int[] count = {0};
        ring.drainFlags((slot, x, z, flags) -> {
            assertEquals(4, flags);
            count[0]++;
        });
        assertEquals(7 * 7, count[0]);
    }

    @Test
    void aSlotFlaggedAgainWhileDrainedIsGoneThroughNextTime() {
        var ring = ColumnRing.square(3);
        ring.moveTo(0, 0, (slot, x, z) -> {
        }, null);
        for (int z = 0; z < 7; z++)
            for (int x = 0; x < 7; x++)
                ring.flag(x, z, 1);
        // Every other column can't be read yet, and is flagged again as it is gone through
        Set<Long> first = new HashSet<>();
        ring.drainFlags((slot, x, z, flags) -> {
            first.add(pack(x, z));
            if (((x + z) & 1) == 0)
                ring.flagSlot(slot, 1);
        });
        assertEquals(49, first.size(), "each once, none lost to those flagged again");
        Set<Long> second = new HashSet<>();
        ring.drainFlags((slot, x, z, flags) -> assertTrue(second.add(pack(x, z))));
        assertEquals(25, second.size());
        for (long c : second)
            assertEquals(0, ((int) (c >> 32) + (int) c) & 1);
        ring.drainFlags((slot, x, z, flags) -> fail("none left"));
    }

    @Test
    void aSlotThatLostItsFlagsIsListedOnceWhenFlaggedAgain() {
        // Every column flagged, then the area moving with the columns coming in flagged again (as a survey flags those
        // it can't read yet), and a column unflagged and flagged again: a slot given a new column, or unflagged, before
        // the drain was listed a second time, and the list outgrew the area (the biome survey after a world change, its
        // chunks not loaded yet: ArrayIndexOutOfBoundsException)
        var ring = ColumnRing.square(3);
        ring.moveTo(0, 0, (slot, x, z) -> {
        }, null);
        for (int z = 0; z < 7; z++)
            for (int x = 0; x < 7; x++)
                ring.flag(x, z, 1);
        for (int step = 1; step <= 20; step++) {
            List<Integer> entered = new ArrayList<>();
            ring.moveTo(step, 0, (slot, x, z) -> entered.add(slot), null);
            for (int slot : entered)
                ring.flagSlot(slot, 1);
            ring.unflag(ring.slot(step, 0), 1);
            ring.flag(step, 0, 2);
        }
        Set<Long> seen = new HashSet<>();
        ring.drainFlags((slot, x, z, flags) -> assertTrue(seen.add(pack(x, z)), "each once"));
        assertEquals(49, seen.size());
        for (long c : seen)
            assertTrue((int) (c >> 32) >= 20 && (int) (c >> 32) < 27, "only what is in the area");
        ring.drainFlags((slot, x, z, flags) -> fail("none left"));
    }

    @Test
    void clearingForgetsTheArea() {
        var ring = ColumnRing.disc(5);
        ring.moveTo(10, 10, (slot, x, z) -> {
        }, null);
        assertTrue(ring.hasArea());
        ring.flag(15, 15, 1);
        ring.clear();
        assertFalse(ring.hasArea());
        assertEquals(-1, ring.index(15, 15));
        ring.drainFlags((slot, x, z, flags) -> fail("forgotten"));
        int[] entered = {0};
        ring.moveTo(10, 10, (slot, x, z) -> entered[0]++, (slot, x, z) -> fail("nothing held"));
        assertEquals(ring.columns(), entered[0]);
    }
}
