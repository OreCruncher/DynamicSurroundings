// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/groundfog/GroundFogField.java @ 171e257c50

package org.orecruncher.dsurround.effects.groundfog;

import org.orecruncher.dsurround.lib.mc.Mth;

import java.util.Arrays;

/**
 * The ground fog around the camera: a cell for each column of blocks, out to the radius, each with the height of the
 * ground there and how thick the mist is. The mist lies in the lowest blocks over the ground, shaped by the ground
 * smoothed over a few blocks so it banks up against a step and thins toward a ledge (see {@link GroundFogVolume}).
 * <p>
 * A column standing well above all around it (a post, a tree trunk) is taken as the ground around it, so the mist
 * passes through it instead of sitting on top. A cell's thickness is its biome's ground fog, blurred with its
 * neighbors' so the mist thins at a biome's edge rather than stopping in a line, and faded out toward the edge of the
 * area.
 * <p>
 * Columns are kept in a cache that wraps around as the camera moves, so only those coming into the area are looked
 * at, and those {@linkplain #columnChanged changed} (a block placed or broken, a chunk arriving). Light spreads from a
 * change and is worked out a little after it, so a column's light alone is read again when the light engine
 * {@linkplain #lightChanged changes it}, and every so often, a few rows a tick, for any it doesn't tell of. The cells are only worked out again when the camera moves into another block or a column has changed, and
 * {@link #version} counts the times. They are kept in the cache's wrap-around order too, and only those a change can
 * reach are worked out again: within {@link #REACH} of a column that changed or came into the area, and along the edge
 * the area moved away from. Working all of them out each block the camera moved was 0.15 ms an update.
 */
public final class GroundFogField {

    /**
     * How far from the camera the mist reaches, in blocks
     */
    public static final int DEFAULT_RADIUS = 40;
    /**
     * The mist thins to nothing over this outer share of the radius. The shader does the thinning, from where the camera
     * is exactly, so the cells needn't be worked out again as the camera moves within a block
     */
    public static final float EDGE_FADE = 0.3F;
    /**
     * Ticks in which every column's light is read again, for any change the light engine doesn't tell of (see
     * {@link #lightChanged}): rarely needed, so slowly
     */
    static final int REFRESH_TICKS = 200;
    /**
     * A column more than this many blocks above the middle of the eight around it stands in the mist rather than
     * holding it up
     */
    static final int OBSTACLE_HEIGHT = 2;
    /**
     * Cells within this many blocks of each other's height are at the same level, and their thickness is blended: a
     * step of a block included, as the mist is deeper than that
     */
    static final float SAME_LEVEL = 1F;
    /**
     * How far the smoothed ground the mist is shaped by may be above the ground itself (how far the mist banks up
     * against a step), and below it (how much it thins toward a ledge), in blocks
     */
    static final float SMOOTH_ABOVE = 1F;
    static final float SMOOTH_BELOW = 1.5F;
    /**
     * How far a column's ground reaches into the cells worked out from it: the obstacle test looks a block around, and
     * the ground is smoothed twice over a block around
     */
    static final int REACH = 3;

    private final int radius;
    private final int size;

    // The column cache, wrapping around: where each slot's column is, and what was found there
    private final int[] slotX;
    private final int[] slotZ;
    private final int[] slotHeight;
    private final float[] slotDensity;
    private final int[] slotLight;
    // Slots whose column has changed since it was looked at, and whose light has
    private final boolean[] slotStale;
    private final boolean[] slotRelight;

    // What is worked out from the columns, by slot as the cache: the ground as the mist lies on it (obstacles taken
    // out), smoothed once, smoothed twice and kept near the ground (the shape of the mist: it banks up against a step
    // and thins toward a ledge, rather than changing at a column's edge), and the thickness blended with the neighbors
    // at the same level. Whether they hold for every slot of the area: not after a forget, or while there was no mist
    private final float[] slotLying;
    private final float[] slotBlurred;
    private final float[] slotSmooth;
    private final float[] slotBlend;
    private boolean derivedValid;

    // The area as of the last update, cell (i, j) at column (originX + i, originZ + j), for the renderer
    private final float[] height;
    private final float[] smoothHeight;
    private final float[] density;
    private final int[] light;
    private final int[] around = new int[8];

