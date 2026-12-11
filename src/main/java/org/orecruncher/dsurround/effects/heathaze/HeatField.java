// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.effects.heathaze;

import org.orecruncher.dsurround.lib.mc.Mth;

import java.util.Arrays;

/**
 * The hot surfaces around the camera: a cell for each column of blocks out to the radius, with the height of the
 * topmost hot surface open to the air in it (lava, magma, a hot fluid; see {@link IHeatSource}) and how hot it is. The
 * haze shader marches each pixel's line of sight through the layer of hot air over them.
 * <p>
 * Only a band of heights around the camera is looked through ({@link #BAND_BELOW}, {@link #BAND_ABOVE}), moved in
 * steps of {@link #BAND_STEP} blocks so it doesn't follow every bob: lava far below the floor or high above the camera
 * isn't seen anyway. Columns are kept in a cache that wraps around as the camera moves, as the ground fog's, so only
 * those coming into the area are looked at at once, with those {@linkplain #columnChanged changed} and those of a
 * chunk that {@linkplain #chunkChanged arrived}; after the band moves, the rest are looked at again a share a tick, and
 * every column again over {@link #REFRESH_TICKS} for any change not told of.
 * <p>
 * The cells handed to the shader spread each surface's heat half over the cells around it, so the haze reaches a
 * little past the edge of a pool, and spread the heights two cells further, so the shader's reading between cells
 * never mixes in a cell with no surface. They are kept by slot as the cache is, and worked out again only around the
 * columns that changed (the spread one cell from them, the heights one and two further) or that came into the area:
 * {@code HeatFieldTests} holds that to working every cell out afresh.
 * <p>
 * Each column also keeps whether its hot air is under the sky ({@link IHeatSource}): from out in the open, only those
 * can be seen ({@link #hasSurfaces}), lava in a cave under the camera's feet being behind the ground.
 */
public final class HeatField {

    /**
     * How far from the camera hot surfaces are found, in blocks
     */
    public static final int DEFAULT_RADIUS = 24;
    /**
     * The band of heights looked through, about where the camera is: this far below and above the band's step
     */
    static final int BAND_BELOW = 32;
    static final int BAND_ABOVE = 16;
    static final int BAND_STEP = 8;
    /**
     * Columns looked at again a tick after the band has moved, until all have been
     */
    static final int BAND_BUDGET = 600;
    /**
     * Ticks in which every column is looked at again, a few a tick, for any change not told of: block changes and
     * chunks arriving are, so rarely needed. A row a tick was 0.044 ms of the handler's tick standing still
     */
    static final int REFRESH_TICKS = 400;
    /**
     * The share of a surface's heat the cells around it take
     */
    static final float SPREAD = 0.5F;
    /**
     * More changed columns than this share of the area (one in this many), and every cell is worked out again: each
     * changed one has 83 cells around it redone, the three steps together
     */
    static final int FULL_SHARE = 16;

    private final int radius;
    private final int size;

    // The column cache, wrapping around: where each slot's column is, the band it was looked through, what was found
    private final int[] slotX;
    private final int[] slotZ;
    private final int[] slotBand;
    private final float[] slotSurface;
    private final float[] slotHeat;
    private final float[] slotBottom;
    private final boolean[] slotSky;
    private final boolean[] slotStale;
    // The slots told of a change, to look at on the next update
    private final int[] staleSlots;
    private int staleCount;

    // What is worked out from the columns, by slot as the cache: the heat spread (and the heights with it) ...
    private final float[] heat;
    private final float[] spreadSurface;
    private final float[] spreadBottom;
    // ... the heights one cell past the heat ...
    private final boolean[] nearHas;
    private final float[] nearSurface;
    private final float[] nearBottom;
    // ... and two, as handed to the renderer
    private final boolean[] hasSurface;
    private final float[] surface;
    private final float[] bottom;
    // The slots whose columns changed since the cells were last worked out, and a mark a pass for each slot redone
    private final int[] dirty;
    private final boolean[] isDirty;
    private int dirtyCount;
    private final int[] passMark;
    private int pass;
    // Strips of the area worked out again whole after a move, in cells: from i, to i, from j, to j (to exclusive)
    private final int[] strips = new int[16];
    private int stripCount;
    private final float[] found = new float[4];

