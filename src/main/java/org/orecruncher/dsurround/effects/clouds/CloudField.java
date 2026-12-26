// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/clouds/CloudField.java @ 2817a4d0e7

package org.orecruncher.dsurround.effects.clouds;

import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.runtime.weather.CloudCover;

import java.util.Arrays;

/**
 * The clouds around the camera, as blocks: a grid of {@link #CELL} by {@link #CELL} cells, each with a column of cloud
 * in each layer, from a base to a top. The low layer's columns start at much the same base (a cloud's base is flat, where
 * the air is cool enough for it to form) and reach up as far as noise and the {@link CloudCover} let them, in steps of
 * {@link #STEP} blocks: scattered puffs, towers, or a deck. Seen from below a flat base is a slab, so a cloud's thin
 * edge is tucked up a step and the middle of a tall one hangs a step lower (see {@link #lowColumn}). The high layer's
 * are thin streaks, drawn out one way.
 * <p>
 * Cells are in "cloud space": where they are in the world less how far the clouds have drifted. The grid is worked out
 * around the cell the camera is in, so the same cell has the same column wherever it is seen from. Heights are in blocks
 * from the dimension's cloud height.
 * <p>
 * The clouds change a cell at a time, not all at once: each cell is worked out again only on its own turn (see
 * {@link #update}), so as they grow, shrink and come and go, single blocks change here and there rather than the whole
 * sky jumping. A cell already in a cloud stays until the noise is clearly out of it, and its height changes only once
 * the noise is clearly a step away, so a cell near the edge doesn't flicker in and out. When the camera moves into another
 * cell the grid's columns are moved with it, and only the cells new to it are worked out.
 * Cells far from the camera's (past {@link #NEAR_CELLS}) have a turn only every {@link #FAR_TURNS} rounds of turns.
 * <p>
 * A cell that changes keeps the column it had before for {@link #FADE_TICKS}, so the change can be drawn fading in or
 * out (see {@link CloudMesh}): what is in both columns is settled, what is in only one is changing. It isn't worked out
 * again until that is over, which, as it is a turn's length, is by its next turn.
 */
public final class CloudField {

    /**
     * A cell's width, in blocks: vanilla's
     */
    public static final int CELL = 12;
    /**
     * The low clouds' heights go up and down in steps this many blocks tall: vanilla's thickness
     */
    public static final int STEP = 4;
    /**
     * How far above the cloud height the high streaks are, in blocks, and how thick
     */
    public static final int HIGH = 80;
    public static final int HIGH_THICKNESS = 1;
    /**
     * How many cells across the low clouds' shapes are, about; and the streaks' along their length, and across it
     */
    static final double LOW_SCALE = 1D / 7D;
    static final double STREAK_LENGTH = 1D / 24D;
    static final double STREAK_WIDTH = 1D / 3D;
    /**
     * How far past the edge of a cloud, as a share of the sky, the noise must go before a cell already in it leaves it
     */
    static final float HOLD = 0.04F;
    /**
     * How far past half a step the noise's thickness must go, in steps, before a cell's height changes
     */
    static final float HOLD_STEPS = 0.2F;
    /**
     * How long a change takes to fade in or out, in ticks: a cell's turn comes this often (see CloudHandler), so one
     * change is over before the next can start
     */
    public static final int FADE_TICKS = 20;
    /**
     * Cells further than this from the camera's, either way, are worked out once in {@link #FAR_TURNS} times as many
     * updates as those nearer: about the render distance, past which a cloud a step taller or gone a few seconds later
     * isn't seen, and where most of a large grid's cells are (three quarters at vanilla's default Cloud Distance)
     */
    static final int NEAR_CELLS = 24;
    static final int FAR_TURNS = 3;
    // A change long enough ago to be over
    private static final int LONG_AGO = Integer.MIN_VALUE;
    // A share of the cells under a deck hang a step lower, ragged, once the base has lowered this far
    private static final float RAGGED_FROM = 2 * STEP;
    private static final float RAGGED_SHARE = 0.2F;
    /**
     * A cloud's edge, out to this far into it (0 at its edge, 1 at its middle), sits a step higher, so from below it
     * rounds up to its rim
     */
    static final float TUCK_CORE = 0.2F;
    /**
     * And the middle of a cloud this many steps thick, from this far into it, hangs a step lower
     */
    static final int SAG_STEPS = 4;
    static final float SAG_CORE = 0.85F;
    // How a cell's base is shaped (lowShape): a ragged step under a lowered deck; or, under fair weather clouds, sagging
    // under a tall middle or tucked up at an edge. Held, as the rest of a column is, so a cell near where one starts
    // doesn't flicker
    private static final int RAGGED = 1;
    private static final int SAG = 2;
    private static final int TUCK = 4;