    // An update's work: the cells (area index) a change reaches, each once, and where a cell's slot is (the slot of
    // cell (i, j) is rowSlot[j] + columnSlot[i])
    private final boolean[] dirty;
    private final int[] dirtyCells;
    private int dirtyCount;
    private final int[] columnSlot;
    private final int[] rowSlot;
    // The columns that changed in this update, by area index, and whether any light did
    private final int[] changedCells;
    private int changedCount;
    // Whether any slot has been flagged stale or for its light since the last update
    private boolean flagged;

    private int originX = Integer.MIN_VALUE;
    private int originZ = Integer.MIN_VALUE;
    private int refreshRow;
    private float forced = Float.NaN;
    private float peak;
    private int foggyCells;
    private int version;

    public GroundFogField() {
        this(DEFAULT_RADIUS);
    }

    public GroundFogField(int radius) {
        this.radius = radius;
        this.size = 2 * radius + 1;
        int cells = this.size * this.size;
        this.slotX = new int[cells];
        this.slotZ = new int[cells];
        this.slotHeight = new int[cells];
        this.slotDensity = new float[cells];
        this.slotLight = new int[cells];
        this.slotStale = new boolean[cells];
        this.slotRelight = new boolean[cells];
        this.slotLying = new float[cells];
        this.slotBlurred = new float[cells];
        this.slotSmooth = new float[cells];
        this.slotBlend = new float[cells];
        this.height = new float[cells];
        this.smoothHeight = new float[cells];
        this.density = new float[cells];
        this.light = new int[cells];
        this.dirty = new boolean[cells];
        this.dirtyCells = new int[cells];
        this.columnSlot = new int[this.size];
        this.rowSlot = new int[this.size];
        this.changedCells = new int[cells];
        this.forget();
    }

    /**
     * Brings the area up to date for where the camera is: looks at the columns coming into it and a few rows due a
     * fresh look, then works out the heights and thicknesses the mist is drawn with
     *
     * @param forced a thickness to give the mist everywhere, 0 to 1, in place of the biomes'; NaN for the biomes'
     */
    public void update(IGroundFogSource source, double cameraX, double cameraZ, float forced) {
        boolean sameForced = Float.isNaN(forced) ? Float.isNaN(this.forced) : forced == this.forced;
        if (!sameForced) {
            this.forced = forced;
            this.forget();
        }
        int originX = Mth.floor(cameraX) - this.radius;
        int originZ = Mth.floor(cameraZ) - this.radius;
        int lastX = this.originX, lastZ = this.originZ;
        boolean changed = originX != lastX || originZ != lastZ;
        this.originX = originX;
        this.originZ = originZ;
        this.changedCount = 0;

        // Every row gets a fresh look once in REFRESH_TICKS
        int rowsPerTick = Math.max(1, Mth.ceil(this.size / (float) REFRESH_TICKS));
        int refreshFrom = this.refreshRow;
        this.refreshRow = (this.refreshRow + rowsPerTick) % this.size;

        // Every slot is gone through only when one is flagged (a block or chunk changed, light changed) or the area
        // is new or moved a whole width. Otherwise only the rows due a fresh look and the columns that came into the
        // area: going through all of them every tick was most of the field's cost while nothing changed
        int size = this.size;
        int dx = originX - lastX, dz = originZ - lastZ;
        boolean all = this.flagged || lastX == Integer.MIN_VALUE || Math.abs((long) dx) >= size || Math.abs((long) dz) >= size;
        this.flagged = false;
        // The columns, and rows, that came into the area
        int newFromI = dx > 0 ? size - dx : 0, newToI = dx > 0 ? size : dx < 0 ? -dx : 0;
        int newFromJ = dz > 0 ? size - dz : 0, newToJ = dz > 0 ? size : dz < 0 ? -dz : 0;
        for (int j = 0; j < size; j++) {
            boolean refresh = Math.floorMod(j - refreshFrom, size) < rowsPerTick;
            if (all || refresh || (j >= newFromJ && j < newToJ))
                changed |= this.scanRow(source, j, 0, size, refresh);
            else if (newFromI < newToI)
                changed |= this.scanRow(source, j, newFromI, newToI, false);
        }
        if (changed)
            this.prepare(lastX, lastZ);
    }

