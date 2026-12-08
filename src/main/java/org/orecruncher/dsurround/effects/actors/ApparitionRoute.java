// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/actors/ApparitionRoute.java @ 6f9c6e1c

package org.orecruncher.dsurround.effects.actors;

import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.util.math.BlockPos;

import javax.annotation.Nullable;

import java.util.PriorityQueue;

/**
 * The way an apparition goes from where it is to its next haunt, around what is in the way: an A* search over the
 * places it can stand, one block apart, stepping up a block or down a few, cutting a corner only where both sides are
 * clear. It glides, but along the ground, as something that once walked there would. Searched once each time it sets
 * off, over a few thousand places at most, so a haunt walled off or out of reach is given up rather than searched for.
 * <p>
 * What it can stand on is asked of a {@link Footing}, so the search knows nothing of the world (and tests can give it
 * a made-up one). Places are packed in a long as 1.12.2's {@link BlockPos#toLong()} packs them ({@link #asLong},
 * {@link #getX}...: 1.12.2's {@code BlockPos} has no static unpacking, which 26.x's has).
 */
public final class ApparitionRoute {

    /**
     * Whether an apparition can stand with its feet in a block
     */
    @FunctionalInterface
    public interface Footing {
        boolean standable(int x, int y, int z);
    }

    // How far it may step up, and drop down, in blocks
    static final int CLIMB = 1;
    static final int DROP = 3;
    // The most places looked at before giving up
    static final int MAX_NODES = 3000;
    // How near to the goal is there, across and up or down, in blocks
    private static final int ARRIVE = 1;
    private static final int ARRIVE_Y = 2;
    private static final double DIAGONAL = Math.sqrt(2D);
    // Stepping up costs a little more than going on level, so a way around a hump is taken when it is no longer
    private static final double CLIMB_COST = 0.5D;
    private static final int[][] DIRECTIONS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    // A place waiting to be looked at, with its cost so far and the least still to go. A class, not the 26.x line's
    // record (Jabel can't compile records).
    private static final class Open {
        final long pos;
        final double f;

        Open(long pos, double f) {
            this.pos = pos;
            this.f = f;
        }
    }

    // 1.12.2's BlockPos packing: x in the top 26 bits, then y in 12, then z in 26
    private static final int Z_BITS = 26;
    private static final int Y_BITS = 12;
    private static final int X_BITS = 26;
    private static final int Y_SHIFT = Z_BITS;
    private static final int X_SHIFT = Y_SHIFT + Y_BITS;

    private ApparitionRoute() {
    }

    /**
     * The places it passes through on its way, from the first step to the goal (or next to it), packed as
     * {@link #asLong}; null if there is no way within the search, or it can't stand where it starts.
     *
     * @param from where its feet are
     * @param to   where it is going: its feet there
     */
    @Nullable
    public static long[] find(Footing footing, BlockPos from, BlockPos to) {
        return find(footing, from, to, MAX_NODES);
    }

    @Nullable
    static long[] find(Footing footing, BlockPos from, BlockPos to, int maxNodes) {
        var cache = new Long2ByteOpenHashMap();
        cache.defaultReturnValue((byte) -1);
        Footing known = (x, y, z) -> {
            long key = asLong(x, y, z);
            byte value = cache.get(key);
            if (value < 0) {
                value = (byte) (footing.standable(x, y, z) ? 1 : 0);
                cache.put(key, value);
            }
            return value == 1;
        };

        long start = from.toLong();
        if (arrived(from.getX(), from.getY(), from.getZ(), to))
            return new long[0];

        var cost = new Long2DoubleOpenHashMap();
        cost.defaultReturnValue(Double.MAX_VALUE);
        var cameFrom = new Long2LongOpenHashMap();
        var open = new PriorityQueue<Open>((a, b) -> Double.compare(a.f, b.f));
        cost.put(start, 0D);
        open.add(new Open(start, heuristic(from.getX(), from.getY(), from.getZ(), to)));

        int looked = 0;
        while (!open.isEmpty() && looked < maxNodes) {
            var node = open.poll();
            long pos = node.pos;
            int x = getX(pos), y = getY(pos), z = getZ(pos);
            double here = cost.get(pos);
            // An older, dearer copy of a place already reached more cheaply
            if (node.f > here + heuristic(x, y, z, to) + 1e-9)
                continue;
            looked++;
            if (arrived(x, y, z, to))
                return route(cameFrom, start, pos);

            for (var d : DIRECTIONS) {
                int nx = x + d[0], nz = z + d[1];
                int ny = step(known, nx, y, nz);
                if (ny == Integer.MIN_VALUE)
                    continue;
                boolean diagonal = d[0] != 0 && d[1] != 0;
                // No cutting a corner past a wall or a tree
                if (diagonal && (step(known, x + d[0], y, z) == Integer.MIN_VALUE || step(known, x, y, z + d[1]) == Integer.MIN_VALUE))
                    continue;
                double next = here + (diagonal ? DIAGONAL : 1D) + (ny > y ? CLIMB_COST : 0D);
                long key = asLong(nx, ny, nz);
                if (next < cost.get(key)) {
                    cost.put(key, next);
                    cameFrom.put(key, pos);
                    open.add(new Open(key, next + heuristic(nx, ny, nz, to)));
                }
            }
        }
        return null;
    }

    /**
     * The height its feet are at stepping into a column from a height: on level, up a step, or down a drop, the
     * nearest first; MIN_VALUE if it can't
     */
    static int step(Footing footing, int x, int y, int z) {
        if (footing.standable(x, y, z))
            return y;
        for (int up = 1; up <= CLIMB; up++)
            if (footing.standable(x, y + up, z))
                return y + up;
        for (int down = 1; down <= DROP; down++)
            if (footing.standable(x, y - down, z))
                return y - down;
        return Integer.MIN_VALUE;
    }

    private static boolean arrived(int x, int y, int z, BlockPos to) {
        return Math.abs(x - to.getX()) <= ARRIVE && Math.abs(z - to.getZ()) <= ARRIVE && Math.abs(y - to.getY()) <= ARRIVE_Y;
    }

    // Octile distance across, and the height to make up: never more than the way costs
    private static double heuristic(int x, int y, int z, BlockPos to) {
        int dx = Math.abs(x - to.getX()), dz = Math.abs(z - to.getZ());
        return Math.max(dx, dz) + (DIAGONAL - 1D) * Math.min(dx, dz) + Math.abs(y - to.getY()) * 0.1D;
    }

    private static long[] route(Long2LongOpenHashMap cameFrom, long start, long end) {
        var steps = new LongArrayList();
        for (long pos = end; pos != start; pos = cameFrom.get(pos))
            steps.add(pos);
        var result = new long[steps.size()];
        for (int i = 0; i < result.length; i++)
            result[i] = steps.getLong(result.length - 1 - i);
        return result;
    }

    /**
     * A place packed as 1.12.2's {@link BlockPos#toLong()} packs it
     */
    public static long asLong(int x, int y, int z) {
        return ((long) x & ((1L << X_BITS) - 1)) << X_SHIFT | ((long) y & ((1L << Y_BITS) - 1)) << Y_SHIFT | ((long) z & ((1L << Z_BITS) - 1));
    }

    public static int getX(long packed) {
        return (int) (packed << (64 - X_SHIFT - X_BITS) >> (64 - X_BITS));
    }

    public static int getY(long packed) {
        return (int) (packed << (64 - Y_SHIFT - Y_BITS) >> (64 - Y_BITS));
    }

    public static int getZ(long packed) {
        return (int) (packed << (64 - Z_BITS) >> (64 - Z_BITS));
    }
}