    private static final long LOW_SEED = 0x6C6F77L;
    private static final long DETAIL_SEED = 0x7461L;
    private static final long RAGGED_SEED = 0x726167L;
    private static final long HIGH_SEED = 0x63697272L;
    private static final long TURN_SEED = 0x7475726EL;

    /**
     * What the clouds are like over a cell: they follow the biome under it, so they build over wet ground and thin over
     * dry, as they drift
     */
    @FunctionalInterface
    public interface Cover {
        /**
         * @param cx the cloud space cell, east-west; and {@code cz} north-south
         */
        CloudCover at(int cx, int cz);

        /**
         * Whether what the clouds are like over a cell is known, not estimated: where it comes from what is under the
         * cell, whether that has loaded. A cell worked out from an estimate is worked out again once it is known.
         */
        default boolean isKnown(int cx, int cz) {
            return true;
        }

        /**
         * How many cells out from the grid's middle a cell can become known, at most: past it nothing under a cell is
         * ever loaded (the client keeps chunks only so far around the player), so an estimated cell there isn't asked
         * every tick whether it is known now, only on its own turn. Too small only waits for that turn
         */
        default int knownReach() {
            return Integer.MAX_VALUE;
        }
    }

    /**
     * The layers of cloud
     */
    public enum Layer {
        LOW, HIGH
    }

    private int radius = -1;
    private int size;
    // The cloud space cell at the grid's corner
    private int originX;
    private int originZ;
    // Each layer's columns, by cell: base and top, in blocks from the cloud height; no cloud where the top isn't above
    // the base. And the low layer's steps of thickness above the deck's base, 0 for none, which holding a height needs
    private int[] lowBase = new int[0];
    private int[] lowTop = new int[0];
    private int[] lowSteps = new int[0];
    // The low column's base shape: RAGGED, SAG, TUCK, or none
    private int[] lowShape = new int[0];
    private int[] highBase = new int[0];
    private int[] highTop = new int[0];
    // Each layer's column before its cell's last change, and the tick it changed on
    private int[] prevLowBase = new int[0];
    private int[] prevLowTop = new int[0];
    private int[] prevHighBase = new int[0];
    private int[] prevHighTop = new int[0];
    private int[] changeTick = new int[0];
    // The tick of the last update, and of the one before
    private long tick;
    private long lastTick = Long.MIN_VALUE;
    // Whether a cell has been worked out since it came into the grid
    private boolean[] known = new boolean[0];
    // Whether a cell was last worked out from an estimate of what the clouds are like over it
    private boolean[] estimated = new boolean[0];
    // Whether a cell's quads are to be built again: it changed, its fade ended, or it came into the grid (see
    // CloudSections). Cleared by whoever builds them.
    private boolean[] dirty = new boolean[0];
    // Goes up when every cell is to be built again: the grid made anew, or cleared
    private int generation;
    // Each cell's turn's hash (see turnOf), worked out as it came into the grid
    private int[] turnHash = new int[0];
    // Each cell's turn, near and far (see update), for turnsFor turns: a cell's turn doesn't change while it is in the
    // grid, and working it out was a division for every cell every tick
    private int[] nearTurn = new int[0];
    private int[] farTurn = new int[0];
    private int turnsFor = -1;
    // Spares, for moving the grid's columns without making new arrays each time
    private int[] spare = new int[0];
    private boolean[] spareKnown = new boolean[0];
    private int version;
    private boolean empty = true;
    // The column just worked out for a cell, by lowColumn and highColumn, for keep
    private int nextSteps;
    private int nextShape;
    private int nextLowBase;
    private int nextLowTop;
    private int nextHighBase;
    private int nextHighTop;

    /**
     * Works out every cell again, as one call to
     * {@link #update(CloudCover, int, int, int, double, float, float, long, int, int)} with a single turn, a fade's length
     * after the last, so any change before is over: for tests
     */
    public boolean update(CloudCover cover, int centerX, int centerZ, int radius, double time, float streakX, float streakZ) {
        long next = this.lastTick == Long.MIN_VALUE ? 0L : this.tick + FADE_TICKS;
        return this.update((cx, cz) -> cover, centerX, centerZ, radius, time, streakX, streakZ, next, 0, 1);
    }