    private int originX = Integer.MIN_VALUE;
    private int originZ = Integer.MIN_VALUE;
    // Where the area's first cell sits among the slots, for reading a cell quickly
    private int originSlotI;
    private int originSlotJ;
    private int band = Integer.MIN_VALUE;
    private int refreshCursor;
    private int bandCursor;
    private boolean bandPending;

    private int hotCells;
    // Columns with a hot surface, and those of them under the sky
    private int hotColumns;
    private int skyColumns;
    private float lowest;
    private float highest;
    private int version;

    public HeatField() {
        this(DEFAULT_RADIUS);
    }

    public HeatField(int radius) {
        this.radius = radius;
        this.size = 2 * radius + 1;
        int cells = this.size * this.size;
        this.slotX = new int[cells];
        this.slotZ = new int[cells];
        this.slotBand = new int[cells];
        this.slotSurface = new float[cells];
        this.slotHeat = new float[cells];
        this.slotBottom = new float[cells];
        this.slotSky = new boolean[cells];
        this.slotStale = new boolean[cells];
        this.staleSlots = new int[cells];
        this.heat = new float[cells];
        this.spreadSurface = new float[cells];
        this.spreadBottom = new float[cells];
        this.nearHas = new boolean[cells];
        this.nearSurface = new float[cells];
        this.nearBottom = new float[cells];
        this.hasSurface = new boolean[cells];
        this.surface = new float[cells];
        this.bottom = new float[cells];
        this.dirty = new int[cells];
        this.isDirty = new boolean[cells];
        this.passMark = new int[cells];
        this.forget();
    }

    /**
     * The band step a height is in: the band looked through moves only when the camera crosses into another
     */
    static int bandOf(double y) {
        return Math.floorDiv(Mth.floor(y), BAND_STEP) * BAND_STEP;
    }

    /**
     * Brings the area up to date for where the camera is
     */
    public void update(IHeatSource source, double cameraX, double cameraY, double cameraZ) {
        int originX = Mth.floor(cameraX) - this.radius;
        int originZ = Mth.floor(cameraZ) - this.radius;
        int band = bandOf(cameraY);
        int lastX = this.originX, lastZ = this.originZ;
        this.originX = originX;
        this.originZ = originZ;
        this.originSlotI = Math.floorMod(originX, this.size);
        this.originSlotJ = Math.floorMod(originZ, this.size);
        if (band != this.band) {
            this.band = band;
            this.bandPending = true;
            this.bandCursor = 0;
        }

        int size = this.size;
        int dx = originX - lastX, dz = originZ - lastZ;
        boolean all = lastX == Integer.MIN_VALUE || Math.abs((long) dx) >= size || Math.abs((long) dz) >= size;
        if (all) {
            // Every column afresh (the first update, a teleport): nothing kept is any use
            for (int j = 0; j < size; j++)
                this.scanRow(source, j, 0, size, false);
            this.staleCount = 0;
        } else {
            // Columns new to the area, and the cells at the edge they left (their neighbors gone)
            int newFromI = dx > 0 ? size - dx : 0, newToI = dx > 0 ? size : dx < 0 ? -dx : 0;
            int newFromJ = dz > 0 ? size - dz : 0, newToJ = dz > 0 ? size : dz < 0 ? -dz : 0;
            for (int j = 0; j < size; j++) {
                if (j >= newFromJ && j < newToJ)
                    this.scanRow(source, j, 0, size, false);
                else if (newFromI < newToI)
                    this.scanRow(source, j, newFromI, newToI, false);
            }
            // Worked out whole: the strips come in, and the edge they left (its cells lost the neighbors beyond)
            if (dx != 0) {
                this.addStrip(newFromI, newToI, 0, size);
                this.addStrip(dx > 0 ? 0 : size - 1, dx > 0 ? 1 : size, 0, size);
            }
            if (dz != 0) {
                this.addStrip(0, size, newFromJ, newToJ);
                this.addStrip(0, size, dz > 0 ? 0 : size - 1, dz > 0 ? 1 : size);
            }
            // Those told of a change, then a few due a fresh look
            for (int n = 0; n < this.staleCount; n++) {
                int slot = this.staleSlots[n];
                if (this.slotStale[slot])
                    this.look(source, slot, this.slotX[slot], this.slotZ[slot], true);
            }
            this.staleCount = 0;
            this.refresh(source);
        }
        // After the band has moved, a share of the rest, each in the area's order from where the last tick stopped
        if (this.bandPending)
            this.scanBand(source);

        if (all || this.dirtyCount > size * size / FULL_SHARE || Math.abs(dx) + Math.abs(dz) > size / 4)
            this.prepareAll();
        else if (this.dirtyCount > 0 || this.stripCount > 0)
            this.prepareDirty();
    }

