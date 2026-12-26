// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/effects/clouds/CloudArenaTests.java @ 407a7092ce

package org.orecruncher.dsurround.effects.clouds;

import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.lib.random.Randomizer;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for the clouds' slots: each section's vertices where its slot is, zeros everywhere else, and a GPU buffer kept
 * by {@link CloudArena#sync} always the same, however slots are reused, grown, freed or packed.
 */
public class CloudArenaTests {

    private static final int VB = CloudSections.VERTEX_BYTES;

    /**
     * A GPU buffer, made anew full of garbage, so a range not uploaded shows; counting the bytes uploaded
     */
    private static final class Mirror implements CloudArena.Gpu {
        byte[] bytes = new byte[0];
        int generation = -1;
        long uploaded;

        void sync(CloudArena arena) {
            this.uploaded = 0;
            this.generation = arena.sync(this, this.generation);
        }

        @Override
        public boolean ensure(ByteBuffer whole) {
            if (this.bytes.length >= whole.remaining())
                return false;
            this.bytes = new byte[whole.remaining() + 64];
            Arrays.fill(this.bytes, (byte) 0x55);
            this.uploaded += whole.remaining();
            whole.duplicate().get(this.bytes, 0, whole.remaining());
            return true;
        }

        @Override
        public void write(int offset, ByteBuffer data) {
            this.uploaded += data.remaining();
            data.duplicate().get(this.bytes, offset, data.remaining());
        }

        void assertSame(CloudArena arena) {
            var drawn = ByteBuffer.wrap(this.bytes, 0, arena.extent() * VB).slice();
            assertEquals(arena.contents(), drawn.order(ByteOrder.nativeOrder()), "the GPU's copy");
        }
    }

    /**
     * Vertices made of one number each, so whose they are shows, as the writer hands them over
     */
    private static final class Source {
        final int[] ints = new int[8192 * VB / 4];

        int[] fill(int id, int vertices) {
            Arrays.fill(this.ints, 0, vertices * VB / 4, id);
            return this.ints;
        }
    }

    /**
     * Checks every slot holds its own vertices, and nothing else is anything but zeros
     */
    private static void assertHolds(CloudArena arena, List<CloudArena.Slot> slots, int[] ids) {
        var contents = arena.contents();
        boolean[] owned = new boolean[arena.extent()];
        int live = 0;
        for (int s = 0; s < slots.size(); s++) {
            var slot = slots.get(s);
            if (slot.size < 0) {
                assertEquals(0, slot.used);
                continue;
            }
            live += slot.used;
            for (int v = slot.offset; v < slot.offset + slot.used; v++) {
                assertFalse(owned[v], "slots overlap");
                owned[v] = true;
                assertEquals(ids[s], contents.getInt(v * VB), "slot " + s);
            }
        }
        for (int v = 0; v < arena.extent(); v++)
            if (!owned[v])
                for (int b = 0; b < VB; b += 4)
                    assertEquals(0, contents.getInt(v * VB + b), "room is zeros");
        assertEquals(live, arena.live());
        // The runs drawn are the slots' used parts, each once
        var expected = new java.util.TreeMap<Integer, Integer>();
        for (var slot : slots)
            if (slot.size >= 0 && slot.used > 0)
                expected.put(slot.offset, slot.used);
        var runs = new java.util.TreeMap<Integer, Integer>();
        var firsts = arena.firsts().duplicate();
        var counts = arena.counts().duplicate();
        assertEquals(firsts.remaining(), counts.remaining());
        while (firsts.hasRemaining())
            assertNull(runs.put(firsts.get(), counts.get()), "a run twice");
        assertEquals(expected, runs, "the runs drawn");
    }

    @Test
    void keepsEverySlotAndItsUploadRight() {
        var arena = new CloudArena();
        var source = new Source();
        var gpu = new Mirror();
        var random = Randomizer.create(31);
        var slots = new ArrayList<CloudArena.Slot>();
        int[] ids = new int[300];
        for (int s = 0; s < ids.length; s++)
            slots.add(new CloudArena.Slot());
        int nextId = 1;
        for (int round = 0; round < 300; round++) {
            // Some sections built again, larger, smaller or empty; some leaving the grid
            for (int n = 0; n < 40; n++) {
                int s = random.nextInt(slots.size());
                var slot = slots.get(s);
                if (random.nextInt(10) == 0) {
                    arena.release(slot);
                    continue;
                }
                int vertices = random.nextInt(8) == 0 ? 0 : 4 * (1 + random.nextInt(round % 50 == 0 ? 1500 : 150));
                ids[s] = nextId++;
                arena.put(slot, source.fill(ids[s], vertices), vertices);
            }
            if (round % 7 == 0)
                arena.packIfSparse(slots);
            assertHolds(arena, slots, ids);
            gpu.sync(arena);
            gpu.assertSame(arena);
        }
    }

    @Test
    void uploadsOnlyWhatChanged() {
        var arena = new CloudArena();
        var source = new Source();
        var gpu = new Mirror();
        var slots = new ArrayList<CloudArena.Slot>();
        for (int s = 0; s < 200; s++) {
            var slot = new CloudArena.Slot();
            slots.add(slot);
            arena.put(slot, source.fill(s + 1, 200), 200);
        }
        gpu.sync(arena);
        // Made with the whole buffer, room past the slots included
        long all = (long) arena.extent() * VB;
        assertTrue(gpu.uploaded >= all);
        // One section, then a few far apart
        arena.put(slots.get(50), source.fill(1000, 180), 180);
        gpu.sync(arena);
        gpu.assertSame(arena);
        assertEquals(200L * VB, gpu.uploaded, "its slot's used part, as it was");
        for (int s = 0; s < 200; s += 40)
            arena.put(slots.get(s), source.fill(2000 + s, 200), 200);
        gpu.sync(arena);
        gpu.assertSame(arena);
        assertTrue(gpu.uploaded < all / 4, gpu.uploaded + " of " + all);
        gpu.sync(arena);
        assertEquals(0, gpu.uploaded, "nothing new");
    }

    @Test
    void packsOnceHalfIsFree() {
        var arena = new CloudArena();
        var source = new Source();
        var gpu = new Mirror();
        var slots = new ArrayList<CloudArena.Slot>();
        int[] ids = new int[200];
        for (int s = 0; s < ids.length; s++) {
            var slot = new CloudArena.Slot();
            slots.add(slot);
            ids[s] = s + 1;
            arena.put(slot, source.fill(ids[s], 400), 400);
        }
        gpu.sync(arena);
        int before = arena.extent();
        arena.packIfSparse(slots);
        assertEquals(before, arena.extent(), "nothing free, nothing packed");
        for (int s = 0; s < ids.length; s += 4)
            for (int t = s; t < s + 3; t++)
                arena.release(slots.get(t));
        assertTrue(arena.isSparse());
        int generation = arena.generation();
        arena.packIfSparse(slots);
        assertNotEquals(generation, arena.generation(), "moved, so uploaded whole");
        assertEquals(before / 4, arena.extent());
        assertHolds(arena, slots, ids);
        gpu.sync(arena);
        gpu.assertSame(arena);
    }

    @Test
    void startsOverOnReset() {
        var arena = new CloudArena();
        var source = new Source();
        var gpu = new Mirror();
        var slot = new CloudArena.Slot();
        arena.put(slot, source.fill(7, 400), 400);
        gpu.sync(arena);
        arena.reset();
        assertEquals(0, arena.extent());
        assertEquals(0, arena.live());
        var again = new CloudArena.Slot();
        arena.put(again, source.fill(8, 40), 40);
        gpu.sync(arena);
        gpu.assertSame(arena);
        assertHolds(arena, java.util.Collections.singletonList(again), new int[]{8});
    }
}