    /**
     * As {@link #update(Cover, int, int, int, double, float, float, long, int, int)}, the clouds the same everywhere:
     * for tests
     */
    public boolean update(CloudCover cover, int centerX, int centerZ, int radius, double time, float streakX, float streakZ,
                          long tick, int turn, int turns) {
        return this.update((cx, cz) -> cover, centerX, centerZ, radius, time, streakX, streakZ, tick, turn, turns);
    }

    /**
     * Works out the cells whose turn it is again, and any new to the grid
     *
     * @param covers  what the clouds are like over each cell
     * @param centerX the cloud space cell the camera is in, east-west, and {@code centerZ} north-south
     * @param radius  how many cells out from it to go
     * @param time    how far the clouds have changed shape, in cells of noise: they change slowly as this goes up
     * @param streakX the way the high streaks run, for their noise; and {@code streakZ}
     * @param tick    the tick it is, which a change is timed from: one more than the last update's, as a rule
     * @param turn    whose turn it is, 0 to {@code turns - 1}: each cell has its own, scattered
     * @param turns   how many turns there are: each cell is worked out again once in this many calls, or (far from the
     *                camera's, past {@link #NEAR_CELLS}) once in {@link #FAR_TURNS} times as many
     * @return whether anything changed
     */
    public boolean update(Cover covers, int centerX, int centerZ, int radius, double time, float streakX, float streakZ,
                          long tick, int turn, int turns) {
        this.lastTick = this.lastTick == Long.MIN_VALUE ? tick - 1 : this.tick;
        this.tick = tick;
        boolean changed = false;
        if (radius != this.radius) {
            this.resize(radius);
            changed = true;
        }
        int newOriginX = centerX - radius;
        int newOriginZ = centerZ - radius;
        if (newOriginX != this.originX || newOriginZ != this.originZ) {
            this.moveTo(newOriginX, newOriginZ);
            changed = true;
        }

        // The far cells' turn: they take turns over FAR_TURNS rounds of the near cells', one round after another
        int farTurns = turns * FAR_TURNS;
        if (turns != this.turnsFor) {
            this.turnsFor = turns;
            for (int index = 0; index < this.turnHash.length; index++)
                this.turnsOf(index, turns);
        }
        int farTurn = turns <= 1 ? 0 : turn + turns * (int) Math.floorMod(Math.floorDiv(tick, (long) turns), (long) FAR_TURNS);

        float length = Mth.sqrt(streakX * streakX + streakZ * streakZ);
        float alongX = length > 0F ? streakX / length : 1F;
        float alongZ = length > 0F ? streakZ / length : 0F;
        int reach = covers.knownReach();

        for (int j = 0; j < this.size; j++) {
            int cz = this.originZ + j;
            int fromCameraZ = Math.abs(j - radius);
            for (int i = 0; i < this.size; i++) {
                int cx = this.originX + i;
                int index = i + j * this.size;
                boolean known = this.known[index];
                // Worked out from an estimate, and now known: again at once, and nothing held from the estimate. Past
                // the reach it can't be yet: most of a wide grid, which was asked every tick
                boolean nowKnown = known && this.estimated[index]
                        && Math.max(Math.abs(i - radius), fromCameraZ) <= reach && covers.isKnown(cx, cz);
                if (!known) {
                    this.turnHash[index] = turnHash(cx, cz);
                    this.turnsOf(index, turns);
                } else if (!nowKnown) {
                    changed |= this.fadeEnds(index, tick);
                    boolean far = Math.max(Math.abs(i - radius), fromCameraZ) > NEAR_CELLS;
                    if (!(far ? this.isDue(index, tick, farTurn, farTurns, this.farTurn) : this.isDue(index, tick, turn, turns, this.nearTurn)))
                        continue;
                }

                var cover = covers.at(cx, cz);
                boolean hold = known && !this.estimated[index];
                this.lowColumn(index, cx, cz, cover, hold, time);
                this.highColumn(index, cx, cz, cover, hold, time, alongX, alongZ);
                changed |= this.keep(index, known, tick);
                this.estimated[index] = !covers.isKnown(cx, cz);
            }
        }
        if (changed) {
            this.version++;
            this.empty = this.noneLeft();
        }
        return changed;
    }