    /**
     * Looks at the columns of a row not looked at yet; those of a strip worked out whole aren't marked one by one
     */
    private void scanRow(IHeatSource source, int j, int fromI, int toI, boolean mark) {
        int z = this.originZ + j;
        for (int i = fromI; i < toI; i++) {
            int x = this.originX + i;
            int slot = this.slot(x, z);
            if (this.slotStale[slot] || this.slotX[slot] != x || this.slotZ[slot] != z)
                this.look(source, slot, x, z, mark);
        }
    }

    private void addStrip(int fromI, int toI, int fromJ, int toJ) {
        int k = this.stripCount++ * 4;
        this.strips[k] = fromI;
        this.strips[k + 1] = toI;
        this.strips[k + 2] = fromJ;
        this.strips[k + 3] = toJ;
    }

    /**
     * Looks again at the next few columns due a fresh look, every one over {@link #REFRESH_TICKS}
     */
    private void refresh(IHeatSource source) {
        int cells = this.size * this.size;
        int count = refreshPerTick(this.size);
        for (int n = 0; n < count; n++) {
            int k = this.refreshCursor;
            this.refreshCursor = (k + 1) % cells;
            int x = this.originX + k % this.size, z = this.originZ + k / this.size;
            this.look(source, this.slot(x, z), x, z, true);
        }
    }

    /**
     * Columns looked at again a tick for every one to be over {@link #REFRESH_TICKS}
     */
    static int refreshPerTick(int size) {
        return Mth.ceil(size * size / (float) REFRESH_TICKS);
    }

    /**
     * Looks again at up to {@link #BAND_BUDGET} columns last looked at in another band
     */
    private void scanBand(IHeatSource source) {
        int size = this.size, cells = size * size;
        int budget = BAND_BUDGET;
        while (this.bandCursor < cells && budget > 0) {
            int k = this.bandCursor++;
            int x = this.originX + k % size, z = this.originZ + k / size;
            int slot = this.slot(x, z);
            if (this.slotBand[slot] != this.band || this.slotX[slot] != x || this.slotZ[slot] != z) {
                this.look(source, slot, x, z, true);
                budget--;
            }
        }
        if (this.bandCursor >= cells)
            this.bandPending = false;
    }

