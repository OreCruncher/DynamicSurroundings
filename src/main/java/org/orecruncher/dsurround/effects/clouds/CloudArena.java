// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/clouds/CloudArena.java @ 32a16ca34f
// 26.x not taken: 284b1e1d19 LWJGL 3's MemoryUtil: LWJGL 2 has none, so vertices come as ints and are copied through an IntBuffer view, a native bulk copy as Java 8 has it; and a GPU buffer is made with the whole of this one (glBufferData), not made empty then written

package org.orecruncher.dsurround.effects.clouds;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import org.lwjgl.BufferUtils;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.Arrays;

/**
 * One part of the clouds' vertices (settled or changing) for every section, each section in a slot of its own, kept
 * as the vertex buffer holds them: so when a few sections are built again, only their slots are copied and uploaded,
 * not every vertex. Before this, every rebuild laid all the sections out again and uploaded the lot (several MB in a
 * storm, several times a second).
 * <p>
 * Slots come in sizes a quarter of an octave apart, from four quads, and a section keeps its slot while what it holds
 * fits and isn't much smaller. What a slot doesn't use, and a free slot, is zeros: four vertices at one place, a quad
 * with no area. Each slot's used part is drawn as a run of its own in one call ({@link #firsts}, {@link #counts}), as
 * drawing the whole buffer up to {@link #extent} doubled the clouds' GPU time in a storm (BENCHMARKS.md, 2026-12-17);
 * 26.x does the same where its device has a multi-draw. Freed slots are reused by size (or a little bigger); once a
 * third of the buffer is free, the slots are packed together again.
 * <p>
 * {@link #sync} brings a GPU buffer up to date: only the ranges written since, or all of it when the slots moved (the
 * buffer grew or was packed) or the GPU buffer is new. Render thread only.
 */
final class CloudArena {

    /**
     * Where {@link #sync} uploads to
     */
    interface Gpu {
        /**
         * Makes the buffer at least as large as {@code whole}, with its contents, if it isn't already
         *
         * @param whole every byte of the arena, zeros past what is drawn
         * @return true if it was made anew, with {@code whole} in it
         */
        boolean ensure(@Nonnull ByteBuffer whole);

        void write(int offset, @Nonnull ByteBuffer data);
    }

    /**
     * A section's place in the buffer: where its slot starts and its size class, in vertices, and how much of it is
     * used; no slot while the size class is negative
     */
    static final class Slot {
        int offset;
        int size = -1;
        int used;
    }

    private static final int VERTEX_BYTES = CloudSections.VERTEX_BYTES;
    private static final int VERTEX_INTS = VERTEX_BYTES / 4;
    // Slot sizes in vertices, from 16, a quarter of an octave apart, each a whole number of quads; and how many sizes
    // too big a section's slot may be before it takes a smaller one
    private static final int[] SIZES = new int[48];
    private static final int SLACK = 2;
    // Ranges closer than this, in vertices, are uploaded as one
    private static final int MERGE_GAP = 256;
    // Past this many ranges waiting, the whole is uploaded instead
    private static final int MAX_PENDING = 4096;
    // Packed again once more than a third is free, past this many vertices
    private static final int PACK_FROM = 32 * 1024;
    // Zeros, copied over what a slot no longer uses
    private static final int[] ZEROS = new int[1024 * VERTEX_INTS];

    static {
        for (int k = 0; k < SIZES.length; k++)
            SIZES[k] = ((int) Math.round(16D * Math.pow(2D, k / 4D)) + 3) & ~3;
    }

    private ByteBuffer buffer = allocate(16 * 1024);
    private IntBuffer ints = this.buffer.asIntBuffer();
    // What the slots are packed into, kept to be used again, as the buffer is after: allocating a new one each time
    // (megabytes, zeroed by Java) was most of a pack's 1-3 ms on 26.x; and how far into it was written when last used
    @Nullable
    private ByteBuffer spare;
    private int spareEnd;
    // The vertices handed out to slots, used or not; those in use; those in free slots
    private int end;
    private int live;
    private int free;
    private final IntArrayList[] freeSlots = new IntArrayList[SIZES.length];
    // Goes up whenever the slots move or too much waits, so a GPU buffer takes the whole again
    private int generation;
    // Ranges written since the last sync: offset in the high half, length in the low, in vertices
    private final LongArrayList pending = new LongArrayList();
    // The slots in use, by where they start: how many vertices each holds. Drawn each as a run of its own, so the room
    // in slots isn't drawn at all (glMultiDrawArrays); made again from this when it changes
    private final Int2IntOpenHashMap used = new Int2IntOpenHashMap();
    private boolean runsChanged = true;
    private IntBuffer firsts = BufferUtils.createIntBuffer(256);
    private IntBuffer counts = BufferUtils.createIntBuffer(256);