    /**
     * Whether a cell's last change finishes fading on this tick, so it is drawn settled from here on; marks it to be
     * built again if so
     */
    private boolean fadeEnds(int index, long tick) {
        long since = tick - (long) this.changeTick[index];
        long sinceLast = this.lastTick - (long) this.changeTick[index];
        if (since >= FADE_TICKS && sinceLast < FADE_TICKS) {
            this.dirty[index] = true;
            return true;
        }
        return false;
    }

    /**
     * Whether a cell already worked out is to be worked out again now: not while a change is still fading (it is left
     * as it is until that is over), and only on its own turn
     */
    private boolean isDue(int index, long tick, int turn, int turns, int[] turnOf) {
        if (tick - (long) this.changeTick[index] < FADE_TICKS)
            return false;
        return turns <= 1 || turnOf[index] == turn;
    }

    /**
     * A cell's turns, near and far, out of {@code turns} (see {@link #update})
     */
    private void turnsOf(int index, int turns) {
        if (turns > 1)
            this.nearTurn[index] = Integer.remainderUnsigned(this.turnHash[index], turns);
        if (turns * FAR_TURNS > 1)
            this.farTurn[index] = Integer.remainderUnsigned(this.turnHash[index], turns * FAR_TURNS);
    }

    /**
     * Works out a cell's low column (into {@link #nextSteps}, {@link #nextShape}, {@link #nextLowBase} and
     * {@link #nextLowTop}): a flat base where the cover puts it and a top as high as the noise builds it. Under a lowered
     * deck the base is a step lower here and there, ragged; under fair weather clouds it is a step higher at a cloud's
     * thin edge (a one step edge rises whole) and a step lower under the middle of a tall one
     *
     * @param hold whether the cell's column from before counts, for holding it near an edge
     */
    private void lowColumn(int index, int cx, int cz, CloudCover cover, boolean hold, double time) {
        this.nextSteps = 0;
        this.nextShape = 0;
        this.nextLowBase = 0;
        this.nextLowTop = 0;
        if (cover.coverage() <= 0F)
            return;
        float lowFrom = 1F - cover.coverage();
        boolean was = hold && this.lowSteps[index] > 0;
        float rank = CloudNoise.rank(CloudNoise.layered(cx * LOW_SCALE, cz * LOW_SCALE, time, LOW_SEED));
        if (rank < (was ? lowFrom - HOLD : lowFrom))
            return;
        // How far inside the cloud the cell is: its middle builds up the most
        float core = cover.coverage() >= 1F ? 1F : Mth.clamp((rank - lowFrom) / cover.coverage(), 0F, 1F);
        float detail = CloudNoise.value(cx * 0.6D, cz * 0.6D, time * 2D, DETAIL_SEED);
        float span = cover.maxThickness() - cover.minThickness();
        float thickness = cover.minThickness() + span * (float) Math.pow(core, 1.3D) * (0.7F + 0.6F * detail);
        thickness = Mth.clamp(thickness, cover.minThickness(), cover.maxThickness());
        float wanted = thickness / STEP;
        int held = this.lowSteps[index];
        int steps = was && Math.abs(wanted - held) < 0.5F + HOLD_STEPS ? held : Math.max(1, Math.round(wanted));
        int base = -Math.round(cover.baseDrop() / STEP) * STEP;
        int top = base + steps * STEP;
        int wasShape = was ? this.lowShape[index] : 0;
        int shape = 0;
        if (cover.baseDrop() >= RAGGED_FROM) {
            // A lowered deck: ragged here and there
            float lowerFrom = 1F - RAGGED_SHARE - ((wasShape & RAGGED) != 0 ? HOLD : 0F);
            if (CloudNoise.value(cx * 0.8D, cz * 0.8D, time * 3D, RAGGED_SEED) > lowerFrom)
                shape = RAGGED;
        } else if (core < TUCK_CORE + ((wasShape & TUCK) != 0 ? HOLD : 0F)) {
            shape = TUCK;
        } else if (steps >= SAG_STEPS && core > SAG_CORE - ((wasShape & SAG) != 0 ? HOLD : 0F)) {
            shape = SAG;
        }
        int b = base;
        if (shape == TUCK) {
            b += STEP;
            top = Math.max(top, b + STEP);
        } else if (shape != 0) {
            b -= STEP;
        }
        this.nextSteps = steps;
        this.nextShape = shape;
        this.nextLowBase = b;
        this.nextLowTop = top;
    }