    /**
     * Looks at the columns of a row from {@code fromI} up to {@code toI} that need it: come into the area, flagged,
     * or due a fresh look of their light
     *
     * @return whether anything is different
     */
    private boolean scanRow(IGroundFogSource source, int j, int fromI, int toI, boolean refresh) {
        boolean changed = false;
        int z = this.originZ + j;
        // Along a row the slots run on from the first, wrapping around once: stepped through, not each worked out
        int rowStart = Math.floorMod(z, this.size) * this.size;
        int column = Math.floorMod(this.originX + fromI, this.size);
        for (int i = fromI; i < toI; i++) {
            int x = this.originX + i;
            int slot = rowStart + column;
            if (++column == this.size)
                column = 0;
            if (this.slotStale[slot] || this.slotX[slot] != x || this.slotZ[slot] != z) {
                if (this.look(source, slot, x, z)) {
                    changed = true;
                    this.changedCells[this.changedCount++] = j * this.size + i;
                }
            } else if (refresh || this.slotRelight[slot])
                changed |= this.relight(source, slot, x, z);
        }
        return changed;
    }

    /**
     * Looks at a column, keeping what is found in its slot
     *
     * @return whether anything is different from what the slot held
     */
    private boolean look(IGroundFogSource source, int slot, int x, int z) {
        int ground = source.groundHeight(x, z);
        float density = Float.isNaN(this.forced) ? Mth.clamp(source.density(x, ground, z), 0F, 1F) : this.forced;
        int light = source.light(x, ground, z);
        boolean changed = this.slotX[slot] != x || this.slotZ[slot] != z || this.slotHeight[slot] != ground
                || this.slotDensity[slot] != density || this.slotLight[slot] != light;
        this.slotX[slot] = x;
        this.slotZ[slot] = z;
        this.slotHeight[slot] = ground;
        this.slotDensity[slot] = density;
        this.slotLight[slot] = light;
        this.slotStale[slot] = false;
        this.slotRelight[slot] = false;
        return changed;
    }

    /**
     * Reads a column's light again, at the ground already found
     *
     * @return whether it is different
     */
    private boolean relight(IGroundFogSource source, int slot, int x, int z) {
        int light = source.light(x, this.slotHeight[slot], z);
        boolean changed = this.slotLight[slot] != light;
        this.slotLight[slot] = light;
        this.slotRelight[slot] = false;
        return changed;
    }

    /**
     * Has the light read again on the next update in the columns of a section whose light has changed, those in the
     * area whose ground is in the section: the light is read just above the ground
     */
    public void lightChanged(int sectionX, int sectionY, int sectionZ) {
        // Light changes come by the hundred as chunks load, mostly well away from the area: only its columns are
        // looked at
        if (this.originX == Integer.MIN_VALUE)
            return;
        int fromX = Math.max(sectionX << 4, this.originX), toX = Math.min((sectionX << 4) + 16, this.originX + this.size);
        int fromZ = Math.max(sectionZ << 4, this.originZ), toZ = Math.min((sectionZ << 4) + 16, this.originZ + this.size);
        for (int z = fromZ; z < toZ; z++) {
            for (int x = fromX; x < toX; x++) {
                int slot = this.slot(x, z);
                if (this.slotX[slot] == x && this.slotZ[slot] == z && this.slotHeight[slot] >> 4 == sectionY) {
                    this.slotRelight[slot] = true;
                    this.flagged = true;
                }
            }
        }
    }

    /**
     * Has a column looked at again on the next update, if it is in the area and the block that changed could move its
     * ground: the block the ground sits on or anything over it. The ground is found looking down from the top, so a
     * change under it is never read (water settling in caves under freshly made ground had every column it ran
     * through looked at again every 5 ticks)
     */
    public void columnChanged(int x, int y, int z) {
        int slot = this.slot(x, z);
        if (y >= this.slotHeight[slot] - 1)
            this.columnChanged(x, z);
    }

