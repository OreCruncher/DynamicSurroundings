// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/seasons/LeafPatches.java @ 0656894b4f

package org.orecruncher.dsurround.effects.seasons;

/**
 * Tree-sized patches of leaves that turn together in autumn, from the block position alone, so every player sees the
 * same trees. The ground is divided into cells {@link #CELL} blocks wide, each with one point placed at random in it;
 * a block belongs to the nearest point (Voronoi), which gives irregular patches about a crown's size rather than
 * squares. Height plays no part, so a tree is one patch from its lowest leaves to its top.
 */
public final class LeafPatches {

    /**
     * The width of a cell, in blocks: about a crown's
     */
    public static final int CELL = 5;

    private LeafPatches() {
    }

    /**
     * The patch a column of blocks belongs to, as a hash: the same for every block of the patch
     */
    public static long patch(int x, int z) {
        int cellX = Math.floorDiv(x, CELL);
        int cellZ = Math.floorDiv(z, CELL);
        double blockX = x + 0.5D;
        double blockZ = z + 0.5D;
        long best = 0L;
        double bestDistance = Double.MAX_VALUE;
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                int cx = cellX + dx;
                int cz = cellZ + dz;
                long hash = hash(cx, cz);
                double pointX = (cx + unit(hash, 0)) * CELL;
                double pointZ = (cz + unit(hash, 16)) * CELL;
                double distance = (blockX - pointX) * (blockX - pointX) + (blockZ - pointZ) * (blockZ - pointZ);
                if (distance < bestDistance) {
                    bestDistance = distance;
                    best = hash;
                }
            }
        }
        return best;
    }

    /**
     * A block's own hash, for what differs from block to block within a patch
     */
    public static long block(int x, int y, int z) {
        return mix(x * 0x9E3779B97F4A7C15L ^ y * 0xD1B54A32D192ED03L ^ z * 0xC2B2AE3D27D4EB4FL ^ 0x5DEECE66DL);
    }

    /**
     * 16 bits of a hash, from {@code shift}, as 0 up to 1
     */
    public static float unit(long hash, int shift) {
        return ((hash >>> shift) & 0xFFFFL) / 65536F;
    }

    private static long hash(int cellX, int cellZ) {
        return mix(cellX * 0x9E3779B97F4A7C15L ^ cellZ * 0xC2B2AE3D27D4EB4FL);
    }

    // SplitMix64's finalizer
    private static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }
}