    /**
     * Works out a cell's high streak (into {@link #nextHighBase} and {@link #nextHighTop}), drawn out one way: noise
     * stretched along it. None where the low column, worked out first, towers up into it.
     *
     * @param alongX the way the streaks run, of length 1; and {@code alongZ}
     */
    private void highColumn(int index, int cx, int cz, CloudCover cover, boolean hold, double time, float alongX, float alongZ) {
        this.nextHighBase = 0;
        this.nextHighTop = 0;
        if (cover.cirrus() <= 0F)
            return;
        float highFrom = 1F - cover.cirrus();
        boolean was = hold && this.highTop[index] > this.highBase[index];
        double along = cx * alongX + cz * alongZ;
        double across = -cx * alongZ + cz * alongX;
        float rank = CloudNoise.rank(CloudNoise.layered(along * STREAK_LENGTH, across * STREAK_WIDTH, time * 0.5D, HIGH_SEED));
        if (rank >= (was ? highFrom - HOLD : highFrom) && this.nextLowTop < HIGH) {
            this.nextHighBase = HIGH;
            this.nextHighTop = HIGH + HIGH_THICKNESS;
        }
    }

    /**
     * Keeps the column just worked out for a cell. One new to the grid is there at once; one that differs from before
     * keeps what it was, to fade from.
     *
     * @return whether it differs from before
     */
    private boolean keep(int index, boolean known, long tick) {
        int b = this.nextLowBase, t = this.nextLowTop, hb = this.nextHighBase, ht = this.nextHighTop;
        boolean differs = this.lowBase[index] != b || this.lowTop[index] != t
                || this.highBase[index] != hb || this.highTop[index] != ht;
        if (!known) {
            // New to the grid, at its edge or as the clouds start: there at once
            this.prevLowBase[index] = b;
            this.prevLowTop[index] = t;
            this.prevHighBase[index] = hb;
            this.prevHighTop[index] = ht;
            this.changeTick[index] = LONG_AGO;
        } else if (differs) {
            this.prevLowBase[index] = this.lowBase[index];
            this.prevLowTop[index] = this.lowTop[index];
            this.prevHighBase[index] = this.highBase[index];
            this.prevHighTop[index] = this.highTop[index];
            this.changeTick[index] = (int) tick;
        }
        if (differs || !known)
            this.dirty[index] = true;
        this.lowBase[index] = b;
        this.lowTop[index] = t;
        this.lowSteps[index] = this.nextSteps;
        this.lowShape[index] = this.nextShape;
        this.highBase[index] = hb;
        this.highTop[index] = ht;
        this.known[index] = true;
        return differs;
    }

    /**
     * Which turn a cell is worked out on: scattered, so the cells changing at any one time are spread over the sky
     */
    static int turnOf(int cx, int cz, int turns) {
        return turns <= 1 ? 0 : Integer.remainderUnsigned(turnHash(cx, cz), turns);
    }

    private static int turnHash(int cx, int cz) {
        long h = TURN_SEED ^ (cx * 0x9E3779B97F4A7C15L) ^ (cz * 0xC2B2AE3D27D4EB4FL);
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return (int) (h >>> 32);
    }

    private void resize(int radius) {
        this.radius = radius;
        this.size = 2 * radius + 1;
        int cells = this.size * this.size;
        this.lowBase = new int[cells];
        this.lowTop = new int[cells];
        this.lowSteps = new int[cells];
        this.lowShape = new int[cells];
        this.highBase = new int[cells];
        this.highTop = new int[cells];
        this.known = new boolean[cells];
        this.estimated = new boolean[cells];
        this.dirty = new boolean[cells];
        this.generation++;
        this.turnHash = new int[cells];
        this.nearTurn = new int[cells];
        this.farTurn = new int[cells];
        this.prevLowBase = new int[cells];
        this.prevLowTop = new int[cells];
        this.prevHighBase = new int[cells];
        this.prevHighTop = new int[cells];
        this.changeTick = new int[cells];
        this.spare = new int[cells];
        this.spareKnown = new boolean[cells];
    }