    /**
     * Looks at a column through the band, keeping what is found in its slot; one that is different (or new to the
     * slot) has the cells around it worked out again, if {@code mark} (else they are, in a strip)
     */
    private void look(IHeatSource source, int slot, int x, int z, boolean mark) {
        float surface = 0F, heat = 0F, bottom = 0F;
        boolean sky = false;
        this.found[3] = 1F;
        if (source.hotSurface(x, z, this.band + BAND_ABOVE, this.band - BAND_BELOW, this.found)) {
            surface = this.found[0];
            heat = Mth.clamp(this.found[1], 0F, 1F);
            bottom = Math.min(this.found[2], surface);
            sky = heat > 0F && this.found[3] != 0F;
        }
        boolean changed = this.slotX[slot] != x || this.slotZ[slot] != z || this.slotHeat[slot] != heat
                || this.slotSky[slot] != sky
                || (heat > 0F && (this.slotSurface[slot] != surface || this.slotBottom[slot] != bottom));
        this.slotX[slot] = x;
        this.slotZ[slot] = z;
        this.slotBand[slot] = this.band;
        this.slotSurface[slot] = surface;
        this.slotHeat[slot] = heat;
        this.slotBottom[slot] = bottom;
        this.slotSky[slot] = sky;
        this.slotStale[slot] = false;
        if (changed && mark)
            this.markDirty(slot);
    }

    private void markDirty(int slot) {
        if (!this.isDirty[slot]) {
            this.isDirty[slot] = true;
            this.dirty[this.dirtyCount++] = slot;
        }
    }

    /**
     * Has a column looked at again on the next update, if it is in the area and the block that changed is in what
     * was read of it: from its band's bottom up to {@link HotColumns#MAX_CLIMB} over its top, where lava falling
     * into the band is followed up. Changes far below go by unnoticed: water settling in caves under freshly made
     * ground had every column it ran through read again every 5 ticks (seen on 26.3, some 5 ms a time)
     */
    public void columnChanged(int x, int y, int z) {
        int slot = this.slot(x, z);
        int band = this.slotBand[slot];
        if (y >= band - BAND_BELOW && y <= band + BAND_ABOVE + HotColumns.MAX_CLIMB + 1)
            this.columnChanged(x, z);
    }

    /**
     * Has a column looked at again on the next update, if it is in the area: a block in it changed
     */
    public void columnChanged(int x, int z) {
        int slot = this.slot(x, z);
        if (this.slotX[slot] == x && this.slotZ[slot] == z && !this.slotStale[slot]) {
            this.slotStale[slot] = true;
            this.staleSlots[this.staleCount++] = slot;
        }
    }

    /**
     * Has the columns of a chunk in the area looked at again on the next update: it has arrived from the server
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

    private boolean inArea(int x, int z) {
        return x >= this.originX && x < this.originX + this.size && z >= this.originZ && z < this.originZ + this.size;
    }

    /**
     * Works every cell out again
     */
    private void prepareAll() {
        int size = this.size;
        for (int step = 0; step < 3; step++)
            for (int z = this.originZ; z < this.originZ + size; z++)
                for (int x = this.originX; x < this.originX + size; x++)
                    this.work(step, x, z, this.slot(x, z));
        this.finish();
    }

    /**
     * Works out again only the cells a changed column or a strip reaches: the heat spread one cell from it, the heights
     * one and two further. Each step is done for all of them before the next, which reads it
     */
    private void prepareDirty() {
        int size = this.size;
        for (int step = 0; step < 3; step++) {
            int reach = step + 1;
            int mark = ++this.pass;
            for (int n = 0; n < this.stripCount; n++) {
                int k = n * 4;
                int fromI = Math.max(this.strips[k] - reach, 0), toI = Math.min(this.strips[k + 1] + reach, size);
                int fromJ = Math.max(this.strips[k + 2] - reach, 0), toJ = Math.min(this.strips[k + 3] + reach, size);
                for (int j = fromJ; j < toJ; j++)
                    for (int i = fromI; i < toI; i++) {
                        int x = this.originX + i, z = this.originZ + j;
                        int slot = this.slot(x, z);
                        if (this.passMark[slot] != mark) {
                            this.passMark[slot] = mark;
                            this.work(step, x, z, slot);
                        }
                    }
            }
            for (int n = 0; n < this.dirtyCount; n++) {
                int d = this.dirty[n];
                int cx = this.slotX[d], cz = this.slotZ[d];
                for (int z = cz - reach; z <= cz + reach; z++)
                    for (int x = cx - reach; x <= cx + reach; x++) {
                        if (!this.inArea(x, z))
                            continue;
                        int slot = this.slot(x, z);
                        if (this.passMark[slot] != mark) {
                            this.passMark[slot] = mark;
                            this.work(step, x, z, slot);
                        }
                    }
            }
        }
        this.finish();
    }

