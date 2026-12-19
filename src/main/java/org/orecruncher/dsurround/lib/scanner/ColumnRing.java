// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/lib/scanner/ColumnRing.java @ f6cf127207

package org.orecruncher.dsurround.lib.scanner;

import org.orecruncher.dsurround.lib.mc.Mth;

import java.util.Arrays;

/**
 * The columns of blocks around the camera, each kept in a slot found from where it is in the world, so the slots wrap
 * around as the camera moves and only the columns coming into the area need looking at. What a column holds is the
 * owner's, in arrays of its own indexed by slot; the ring keeps which column each slot holds, works out the columns
 * that came into the area and left it when the camera moves, and keeps the slots the owner was told of a change in.
 * <p>
 * The area is the square of {@code 2 * radius + 1} columns about the camera's, or a disc in it ({@link #disc}): the
 * columns a cylinder about the camera can reach. Slots outside the disc are left empty.
 * <p>
 * Shared by the ground fog, the heat haze, the precipitation's columns and the biome survey ({@link ColumnSurvey}),
 * which each had their own copy.
 */
public final class ColumnRing {

    /**
     * Visits a column: its slot, and where it is
     */
    @FunctionalInterface
    public interface Visitor {
        void column(int slot, int x, int z);
    }

    /**
     * Visits a slot with flags, and the flags it has
     */
    @FunctionalInterface
    public interface FlagVisitor {
        void column(int slot, int x, int z, int flags);
    }

    private static final int NONE = Integer.MIN_VALUE;

    private final int radius;
    private final int size;
    // Per row of the area, how far it reaches either side of the camera's column, in columns
    private final int[] rowReach;
    private final int columns;
    // Each slot's column in the world, or NONE
    private final int[] slotX;
    private final int[] slotZ;
    // The flags each slot was given since they were last gone through, and the slots listed to be gone through, each
    // once: a slot is listed until the next drain, even if it loses its flags before then (given a new column, or
    // unflagged), so flagging it again doesn't list it twice
    private final int[] flags;
    private final int[] flagged;
    private final boolean[] listed;
    private int flaggedCount;
    // The move each slot was last given a column in, and the moves so far
    private final int[] entered;
    private int moves;

    private int originX = NONE;
    private int originZ = NONE;
    private int refreshRow;

    private ColumnRing(int radius, int[] rowReach) {
        this.radius = radius;
        this.size = 2 * radius + 1;
        this.rowReach = rowReach;
        int count = 0;
        for (int reach : rowReach)
            count += 2 * reach + 1;
        this.columns = count;
        int cells = this.size * this.size;
        this.slotX = new int[cells];
        this.slotZ = new int[cells];
        this.flags = new int[cells];
        this.flagged = new int[cells];
        this.listed = new boolean[cells];
        this.entered = new int[cells];
        this.clear();
    }

    /**
     * The whole square around the camera
     */
    public static ColumnRing square(int radius) {
        var reach = new int[2 * radius + 1];
        Arrays.fill(reach, radius);
        return new ColumnRing(radius, reach);
    }

    /**
     * The columns of the square a cylinder of the radius about the camera can reach (see {@link #inDisc})
     */
    public static ColumnRing disc(int radius) {
        int size = 2 * radius + 1;
        var rowReach = new int[size];
        for (int j = 0; j < size; j++) {
            int reach = 0;
            while (reach < radius && inDisc(reach + 1, j - radius, radius))
                reach++;
            rowReach[j] = reach;
        }
        return new ColumnRing(radius, rowReach);
    }

    /**
     * Whether something within {@code radius} of the camera can be in the column {@code dx}, {@code dz} columns from
     * the camera's: the camera is anywhere in its own column, so the gap between the two columns is what counts
     */
    public static boolean inDisc(int dx, int dz, int radius) {
        int gapX = Math.max(0, Math.abs(dx) - 1);
        int gapZ = Math.max(0, Math.abs(dz) - 1);
        return gapX * gapX + gapZ * gapZ < radius * radius;
    }

    /**
     * Rows looked at again a tick for every row to be over {@code ticks}
     */
    public static int rowsPerTick(int size, int ticks) {
        return Math.max(1, Mth.ceil(size / (float) ticks));
    }

    /**
     * Forgets every column, and the flags: no area until the next {@link #moveTo}, which has all of it come in
     */
    public void clear() {
        this.originX = NONE;
        this.originZ = NONE;
        Arrays.fill(this.slotX, NONE);
        Arrays.fill(this.slotZ, NONE);
        Arrays.fill(this.flags, 0);
        Arrays.fill(this.listed, false);
        this.flaggedCount = 0;
        this.refreshRow = 0;
    }