    /**
     * Moves the grid's corner, keeping each column with its cell: those that fall off the grid are dropped, and those
     * new to it are left to be worked out
     */
    private void moveTo(int newOriginX, int newOriginZ) {
        int dx = newOriginX - this.originX;
        int dz = newOriginZ - this.originZ;
        this.originX = newOriginX;
        this.originZ = newOriginZ;
        this.lowBase = this.shifted(this.lowBase, dx, dz);
        this.lowTop = this.shifted(this.lowTop, dx, dz);
        this.lowSteps = this.shifted(this.lowSteps, dx, dz);
        this.lowShape = this.shifted(this.lowShape, dx, dz);
        this.highBase = this.shifted(this.highBase, dx, dz);
        this.highTop = this.shifted(this.highTop, dx, dz);
        this.turnHash = this.shifted(this.turnHash, dx, dz);
        this.nearTurn = this.shifted(this.nearTurn, dx, dz);
        this.farTurn = this.shifted(this.farTurn, dx, dz);
        this.prevLowBase = this.shifted(this.prevLowBase, dx, dz);
        this.prevLowTop = this.shifted(this.prevLowTop, dx, dz);
        this.prevHighBase = this.shifted(this.prevHighBase, dx, dz);
        this.prevHighTop = this.shifted(this.prevHighTop, dx, dz);
        this.changeTick = this.shifted(this.changeTick, dx, dz);

        this.known = this.shifted(this.known, dx, dz);
        this.estimated = this.shifted(this.estimated, dx, dz);
        this.dirty = this.shifted(this.dirty, dx, dz);
    }

    /**
     * Flags moved with their cells, into the spare array; false for those new to the grid. The one handed in becomes
     * the spare.
     */
    private boolean[] shifted(boolean[] values, int dx, int dz) {
        var moved = this.spareKnown;
        for (int j = 0; j < this.size; j++)
            for (int i = 0; i < this.size; i++) {
                int oi = i + dx;
                int oj = j + dz;
                moved[i + j * this.size] = oi >= 0 && oj >= 0 && oi < this.size && oj < this.size
                        && values[oi + oj * this.size];
            }
        this.spareKnown = values;
        return moved;
    }

    /**
     * A layer's values moved with their cells, into the spare array; the one handed in becomes the spare
     */
    private int[] shifted(int[] values, int dx, int dz) {
        var moved = this.spare;
        for (int j = 0; j < this.size; j++)
            for (int i = 0; i < this.size; i++) {
                int oi = i + dx;
                int oj = j + dz;
                boolean inside = oi >= 0 && oj >= 0 && oi < this.size && oj < this.size;
                moved[i + j * this.size] = inside ? values[oi + oj * this.size] : 0;
            }
        this.spare = values;
        return moved;
    }

    /**
     * Forgets the clouds
     */
    public void clear() {
        Arrays.fill(this.lowBase, 0);
        Arrays.fill(this.lowTop, 0);
        Arrays.fill(this.lowSteps, 0);
        Arrays.fill(this.lowShape, 0);
        Arrays.fill(this.highBase, 0);
        Arrays.fill(this.highTop, 0);
        Arrays.fill(this.prevLowBase, 0);
        Arrays.fill(this.prevLowTop, 0);
        Arrays.fill(this.prevHighBase, 0);
        Arrays.fill(this.prevHighTop, 0);
        Arrays.fill(this.known, false);
        Arrays.fill(this.estimated, false);
        Arrays.fill(this.dirty, false);
        this.empty = true;
        this.generation++;
        this.version++;
    }

    /**
     * Cells along each side of the grid
     */
    public int size() {
        return this.size;
    }

    public int radius() {
        return this.radius;
    }

    /**
     * The cloud space cell at the grid's corner, east-west, and {@link #originZ} north-south
     */
    public int originX() {
        return this.originX;
    }

    public int originZ() {
        return this.originZ;
    }

    /**
     * Goes up when every cell is to be built again: the grid made anew, or cleared
     */
    public int generation() {
        return this.generation;
    }

    /**
     * Whether a cell's quads are to be built again since {@link #clearDirty}: it changed, its fade ended, or it came into
     * the grid. False outside the grid.
     */
    public boolean isDirty(int i, int j) {
        if (i < 0 || j < 0 || i >= this.size || j >= this.size)
            return false;
        return this.dirty[i + j * this.size];
    }

    /**
     * Marks every cell's quads as built
     */
    public void clearDirty() {
        Arrays.fill(this.dirty, false);
    }