    /**
     * Has a column looked at again on the next update, if it is in the area: a block in it was placed or broken
     */
    public void columnChanged(int x, int z) {
        int slot = this.slot(x, z);
        if (this.slotX[slot] == x && this.slotZ[slot] == z) {
            this.slotStale[slot] = true;
            this.flagged = true;
        }
    }

    /**
     * Has the columns of a chunk looked at again on the next update, those in the area: it has arrived from the
     * server, and any looked at before it did found no ground
     */
    public void chunkChanged(int chunkX, int chunkZ) {
        if (this.originX == Integer.MIN_VALUE)
            return;
        int fromX = Math.max(chunkX << 4, this.originX), toX = Math.min((chunkX << 4) + 16, this.originX + this.size);
        int fromZ = Math.max(chunkZ << 4, this.originZ), toZ = Math.min((chunkZ << 4) + 16, this.originZ + this.size);
        for (int z = fromZ; z < toZ; z++)
            for (int x = fromX; x < toX; x++)
                this.columnChanged(x, z);
    }

    private int slot(int x, int z) {
        return Math.floorMod(z, this.size) * this.size + Math.floorMod(x, this.size);
    }

    /**
     * Works out, for each cell of the area, the height the mist lies at and how thick it is: those a change reaches,
     * then all of them copied out for the renderer in the area's order
     *
     * @param lastX where the area was as of the last update (Integer.MIN_VALUE if nowhere)
     */
    private void prepare(int lastX, int lastZ) {
        this.version++;
        int size = this.size;
        for (int i = 0; i < size; i++) {
            this.columnSlot[i] = Math.floorMod(this.originX + i, size);
            this.rowSlot[i] = Math.floorMod(this.originZ + i, size) * size;
        }

        boolean anyMist = false;
        for (int slot = 0; slot < this.slotDensity.length && !anyMist; slot++)
            anyMist = this.slotDensity[slot] > 0F;

        // No column with any mist (a biome without it, where the time of day would have it): nothing is drawn, so the
        // shape isn't worked out. Flying over such land, it was worked out again every block, 0.2 ms a tick. A column
        // that gains mist is a change, and brings the whole of this back.
        if (!anyMist) {
            this.derivedValid = false;
            for (int j = 0; j < size; j++) {
                for (int i = 0; i < size; i++) {
                    int slot = this.rowSlot[j] + this.columnSlot[i];
                    int k = j * size + i;
                    this.height[k] = this.slotHeight[slot];
                    this.light[k] = this.slotLight[slot];
                }
            }
            Arrays.fill(this.density, 0F);
            this.peak = 0F;
            this.foggyCells = 0;
            return;
        }

        this.markDirty(lastX, lastZ);
        this.derivedValid = true;
        int[] cells = this.dirtyCells;
        int count = this.dirtyCount;
        for (int n = 0; n < count; n++)
            this.lying(cells[n] % size, cells[n] / size);
        for (int n = 0; n < count; n++)
            this.blur(this.slotLying, this.slotBlurred, cells[n] % size, cells[n] / size);
        for (int n = 0; n < count; n++) {
            int i = cells[n] % size, j = cells[n] / size;
            int slot = this.rowSlot[j] + this.columnSlot[i];
            this.blur(this.slotBlurred, this.slotSmooth, i, j);
            // Kept near the ground itself: the mist banks up a step a little, not up the face of a cliff, and thins
            // toward a ledge without leaving it
            float h = this.slotLying[slot];
            this.slotSmooth[slot] = Mth.clamp(this.slotSmooth[slot], h - SMOOTH_BELOW, h + SMOOTH_ABOVE);
        }
        for (int n = 0; n < count; n++)
            this.blend(cells[n] % size, cells[n] / size);
        for (int n = 0; n < count; n++)
            this.dirty[cells[n]] = false;
        this.dirtyCount = 0;

        // Copied out in the area's order. None outside the area's circle: the shader thins the mist to nothing a block
        // inside it, so the cells beyond are never seen, and would only raise the highest ground under any mist
        float peak = 0F;
        int foggy = 0;
        int r2 = this.radius * this.radius;
        for (int j = 0; j < size; j++) {
            int fromMiddleZ = j - this.radius;
            for (int i = 0; i < size; i++) {
                int slot = this.rowSlot[j] + this.columnSlot[i];
                int k = j * size + i;
                this.height[k] = this.slotLying[slot];
                this.smoothHeight[k] = this.slotSmooth[slot];
                this.light[k] = this.slotLight[slot];
                int fromMiddleX = i - this.radius;
                float d = fromMiddleX * fromMiddleX + fromMiddleZ * fromMiddleZ > r2 ? 0F : this.slotBlend[slot];
                this.density[k] = d;
                if (d > 0F) {
                    foggy++;
                    peak = Math.max(peak, d);
                }
            }
        }
        this.peak = peak;
        this.foggyCells = foggy;
    }