    CloudArena() {
        for (int k = 0; k < SIZES.length; k++)
            this.freeSlots[k] = new IntArrayList();
    }

    /**
     * Puts a section's vertices in its slot, finding it one of the right size first
     *
     * @param from     its vertices, as ints in the buffer's order ({@link CloudSections}' writer)
     * @param vertices how many
     */
    void put(@Nonnull Slot slot, @Nonnull int[] from, int vertices) {
        if (vertices == 0) {
            this.release(slot);
            return;
        }
        final int size = sizeFor(vertices);
        if (slot.size >= 0 && (slot.size < size || slot.size > size + SLACK))
            this.release(slot);
        if (slot.size < 0)
            this.allocate(slot, size);
        this.ints.position(slot.offset * VERTEX_INTS);
        this.ints.put(from, 0, vertices * VERTEX_INTS);
        if (slot.used > vertices)
            this.zero(slot.offset + vertices, slot.used - vertices);
        this.mark(slot.offset, Math.max(slot.used, vertices));
        this.live += vertices - slot.used;
        slot.used = vertices;
        this.used.put(slot.offset, vertices);
        this.runsChanged = true;
    }

    /**
     * Frees a section's slot, as when it leaves the grid
     */
    void release(@Nonnull Slot slot) {
        if (slot.size < 0)
            return;
        if (slot.used > 0) {
            this.zero(slot.offset, slot.used);
            this.mark(slot.offset, slot.used);
        }
        this.live -= slot.used;
        this.used.remove(slot.offset);
        this.runsChanged = true;
        this.freeSlots[slot.size].add(slot.offset);
        this.free += SIZES[slot.size];
        slot.size = -1;
        slot.used = 0;
    }

    private void zero(int offset, int vertices) {
        zero(this.ints, offset, vertices);
    }

    private static void zero(IntBuffer ints, int offset, int vertices) {
        ints.position(offset * VERTEX_INTS);
        int left = vertices * VERTEX_INTS;
        while (left > 0) {
            final int n = Math.min(left, ZEROS.length);
            ints.put(ZEROS, 0, n);
            left -= n;
        }
    }

    private void allocate(Slot slot, int size) {
        // A free slot of the size, or one a little bigger, before more of the buffer
        for (int k = size; k <= size + SLACK && k < SIZES.length; k++) {
            final IntArrayList list = this.freeSlots[k];
            if (!list.isEmpty()) {
                slot.offset = list.popInt();
                this.free -= SIZES[k];
                slot.size = k;
                slot.used = 0;
                return;
            }
        }
        slot.offset = this.end;
        this.end += SIZES[size];
        this.room(this.end);
        // Zeros here already, but not yet in the GPU's buffer
        this.mark(slot.offset, SIZES[size]);
        slot.size = size;
        slot.used = 0;
    }

    private void room(int vertices) {
        int capacity = this.buffer.capacity() / VERTEX_BYTES;
        if (capacity >= vertices)
            return;
        while (capacity < vertices)
            capacity *= 2;
        final ByteBuffer bigger = allocate(capacity);
        bigger.put(view(this.buffer, 0, this.buffer.capacity()));
        this.use(bigger);
        // The spare is the old size: one of the new size is made at the next pack
        this.spare = null;
        this.moved();
    }

    /**
     * Whether over a third of the buffer is free, so {@link #packIfSparse} would pack it
     */
    boolean isSparse() {
        return this.end >= PACK_FROM && this.free * 3 > this.end;
    }

    /**
     * Packs the slots together, if over a third of the buffer is free
     *
     * @param slots every slot in use
     */
    void packIfSparse(@Nonnull Iterable<Slot> slots) {
        if (!this.isSparse())
            return;
        ByteBuffer packed = this.spare;
        int stale = this.spareEnd;
        if (packed == null || packed.capacity() != this.buffer.capacity()) {
            packed = allocate(this.buffer.capacity() / VERTEX_BYTES);
            stale = 0;
        }
        packed.clear();
        final IntBuffer packedInts = packed.asIntBuffer();
        this.used.clear();
        this.runsChanged = true;
        int at = 0;
        for (final Slot slot : slots) {
            if (slot.size < 0)
                continue;
            packed.position(at * VERTEX_BYTES);
            packed.put(view(this.buffer, slot.offset * VERTEX_BYTES, (slot.offset + slot.used) * VERTEX_BYTES));
            // The room it doesn't use is zeros, whatever the spare held there
            if (at < stale)
                zero(packedInts, at + slot.used, SIZES[slot.size] - slot.used);
            slot.offset = at;
            if (slot.used > 0)
                this.used.put(at, slot.used);
            at += SIZES[slot.size];
        }
        // Past the slots, zeros, as room is taken from there
        if (stale > at)
            zero(packedInts, at, stale - at);
        this.spare = this.buffer;
        this.spareEnd = this.end;
        this.use(packed);
        this.end = at;
        this.free = 0;
        for (final IntArrayList list : this.freeSlots)
            list.clear();
        this.moved();
    }

