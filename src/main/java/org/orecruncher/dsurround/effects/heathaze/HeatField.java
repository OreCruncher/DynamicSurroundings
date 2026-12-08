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
 * never mixes in a cell with no surface.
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

    private final int radius;
    private final int size;

    // The column cache, wrapping around: where each slot's column is, the band it was looked through, what was found
    private final int[] slotX;
    private final int[] slotZ;
    private final int[] slotBand;
    private final float[] slotSurface;
    private final float[] slotHeat;
    private final float[] slotBottom;
    private final boolean[] slotStale;

    // The area as of the last update, cell (i, j) at column (originX + i, originZ + j), for the renderer
    private final float[] heat;
    private final float[] surface;
    private final float[] bottom;
    private final boolean[] hasSurface;
    private final boolean[] spreadSurface;
    // Each cell's own, before spreading
    private final float[] ownHeat;
    private final float[] ownSurface;
    private final float[] ownBottom;
    private final float[] found = new float[3];

    private int originX = Integer.MIN_VALUE;
    private int originZ = Integer.MIN_VALUE;
    private int band = Integer.MIN_VALUE;
    private boolean flagged;
    private int refreshCursor;
    private int bandCursor;
    private boolean bandPending;

    private int hotCells;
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
        this.slotStale = new boolean[cells];
        this.heat = new float[cells];
        this.surface = new float[cells];
        this.bottom = new float[cells];
        this.hasSurface = new boolean[cells];
        this.spreadSurface = new boolean[cells];
        this.ownHeat = new float[cells];
        this.ownSurface = new float[cells];
        this.ownBottom = new float[cells];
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
        boolean changed = originX != lastX || originZ != lastZ;
        this.originX = originX;
        this.originZ = originZ;
        if (band != this.band) {
            this.band = band;
            this.bandPending = true;
            this.bandCursor = 0;
        }

        int size = this.size;

        // Columns new to the area or flagged: all of them now. Then a few due a fresh look, and after the band has
        // moved a share of the rest, each in the area's order from where the last tick stopped
        int dx = originX - lastX, dz = originZ - lastZ;
        boolean all = this.flagged || lastX == Integer.MIN_VALUE || Math.abs((long) dx) >= size || Math.abs((long) dz) >= size;
        this.flagged = false;
        int newFromI = dx > 0 ? size - dx : 0, newToI = dx > 0 ? size : dx < 0 ? -dx : 0;
        int newFromJ = dz > 0 ? size - dz : 0, newToJ = dz > 0 ? size : dz < 0 ? -dz : 0;
        for (int j = 0; j < size; j++) {
            if (all || (j >= newFromJ && j < newToJ))
                changed |= this.scanRow(source, j, 0, size);
            else if (newFromI < newToI)
                changed |= this.scanRow(source, j, newFromI, newToI);
        }
        // Not after looking at every column
        if (!all)
            changed |= this.refresh(source);
        if (this.bandPending)
            changed |= this.scanBand(source);
        if (changed)
            this.prepare();
    }

    private boolean scanRow(IHeatSource source, int j, int fromI, int toI) {
        boolean changed = false;
        int z = this.originZ + j;
        for (int i = fromI; i < toI; i++) {
            int x = this.originX + i;
            int slot = this.slot(x, z);
            if (this.slotStale[slot] || this.slotX[slot] != x || this.slotZ[slot] != z)
                changed |= this.look(source, slot, x, z);
        }
        return changed;
    }

    /**
     * Looks again at the next few columns due a fresh look, every one over {@link #REFRESH_TICKS}
     */
    private boolean refresh(IHeatSource source) {
        int cells = this.size * this.size;
        int count = refreshPerTick(this.size);
        boolean changed = false;
        for (int n = 0; n < count; n++) {
            int k = this.refreshCursor;
            this.refreshCursor = (k + 1) % cells;
            int x = this.originX + k % this.size, z = this.originZ + k / this.size;
            changed |= this.look(source, this.slot(x, z), x, z);
        }
        return changed;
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
    private boolean scanBand(IHeatSource source) {
        boolean changed = false;
        int size = this.size, cells = size * size;
        int budget = BAND_BUDGET;
        while (this.bandCursor < cells && budget > 0) {
            int k = this.bandCursor++;
            int x = this.originX + k % size, z = this.originZ + k / size;
            int slot = this.slot(x, z);
            if (this.slotBand[slot] != this.band || this.slotX[slot] != x || this.slotZ[slot] != z) {
                changed |= this.look(source, slot, x, z);
                budget--;
            }
        }
        if (this.bandCursor >= cells)
            this.bandPending = false;
        return changed;
    }

    /**
     * Looks at a column through the band, keeping what is found in its slot
     *
     * @return whether anything is different from what the slot held
     */
    private boolean look(IHeatSource source, int slot, int x, int z) {
        float surface = 0F, heat = 0F, bottom = 0F;
        if (source.hotSurface(x, z, this.band + BAND_ABOVE, this.band - BAND_BELOW, this.found)) {
            surface = this.found[0];
            heat = Mth.clamp(this.found[1], 0F, 1F);
            bottom = Math.min(this.found[2], surface);
        }
        boolean changed = this.slotX[slot] != x || this.slotZ[slot] != z || this.slotHeat[slot] != heat
                || (heat > 0F && (this.slotSurface[slot] != surface || this.slotBottom[slot] != bottom));
        this.slotX[slot] = x;
        this.slotZ[slot] = z;
        this.slotBand[slot] = this.band;
        this.slotSurface[slot] = surface;
        this.slotHeat[slot] = heat;
        this.slotBottom[slot] = bottom;
        this.slotStale[slot] = false;
        return changed;
    }

    /**
     * Has a column looked at again on the next update, if it is in the area: a block in it changed
     */
    public void columnChanged(int x, int z) {
        int slot = this.slot(x, z);
        if (this.slotX[slot] == x && this.slotZ[slot] == z) {
            this.slotStale[slot] = true;
            this.flagged = true;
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

    /**
     * Copies the cells out in the area's order, the heat spread to the cells around and the heights two further
     */
    private void prepare() {
        this.version++;
        int size = this.size;
        int cells = size * size;
        float[] ownHeat = this.ownHeat;
        float[] ownSurface = this.ownSurface;
        float[] ownBottom = this.ownBottom;
        for (int j = 0; j < size; j++) {
            int rowSlot = Math.floorMod(this.originZ + j, size) * size;
            for (int i = 0; i < size; i++) {
                int slot = rowSlot + Math.floorMod(this.originX + i, size);
                int k = j * size + i;
                ownHeat[k] = this.slotHeat[slot];
                ownSurface[k] = this.slotSurface[slot];
                ownBottom[k] = this.slotBottom[slot];
            }
        }

        int hot = 0;
        float lowest = Float.MAX_VALUE, highest = -Float.MAX_VALUE;
        for (int j = 0; j < size; j++) {
            for (int i = 0; i < size; i++) {
                int k = j * size + i;
                float h = ownHeat[k];
                float s = ownSurface[k];
                float b = ownBottom[k];
                boolean own = h > 0F;
                // The hottest neighbor's heat, a share of it, and its heights where the cell has none of its own; of
                // two as hot, the taller column of hot air (a fall beside a pool)
                float best = 0F;
                float bestSurface = 0F;
                float bestBottom = 0F;
                for (int dj = -1; dj <= 1; dj++) {
                    int nj = j + dj;
                    if (nj < 0 || nj >= size)
                        continue;
                    for (int di = -1; di <= 1; di++) {
                        int ni = i + di;
                        if ((di == 0 && dj == 0) || ni < 0 || ni >= size)
                            continue;
                        int n = nj * size + ni;
                        if (ownHeat[n] > best || (ownHeat[n] == best && best > 0F
                                && ownSurface[n] - ownBottom[n] > bestSurface - bestBottom)) {
                            best = ownHeat[n];
                            bestSurface = ownSurface[n];
                            bestBottom = ownBottom[n];
                        }
                    }
                }
                float spread = best * SPREAD;
                if (spread > h) {
                    h = spread;
                    if (!own) {
                        s = bestSurface;
                        b = bestBottom;
                    }
                }
                this.heat[k] = h;
                this.surface[k] = s;
                this.bottom[k] = b;
                this.hasSurface[k] = h > 0F;
                if (h > 0F) {
                    hot++;
                    lowest = Math.min(lowest, b);
                    highest = Math.max(highest, s);
                }
            }
        }
        // Heights two cells past the heat, the shader reading between a cell and the next
        for (int pass = 0; pass < 2; pass++) {
            System.arraycopy(this.hasSurface, 0, this.spreadSurface, 0, cells);
            for (int j = 0; j < size; j++) {
                for (int i = 0; i < size; i++) {
                    int k = j * size + i;
                    if (this.hasSurface[k])
                        continue;
                    int n = i > 0 && this.hasSurface[k - 1] ? k - 1
                            : i + 1 < size && this.hasSurface[k + 1] ? k + 1
                            : j > 0 && this.hasSurface[k - size] ? k - size
                            : j + 1 < size && this.hasSurface[k + size] ? k + size : -1;
                    if (n >= 0) {
                        this.surface[k] = this.surface[n];
                        this.bottom[k] = this.bottom[n];
                        this.spreadSurface[k] = true;
                    }
                }
            }
            System.arraycopy(this.spreadSurface, 0, this.hasSurface, 0, cells);
        }
        this.hotCells = hot;
        this.lowest = hot > 0 ? lowest : 0F;
        this.highest = hot > 0 ? highest : 0F;
    }

    private void forget() {
        this.originX = Integer.MIN_VALUE;
        this.originZ = Integer.MIN_VALUE;
        this.band = Integer.MIN_VALUE;
        this.bandPending = false;
        Arrays.fill(this.slotX, Integer.MIN_VALUE);
        Arrays.fill(this.slotZ, Integer.MIN_VALUE);
        Arrays.fill(this.slotStale, false);
    }

    /**
     * Forgets everything; the next update looks at every column afresh
     */
    public void clear() {
        this.forget();
        Arrays.fill(this.heat, 0F);
        this.hotCells = 0;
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

    public float heat(int i, int j) {
        return this.heat[j * this.size + i];
    }

    /**
     * The height of the surface at a cell, its own or spread from one near; meaningless where {@link #hasSurface} isn't
     */
    public float surface(int i, int j) {
        return this.surface[j * this.size + i];
    }

    /**
     * The bottom of the hot air at a cell: its surface but under a lavafall, where the fall lands; meaningless where
     * {@link #hasSurface} isn't
     */
    public float bottom(int i, int j) {
        return this.bottom[j * this.size + i];
    }

    public boolean hasSurface(int i, int j) {
        return this.hasSurface[j * this.size + i];
    }
}