    /**
     * Moves the area to its corner at ({@code originX}, {@code originZ}): the columns that left it are visited
     * ({@code leaving}, may be null) and their slots emptied, then those that came into it ({@code entering}), each
     * given its slot once visited, so the visitor can still see what the slot held. A slot given a new column loses its
     * flags. Every column if there was no area, or it moved its whole width.
     *
     * @return whether it moved
     */
    public boolean moveTo(int originX, int originZ, Visitor entering, Visitor leaving) {
        this.moves++;
        int lastX = this.originX, lastZ = this.originZ;
        if (originX == lastX && originZ == lastZ)
            return false;
        this.originX = originX;
        this.originZ = originZ;
        int size = this.size, radius = this.radius;
        boolean had = lastX != NONE;

        // Those that left: each row of the old area, less what of it the new area has
        if (had) {
            for (int j = 0; j < size; j++) {
                int z = lastZ + j;
                int c = lastX + radius - this.rowReach[j], d = lastX + radius + this.rowReach[j];
                int nj = z - originZ;
                if (nj < 0 || nj >= size) {
                    this.leave(z, c, d, leaving);
                } else {
                    int a = originX + radius - this.rowReach[nj], b = originX + radius + this.rowReach[nj];
                    this.leaveOutside(z, c, d, a, b, leaving);
                }
            }
        }

        // Those that came in: each row of the new area, less what of it the old area had
        for (int j = 0; j < size; j++) {
            int z = originZ + j;
            int a = originX + radius - this.rowReach[j], b = originX + radius + this.rowReach[j];
            int oj = z - lastZ;
            if (!had || oj < 0 || oj >= size) {
                this.enter(z, a, b, entering);
            } else {
                int c = lastX + radius - this.rowReach[oj], d = lastX + radius + this.rowReach[oj];
                if (d < a || c > b) {
                    this.enter(z, a, b, entering);
                } else {
                    if (c > a)
                        this.enter(z, a, c - 1, entering);
                    if (d < b)
                        this.enter(z, d + 1, b, entering);
                }
            }
        }
        return true;
    }

    private void leaveOutside(int z, int c, int d, int a, int b, Visitor leaving) {
        if (b < c || a > d) {
            this.leave(z, c, d, leaving);
        } else {
            if (a > c)
                this.leave(z, c, a - 1, leaving);
            if (b < d)
                this.leave(z, b + 1, d, leaving);
        }
    }

    private void leave(int z, int fromX, int toX, Visitor leaving) {
        int row = Math.floorMod(z, this.size) * this.size;
        for (int x = fromX; x <= toX; x++) {
            int slot = row + Math.floorMod(x, this.size);
            if (this.slotX[slot] != x || this.slotZ[slot] != z)
                continue;
            if (leaving != null)
                leaving.column(slot, x, z);
            this.slotX[slot] = NONE;
            this.slotZ[slot] = NONE;
            this.flags[slot] = 0;
        }
    }

    private void enter(int z, int fromX, int toX, Visitor entering) {
        int row = Math.floorMod(z, this.size) * this.size;
        // Along a row the slots run on from the first, wrapping around once: stepped through, not each worked out
        int column = Math.floorMod(fromX, this.size);
        for (int x = fromX; x <= toX; x++) {
            int slot = row + column;
            if (++column == this.size)
                column = 0;
            entering.column(slot, x, z);
            this.slotX[slot] = x;
            this.slotZ[slot] = z;
            this.flags[slot] = 0;
            this.entered[slot] = this.moves;
        }
    }

    /**
     * Gives a column's slot flags, if the column is in the area, to be gone through on the next {@link #drainFlags}
     */
    public void flag(int x, int z, int bits) {
        int slot = this.slot(x, z);
        if (this.holds(slot, x, z))
            this.flagSlot(slot, bits);
    }

    /**
     * Gives a slot flags (the slot is the owner's to know holds a column)
     */
    public void flagSlot(int slot, int bits) {
        if (!this.listed[slot]) {
            this.listed[slot] = true;
            this.flagged[this.flaggedCount++] = slot;
        }
        this.flags[slot] |= bits;
    }

    /**
     * Takes flags away from a slot: what they asked for was done some other way
     */
    public void unflag(int slot, int bits) {
        this.flags[slot] &= ~bits;
    }

    public boolean isFlagged(int slot, int bits) {
        return (this.flags[slot] & bits) != 0;
    }