    private void work(int step, int x, int z, int slot) {
        if (step == 0)
            this.spread(x, z, slot);
        else if (step == 1)
            this.near(x, z, slot, this.heat, this.spreadSurface, this.spreadBottom, null,
                    this.nearHas, this.nearSurface, this.nearBottom);
        else
            this.near(x, z, slot, null, this.nearSurface, this.nearBottom, this.nearHas,
                    this.hasSurface, this.surface, this.bottom);
    }

    /**
     * A cell's heat: its own, or a share of its hottest neighbor's with that one's heights where it has none of its
     * own; of two as hot, the taller column of hot air (a fall beside a pool)
     */
    private void spread(int x, int z, int slot) {
        float h = this.slotHeat[slot];
        float s = this.slotSurface[slot];
        float b = this.slotBottom[slot];
        float best = 0F, bestSurface = 0F, bestBottom = 0F;
        for (int dz = -1; dz <= 1; dz++)
            for (int dx = -1; dx <= 1; dx++) {
                if ((dx == 0 && dz == 0) || !this.inArea(x + dx, z + dz))
                    continue;
                int n = this.slot(x + dx, z + dz);
                float nh = this.slotHeat[n];
                if (nh > best || (nh == best && best > 0F
                        && this.slotSurface[n] - this.slotBottom[n] > bestSurface - bestBottom)) {
                    best = nh;
                    bestSurface = this.slotSurface[n];
                    bestBottom = this.slotBottom[n];
                }
            }
        float spread = best * SPREAD;
        if (spread > h) {
            if (h <= 0F) {
                s = bestSurface;
                b = bestBottom;
            }
            h = spread;
        }
        this.heat[slot] = h;
        this.spreadSurface[slot] = s;
        this.spreadBottom[slot] = b;
    }

    /**
     * A cell's heights one step further from the heat: its own where it has them, else its first neighbor's that has
     * (left, right, before, behind), as the shader reads between a cell and the next. The cells with heights before
     * this step are those with heat ({@code fromHeat}) or, after the first step, those of the step before
     */
    private void near(int x, int z, int slot, float[] fromHeat, float[] fromSurface, float[] fromBottom, boolean[] fromHas,
                      boolean[] toHas, float[] toSurface, float[] toBottom) {
        int n = slot;
        if (!has(slot, fromHeat, fromHas)) {
            n = this.inArea(x - 1, z) && has(this.slot(x - 1, z), fromHeat, fromHas) ? this.slot(x - 1, z)
                    : this.inArea(x + 1, z) && has(this.slot(x + 1, z), fromHeat, fromHas) ? this.slot(x + 1, z)
                    : this.inArea(x, z - 1) && has(this.slot(x, z - 1), fromHeat, fromHas) ? this.slot(x, z - 1)
                    : this.inArea(x, z + 1) && has(this.slot(x, z + 1), fromHeat, fromHas) ? this.slot(x, z + 1) : -1;
        }
        if (n < 0) {
            toHas[slot] = false;
            toSurface[slot] = fromSurface[slot];
            toBottom[slot] = fromBottom[slot];
        } else {
            toHas[slot] = true;
            toSurface[slot] = fromSurface[n];
            toBottom[slot] = fromBottom[n];
        }
    }

    private static boolean has(int slot, float[] fromHeat, boolean[] fromHas) {
        return fromHeat != null ? fromHeat[slot] > 0F : fromHas[slot];
    }