    /**
     * Goes up each time the clouds change
     */
    public int version() {
        return this.version;
    }

    /**
     * Whether there are no clouds at all
     */
    public boolean isEmpty() {
        return this.empty;
    }

    /**
     * Whether no cell has cloud, nor any fading out
     */
    private boolean noneLeft() {
        for (int c = 0; c < this.lowTop.length; c++) {
            if (this.lowTop[c] > this.lowBase[c] || this.highTop[c] > this.highBase[c])
                return false;
            boolean fading = this.tick - (long) this.changeTick[c] < FADE_TICKS;
            if (fading && (this.prevLowTop[c] > this.prevLowBase[c] || this.prevHighTop[c] > this.prevHighBase[c]))
                return false;
        }
        return true;
    }

    /**
     * The tick of the last update
     */
    public long tick() {
        return this.tick;
    }

    /**
     * Whether a cell's last change is still fading in or out, as of the last update; not outside the grid
     */
    public boolean isFading(int i, int j) {
        if (i < 0 || j < 0 || i >= this.size || j >= this.size)
            return false;
        return this.tick - (long) this.changeTick[i + j * this.size] < FADE_TICKS;
    }

    /**
     * The tick a cell last changed on; long ago if it hasn't since it came into the grid
     */
    public long changeTick(int i, int j) {
        return this.changeTick[i + j * this.size];
    }

    /**
     * The base of a cell's column in a layer before its last change; 0 outside the grid
     */
    public int previousBase(Layer layer, int i, int j) {
        if (i < 0 || j < 0 || i >= this.size || j >= this.size)
            return 0;
        return (layer == Layer.LOW ? this.prevLowBase : this.prevHighBase)[i + j * this.size];
    }

    /**
     * The top of a cell's column in a layer before its last change; 0 outside the grid
     */
    public int previousTop(Layer layer, int i, int j) {
        if (i < 0 || j < 0 || i >= this.size || j >= this.size)
            return 0;
        return (layer == Layer.LOW ? this.prevLowTop : this.prevHighTop)[i + j * this.size];
    }

    /**
     * The base of the settled part of a cell's column in a layer: what is in it both before and after a change still
     * fading, or else all of it. None settled where {@link #settledTop} isn't above it.
     */
    public int settledBase(Layer layer, int i, int j) {
        int base = this.base(layer, i, j);
        return this.isFading(i, j) ? Math.max(base, this.previousBase(layer, i, j)) : base;
    }

    /**
     * The top of the settled part of a cell's column in a layer (see {@link #settledBase})
     */
    public int settledTop(Layer layer, int i, int j) {
        int top = this.top(layer, i, j);
        return this.isFading(i, j) ? Math.min(top, this.previousTop(layer, i, j)) : top;
    }

    /**
     * Whether there is cloud in a cell of a layer; none outside the grid
     */
    public boolean has(Layer layer, int i, int j) {
        return this.top(layer, i, j) > this.base(layer, i, j);
    }

    /**
     * The base of a cell's column in a layer, in blocks from the cloud height; 0 outside the grid
     */
    public int base(Layer layer, int i, int j) {
        if (i < 0 || j < 0 || i >= this.size || j >= this.size)
            return 0;
        return (layer == Layer.LOW ? this.lowBase : this.highBase)[i + j * this.size];
    }

    /**
     * The top of a cell's column in a layer, in blocks from the cloud height; 0 outside the grid
     */
    public int top(Layer layer, int i, int j) {
        if (i < 0 || j < 0 || i >= this.size || j >= this.size)
            return 0;
        return (layer == Layer.LOW ? this.lowTop : this.highTop)[i + j * this.size];
    }

    /**
     * How many cells of a layer have cloud
     */
    public int count(Layer layer) {
        int n = 0;
        for (int j = 0; j < this.size; j++)
            for (int i = 0; i < this.size; i++)
                if (this.has(layer, i, j))
                    n++;
        return n;
    }

    /**
     * The lowest base of the low clouds, in blocks from the cloud height; 0 with none
     */
    public int lowestBase() {
        int lowest = Integer.MAX_VALUE;
        for (int c = 0; c < this.lowBase.length; c++)
            if (this.lowTop[c] > this.lowBase[c])
                lowest = Math.min(lowest, this.lowBase[c]);
        return lowest == Integer.MAX_VALUE ? 0 : lowest;
    }
}