    /**
     * Forgets every slot; the sections' own are to be forgotten with them
     */
    void reset() {
        this.zero(0, this.end);
        this.used.clear();
        this.runsChanged = true;
        this.end = 0;
        this.live = 0;
        this.free = 0;
        for (final IntArrayList list : this.freeSlots)
            list.clear();
        this.moved();
    }

    private void use(ByteBuffer buffer) {
        // The int view starts where the buffer's position is
        buffer.clear();
        this.buffer = buffer;
        this.ints = buffer.asIntBuffer();
    }

    private void moved() {
        this.generation++;
        this.pending.clear();
    }

    private void mark(int offset, int vertices) {
        if (vertices <= 0)
            return;
        if (this.pending.size() >= MAX_PENDING) {
            this.moved();
            return;
        }
        this.pending.add(((long) offset << 32) | vertices);
    }

    /**
     * Brings a GPU buffer up to date with what was written since it last was
     *
     * @param uploaded the generation it was last brought up to date with, or -1 for none
     * @return the generation it is now up to date with
     */
    int sync(@Nonnull Gpu gpu, int uploaded) {
        final boolean made = gpu.ensure(view(this.buffer, 0, this.buffer.capacity()));
        if (made) {
            this.pending.clear();
            return this.generation;
        }
        if (uploaded != this.generation) {
            if (this.end > 0)
                gpu.write(0, view(this.buffer, 0, this.end * VERTEX_BYTES));
            this.pending.clear();
            return this.generation;
        }
        if (this.pending.isEmpty())
            return this.generation;
        // Nearest first, those close together as one
        final long[] ranges = this.pending.toLongArray();
        Arrays.sort(ranges);
        int from = (int) (ranges[0] >>> 32), to = from + (int) ranges[0];
        for (int r = 1; r < ranges.length; r++) {
            final int start = (int) (ranges[r] >>> 32), stop = start + (int) ranges[r];
            if (start > to + MERGE_GAP) {
                gpu.write(from * VERTEX_BYTES, view(this.buffer, from * VERTEX_BYTES, to * VERTEX_BYTES));
                from = start;
            }
            to = Math.max(to, stop);
        }
        gpu.write(from * VERTEX_BYTES, view(this.buffer, from * VERTEX_BYTES, to * VERTEX_BYTES));
        this.pending.clear();
        return this.generation;
    }

    /**
     * Where each slot in use starts, for glMultiDrawArrays, with {@link #counts}: read from its position to its limit
     */
    IntBuffer firsts() {
        this.runs();
        return this.firsts;
    }

    /**
     * How many vertices each slot in use holds, in {@link #firsts}' order
     */
    IntBuffer counts() {
        this.runs();
        return this.counts;
    }

    private void runs() {
        if (!this.runsChanged)
            return;
        this.runsChanged = false;
        final int n = this.used.size();
        if (this.firsts.capacity() < n) {
            this.firsts = BufferUtils.createIntBuffer(n + n / 2);
            this.counts = BufferUtils.createIntBuffer(n + n / 2);
        }
        this.firsts.clear();
        this.counts.clear();
        for (final Int2IntOpenHashMap.Entry e : this.used.int2IntEntrySet()) {
            this.firsts.put(e.getIntKey());
            this.counts.put(e.getIntValue());
        }
        this.firsts.flip();
        this.counts.flip();
    }

    /**
     * How many vertices the slots take up, free or not, up to the last
     */
    int extent() {
        return this.end;
    }

    /**
     * How many vertices the sections hold
     */
    int live() {
        return this.live;
    }

    /**
     * How many vertices are in free slots
     */
    int free() {
        return this.free;
    }

    int generation() {
        return this.generation;
    }

    /**
     * The vertices up to {@link #extent}, for tests; not to be kept past the next change
     */
    ByteBuffer contents() {
        return view(this.buffer, 0, this.end * VERTEX_BYTES).order(ByteOrder.nativeOrder());
    }

    /**
     * A view of some of a buffer's bytes, from its position to its limit. A view of a ByteBuffer is big-endian whatever
     * the buffer's order, which a copy of bytes doesn't mind
     */
    private static ByteBuffer view(ByteBuffer buffer, int from, int to) {
        final ByteBuffer view = buffer.duplicate();
        view.clear();
        view.limit(to);
        view.position(from);
        return view;
    }

    private static int sizeFor(int vertices) {
        for (int k = 0; k < SIZES.length; k++)
            if (SIZES[k] >= vertices)
                return k;
        throw new IllegalArgumentException("Too many vertices for a cloud section: " + vertices);
    }

    private static ByteBuffer allocate(int vertices) {
        return ByteBuffer.allocateDirect(vertices * VERTEX_BYTES).order(ByteOrder.nativeOrder());
    }
}