    /**
     * The totals over every cell (a plain pass, far cheaper than the steps), and the changed columns forgotten
     */
    private void finish() {
        int hot = 0, columns = 0, sky = 0;
        float lowest = Float.MAX_VALUE, highest = -Float.MAX_VALUE;
        for (int slot = 0; slot < this.heat.length; slot++) {
            if (this.heat[slot] > 0F) {
                hot++;
                lowest = Math.min(lowest, this.spreadBottom[slot]);
                highest = Math.max(highest, this.spreadSurface[slot]);
            }
            if (this.slotHeat[slot] > 0F) {
                columns++;
                if (this.slotSky[slot])
                    sky++;
            }
        }
        this.hotCells = hot;
        this.hotColumns = columns;
        this.skyColumns = sky;
        this.lowest = hot > 0 ? lowest : 0F;
        this.highest = hot > 0 ? highest : 0F;
        for (int n = 0; n < this.dirtyCount; n++)
            this.isDirty[this.dirty[n]] = false;
        this.dirtyCount = 0;
        this.stripCount = 0;
        this.version++;
    }

    private void forget() {
        this.originX = Integer.MIN_VALUE;
        this.originZ = Integer.MIN_VALUE;
        this.band = Integer.MIN_VALUE;
        this.bandPending = false;
        this.staleCount = 0;
        this.dirtyCount = 0;
        this.stripCount = 0;
        Arrays.fill(this.slotX, Integer.MIN_VALUE);
        Arrays.fill(this.slotZ, Integer.MIN_VALUE);
        Arrays.fill(this.slotStale, false);
        Arrays.fill(this.isDirty, false);
    }

    /**
     * Forgets everything; the next update looks at every column afresh
     */
    public void clear() {
        this.forget();
        Arrays.fill(this.heat, 0F);
        Arrays.fill(this.hasSurface, false);
        this.hotCells = 0;
        this.hotColumns = 0;
        this.skyColumns = 0;
        this.lowest = 0F;
        this.highest = 0F;
        this.version++;
    }

    /**
     * Whether it has been cleared and not updated since
     */
    public boolean isIdle() {
        return this.originX == Integer.MIN_VALUE && this.hotCells == 0;
    }

    /**
     * Goes up each time the cells are worked out again or cleared: while it stays the same, so do they
     */
    public int version() {
        return this.version;
    }

    public boolean isEmpty() {
        return this.hotCells == 0;
    }

    /**
     * Whether any hot surface can be seen: from out in the open (the camera under the sky) only those under the sky,
     * else (in a cave, a building, the Nether) any
     */
    public boolean hasSurfaces(boolean fromOpen) {
        return fromOpen ? this.skyColumns > 0 : this.hotColumns > 0;
    }

    /**
     * Columns with a hot surface, and those of them under the sky
     */
    public int hotColumns() {
        return this.hotColumns;
    }

    public int skyColumns() {
        return this.skyColumns;
    }

    /**
     * Cells with any heat, spread included
     */
    public int hotCells() {
        return this.hotCells;
    }

    /**
     * The lowest bottom of hot air and the highest surface under any heat, in blocks (0 when there is none)
     */
    public float lowest() {
        return this.lowest;
    }

    public float highest() {
        return this.highest;
    }

    public int radius() {
        return this.radius;
    }

    public int size() {
        return this.size;
    }

    public int originX() {
        return this.originX;
    }

    public int originZ() {
        return this.originZ;
    }

    private int cell(int i, int j) {
        int si = this.originSlotI + i, sj = this.originSlotJ + j;
        if (si >= this.size)
            si -= this.size;
        if (sj >= this.size)
            sj -= this.size;
        return sj * this.size + si;
    }

    public float heat(int i, int j) {
        return this.heat[this.cell(i, j)];
    }

    /**
     * The height of the surface at a cell, its own or spread from one near; meaningless where {@link #hasSurface} isn't
     */
    public float surface(int i, int j) {
        return this.surface[this.cell(i, j)];
    }

    /**
     * The bottom of the hot air at a cell: its surface but under a lavafall, where the fall lands; meaningless where
     * {@link #hasSurface} isn't
     */
    public float bottom(int i, int j) {
        return this.bottom[this.cell(i, j)];
    }

    public boolean hasSurface(int i, int j) {
        return this.hasSurface[this.cell(i, j)];
    }
}