    /**
     * Marks the cells this update's changes reach: all of them when nothing worked out before holds (a forget, no mist
     * last time, the area moved a whole width), else those within {@link #REACH} of a column that changed or came into
     * the area, and those within it of the edge the area moved away from, which lost columns they were worked out with
     */
    private void markDirty(int lastX, int lastZ) {
        int size = this.size;
        int dx = this.originX - lastX, dz = this.originZ - lastZ;
        if (!this.derivedValid || lastX == Integer.MIN_VALUE || Math.abs((long) dx) >= size || Math.abs((long) dz) >= size) {
            this.markBox(0, size - 1, 0, size - 1);
            return;
        }
        for (int n = 0; n < this.changedCount; n++) {
            int i = this.changedCells[n] % size, j = this.changedCells[n] / size;
            this.markBox(i - REACH, i + REACH, j - REACH, j + REACH);
        }
        if (dx > 0)
            this.markBox(0, REACH - 1, 0, size - 1);
        else if (dx < 0)
            this.markBox(size - REACH, size - 1, 0, size - 1);
        if (dz > 0)
            this.markBox(0, size - 1, 0, REACH - 1);
        else if (dz < 0)
            this.markBox(0, size - 1, size - REACH, size - 1);
    }

    private void markBox(int fromI, int toI, int fromJ, int toJ) {
        fromI = Math.max(0, fromI);
        fromJ = Math.max(0, fromJ);
        toI = Math.min(this.size - 1, toI);
        toJ = Math.min(this.size - 1, toJ);
        for (int j = fromJ; j <= toJ; j++) {
            for (int i = fromI; i <= toI; i++) {
                int k = j * this.size + i;
                if (!this.dirty[k]) {
                    this.dirty[k] = true;
                    this.dirtyCells[this.dirtyCount++] = k;
                }
            }
        }
    }

    /**
     * The height the mist lies at over a cell: the ground, but for a column standing well above all around it, an
     * obstacle, where it is the height around it. Not at the area's edge, which hasn't all around it
     */
    private void lying(int i, int j) {
        int size = this.size;
        int slot = this.rowSlot[j] + this.columnSlot[i];
        int ground = this.slotHeight[slot];
        float lying = ground;
        if (i > 0 && j > 0 && i + 1 < size && j + 1 < size) {
            int n = 0;
            int lowest = Integer.MAX_VALUE;
            for (int dj = -1; dj <= 1; dj++)
                for (int di = -1; di <= 1; di++)
                    if (di != 0 || dj != 0) {
                        int h = this.slotHeight[this.rowSlot[j + dj] + this.columnSlot[i + di]];
                        this.around[n++] = h;
                        lowest = Math.min(lowest, h);
                    }
            // The middle of the eight is no lower than the lowest of them, so a column within OBSTACLE_HEIGHT of that
            // is no obstacle: nearly every column, which needn't have the eight sorted
            if (ground > lowest + OBSTACLE_HEIGHT) {
                Arrays.sort(this.around);
                float middle = (this.around[3] + this.around[4]) * 0.5F;
                if (ground > middle + OBSTACLE_HEIGHT)
                    lying = middle;
            }
        }
        this.slotLying[slot] = lying;
    }