    /**
     * Gives flags to the columns of a chunk that are in the area
     */
    public void flagChunk(int chunkX, int chunkZ, int bits) {
        if (this.originX == NONE)
            return;
        int fromX = Math.max(chunkX << 4, this.originX), toX = Math.min((chunkX << 4) + 16, this.originX + this.size);
        int fromZ = Math.max(chunkZ << 4, this.originZ), toZ = Math.min((chunkZ << 4) + 16, this.originZ + this.size);
        for (int z = fromZ; z < toZ; z++)
            for (int x = fromX; x < toX; x++)
                this.flag(x, z, bits);
    }

    /**
     * Visits each slot that has flags, with them, in the order they were first given, and takes them away. A slot
     * that lost them all since (given a new column, or {@link #unflag unflagged}) isn't visited. The visitor may flag
     * the slot it is given again (a column that still can't be read), for the next drain, but no other slot.
     */
    public void drainFlags(FlagVisitor visitor) {
        int count = this.flaggedCount;
        this.flaggedCount = 0;
        for (int n = 0; n < count; n++) {
            int slot = this.flagged[n];
            this.listed[slot] = false;
            int bits = this.flags[slot];
            if (bits == 0)
                continue;
            this.flags[slot] = 0;
            visitor.column(slot, this.slotX[slot], this.slotZ[slot], bits);
        }
    }

    /**
     * Visits the columns of the rows due a fresh look this tick, {@code rows} of them taken in turn from where the last
     * call stopped. Call after {@link #moveTo}: those it brought into the area, just looked at, are left out.
     */
    public void refreshRows(int rows, Visitor visitor) {
        if (this.originX == NONE)
            return;
        int size = this.size;
        int from = this.refreshRow;
        this.refreshRow = (from + rows) % size;
        for (int n = 0; n < rows && n < size; n++) {
            int j = (from + n) % size;
            int z = this.originZ + j;
            int row = Math.floorMod(z, size) * size;
            int fromX = this.originX + this.radius - this.rowReach[j], toX = this.originX + this.radius + this.rowReach[j];
            int column = Math.floorMod(fromX, size);
            for (int x = fromX; x <= toX; x++) {
                int slot = row + column;
                if (++column == size)
                    column = 0;
                if (this.slotX[slot] == x && this.slotZ[slot] == z && this.entered[slot] != this.moves)
                    visitor.column(slot, x, z);
            }
        }
    }

    /**
     * The row the next {@link #refreshRows} starts from, as an offset from the area's first
     */
    public int refreshRow() {
        return this.refreshRow;
    }

    public int slot(int x, int z) {
        return Math.floorMod(z, this.size) * this.size + Math.floorMod(x, this.size);
    }

    /**
     * Whether a slot holds the column
     */
    public boolean holds(int slot, int x, int z) {
        return this.slotX[slot] == x && this.slotZ[slot] == z;
    }

    /**
     * Whether a slot holds any column
     */
    public boolean isHeld(int slot) {
        return this.slotX[slot] != NONE;
    }

    /**
     * The column a slot holds; meaningless where it holds none
     */
    public int x(int slot) {
        return this.slotX[slot];
    }

    public int z(int slot) {
        return this.slotZ[slot];
    }

    /**
     * The slot of the column a position is in, or -1 if it is outside the area
     */
    public int index(int x, int z) {
        if (this.originX == NONE)
            return -1;
        int dz = z - this.originZ;
        if (dz < 0 || dz >= this.size || Math.abs(x - this.originX - this.radius) > this.rowReach[dz])
            return -1;
        return this.slot(x, z);
    }

    /**
     * Whether a column is in the area
     */
    public boolean inArea(int x, int z) {
        return this.index(x, z) >= 0;
    }

    /**
     * Whether there is an area: it hasn't been cleared since the last {@link #moveTo}
     */
    public boolean hasArea() {
        return this.originX != NONE;
    }

    /**
     * The area's corner, or {@link Integer#MIN_VALUE} if there is none
     */
    public int originX() {
        return this.originX;
    }

    public int originZ() {
        return this.originZ;
    }

    public int radius() {
        return this.radius;
    }

    /**
     * Columns along a side of the square
     */
    public int size() {
        return this.size;
    }

    /**
     * Columns in the area
     */
    public int columns() {
        return this.columns;
    }

    /**
     * How far the area reaches either side of the camera's column in a row
     */
    public int rowReach(int j) {
        return this.rowReach[j];
    }
}