    /**
     * The mean of the nine around a cell, as many of them as are in the area: the three along each row summed, then
     * three of those sums down the column, in that order (as the whole area was once worked out, to the same floats)
     */
    private void blur(float[] from, float[] to, int i, int j) {
        int size = this.size;
        float sum = this.rowSum(from, i, j);
        if (j > 0)
            sum += this.rowSum(from, i, j - 1);
        if (j + 1 < size)
            sum += this.rowSum(from, i, j + 1);
        int rowsIn = 1 + (j > 0 ? 1 : 0) + (j + 1 < size ? 1 : 0);
        int columnsIn = 1 + (i > 0 ? 1 : 0) + (i + 1 < size ? 1 : 0);
        to[this.rowSlot[j] + this.columnSlot[i]] = sum / (rowsIn * columnsIn);
    }

    private float rowSum(float[] from, int i, int j) {
        int row = this.rowSlot[j];
        float sum = from[row + this.columnSlot[i]];
        if (i > 0)
            sum += from[row + this.columnSlot[i - 1]];
        if (i + 1 < this.size)
            sum += from[row + this.columnSlot[i + 1]];
        return sum;
    }

    /**
     * A cell's thickness blended with its neighbors' at the same level, so the mist thins at a biome's edge rather
     * than stopping in a line
     */
    private void blend(int i, int j) {
        int size = this.size;
        float h = this.slotLying[this.rowSlot[j] + this.columnSlot[i]];
        float sum = 0F;
        int count = 0;
        for (int dj = -1; dj <= 1; dj++) {
            int nj = j + dj;
            if (nj < 0 || nj >= size)
                continue;
            for (int di = -1; di <= 1; di++) {
                int ni = i + di;
                if (ni < 0 || ni >= size)
                    continue;
                int nslot = this.rowSlot[nj] + this.columnSlot[ni];
                if (Math.abs(this.slotLying[nslot] - h) <= SAME_LEVEL) {
                    sum += this.slotDensity[nslot];
                    count++;
                }
            }
        }
        this.slotBlend[this.rowSlot[j] + this.columnSlot[i]] = sum / count;
    }

    private void forget() {
        // No area until the next update: nothing is remembered for a change to be noted against
        this.originX = Integer.MIN_VALUE;
        this.originZ = Integer.MIN_VALUE;
        Arrays.fill(this.slotX, Integer.MIN_VALUE);
        Arrays.fill(this.slotZ, Integer.MIN_VALUE);
        Arrays.fill(this.slotStale, false);
        Arrays.fill(this.slotRelight, false);
        this.derivedValid = false;
    }

    /**
     * Forgets everything; the next update looks at every column afresh
     */
    public void clear() {
        this.forget();
        Arrays.fill(this.density, 0F);
        this.peak = 0F;
        this.foggyCells = 0;
        this.version++;
    }

    /**
     * Goes up each time the cells are worked out again or cleared: while it stays the same, so do they
     */
    public int version() {
        return this.version;
    }

    /**
     * Whether there is no mist anywhere in the area
     */
    public boolean isEmpty() {
        return this.foggyCells == 0;
    }

    /**
     * Whether it has been cleared and not updated since: holding nothing, with nothing remembered
     */
    public boolean isIdle() {
        return this.originX == Integer.MIN_VALUE && this.foggyCells == 0;
    }

    /**
     * The thickest the mist is anywhere in the area, 0 to 1
     */
    public float peak() {
        return this.peak;
    }

    /**
     * Cells with any mist, as of the last update
     */
    public int foggyCells() {
        return this.foggyCells;
    }

    public int radius() {
        return this.radius;
    }

    /**
     * Cells along a side
     */
    public int size() {
        return this.size;
    }

    public int cellX(int i) {
        return this.originX + i;
    }

    public int cellZ(int j) {
        return this.originZ + j;
    }

    /**
     * The height of the ground the mist lies on at a cell
     */
    public float height(int i, int j) {
        return this.height[j * this.size + i];
    }

    /**
     * The ground smoothed over a few blocks around a cell, for the shape of the mist
     */
    public float smoothHeight(int i, int j) {
        return this.smoothHeight[j * this.size + i];
    }

    public float density(int i, int j) {
        return this.density[j * this.size + i];
    }

    public int light(int i, int j) {
        return this.light[j * this.size + i];
    }
}
