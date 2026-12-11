// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.effects.heathaze;

/**
 * How a column's hot surface is found ({@link IHeatSource#hotSurface}), over the blocks as {@link IBlocks} gives them:
 * the world in the game, a stand-in in the tests. Looking down from the band's top, the first hot block open to the air
 * above is the surface (a pool, a flow, magma). The air beside falling lava under it is hot too, down to the lowest
 * falling block with an open side: a fall down a cliff or out of a ceiling hazes its height, one in a closed shaft
 * doesn't (no one sees that air), and inside a wide curtain of falls only the columns at its edges reach down. A hot
 * liquid covered over (a source in the ceiling, a lake under rock) counts only through such a fall under it.
 * <p>
 * Each surface also says whether its hot air is under the sky (some sky light reaches it): lava in a cave isn't, so
 * the haze isn't drawn for it while the camera is out in the open, where the ground hides it.
 */
public final class HotColumns {

    /**
     * How far above the band to look for the top of lava the band starts in; past it, taken as open
     */
    static final int MAX_CLIMB = 64;
    /**
     * The highest block of a column
     */
    static final int WORLD_TOP = 255;
    // No falling block with an open side
    private static final int NONE = Integer.MIN_VALUE;

    /**
     * The blocks of the world, by position
     */
    public interface IBlocks {

        /**
         * How hot the block is, 0 to 1: 0 for anything not hot
         */
        float heat(int x, int y, int z);

        boolean isLiquid(int x, int y, int z);

        /**
         * Whether the air passes through: not a liquid (lava over lava isn't its surface), nor a full opaque block
         */
        boolean isOpen(int x, int y, int z);

        /**
         * Whether it is hot liquid falling (lava of level 8 and up)
         */
        boolean isFalling(int x, int y, int z);

        /**
         * Where the top of a hot block is, within it
         */
        float top(int x, int y, int z);

        /**
         * Where to read next from {@code y} down: below a stretch known to hold nothing (an empty section), else
         * {@code y}
         */
        default int skipEmpty(int x, int y, int z) {
            return y;
        }

        /**
         * Whether the sky's light reaches the block (any sky light at all): in the open, or not far in from it
         */
        default boolean underSky(int x, int y, int z) {
            return true;
        }
    }

    private HotColumns() {
    }

    /**
     * Finds the column's hot surface as {@link IHeatSource#hotSurface} says
     */
    public static boolean find(IBlocks blocks, int x, int z, int top, int bottom, float[] into) {
        final int from = Math.min(top, WORLD_TOP), to = Math.max(bottom, 0);
        if (from < to)
            return false;

        boolean openAbove;
        if (from >= WORLD_TOP) {
            openAbove = true;
        } else if (isHotLiquid(blocks, x, from + 1, z)) {
            // The band starts in hot liquid: lava falling through it from above, or a lake over the camera. Its top is
            // found; open to the air, the column counts, its surface held just over the band. Covered, it may still
            // count as a fall, below
            int topY = from + 1;
            while (topY < WORLD_TOP && topY < from + MAX_CLIMB && isHotLiquid(blocks, x, topY + 1, z))
                topY++;
            if (topY >= WORLD_TOP || topY >= from + MAX_CLIMB || blocks.isOpen(x, topY + 1, z)) {
                final boolean sky = topY >= WORLD_TOP || topY >= from + MAX_CLIMB || blocks.underSky(x, topY + 1, z);
                report(blocks, x, z, from + 1, blocks.heat(x, topY, z), from + 1F, to, sky, into);
                return true;
            }
            openAbove = false;
        } else {
            openAbove = blocks.isOpen(x, from + 1, z);
        }

        int y = from;
        while (y >= to) {
            final int next = blocks.skipEmpty(x, y, z);
            if (next != y) {
                openAbove = true;
                y = next;
                continue;
            }
            final float heat = blocks.heat(x, y, z);
            if (heat > 0F) {
                if (openAbove) {
                    report(blocks, x, z, y, heat, y + blocks.top(x, y, z), to, y + 1 > WORLD_TOP
                            || blocks.underSky(x, y + 1, z), into);
                    return true;
                }
                if (blocks.isLiquid(x, y, z) && y - 1 >= to && blocks.isFalling(x, y - 1, z)) {
                    // Covered, with a fall under it: it counts where the fall is open to the air somewhere
                    final int foot = footOf(blocks, x, z, y, to);
                    final int exposed = lowestExposed(blocks, x, z, y - 1, foot);
                    if (exposed != NONE) {
                        into[0] = isHotLiquid(blocks, x, y + 1, z) ? y + 1F : y + blocks.top(x, y, z);
                        into[1] = heat;
                        into[2] = exposed;
                        into[3] = skyBeside(blocks, x, z, exposed) ? 1F : 0F;
                        return true;
                    }
                    // A closed shaft: on below its foot, without reading it again
                    openAbove = false;
                    y = foot - 1;
                    continue;
                }
            }
            openAbove = blocks.isOpen(x, y, z);
            y--;
        }
        return false;
    }

    /**
     * Puts a surface found in {@code into}: its height, its heat, the bottom of its hot air, the lowest falling block
     * with an open side under it (from {@code y}, the block at the surface or the band's top), else the surface, and
     * whether that air is under the sky: over the surface ({@code sky}) or beside the fall's foot
     */
    private static void report(IBlocks blocks, int x, int z, int y, float heat, float surface, int to, boolean sky,
            float[] into) {
        into[0] = surface;
        into[1] = heat;
        final int exposed = lowestExposed(blocks, x, z, y - 1, footOf(blocks, x, z, y, to));
        into[2] = exposed != NONE ? exposed : surface;
        into[3] = sky || exposed != NONE && skyBeside(blocks, x, z, exposed) ? 1F : 0F;
    }

    /**
     * Whether any open block beside a fall's block is under the sky
     */
    private static boolean skyBeside(IBlocks blocks, int x, int z, int y) {
        return blocks.isOpen(x + 1, y, z) && blocks.underSky(x + 1, y, z)
                || blocks.isOpen(x - 1, y, z) && blocks.underSky(x - 1, y, z)
                || blocks.isOpen(x, y, z + 1) && blocks.underSky(x, y, z + 1)
                || blocks.isOpen(x, y, z - 1) && blocks.underSky(x, y, z - 1);
    }

    /**
     * The lowest of the falling blocks under {@code y}, within the band; {@code y} itself if none
     */
    private static int footOf(IBlocks blocks, int x, int z, int y, int to) {
        int foot = y;
        while (foot - 1 >= to && blocks.isFalling(x, foot - 1, z))
            foot--;
        return foot;
    }

    /**
     * The lowest block from {@code foot} up to {@code from} with an open side, or {@link #NONE}: looked for from the
     * bottom, where a fall in the open answers at once
     */
    private static int lowestExposed(IBlocks blocks, int x, int z, int from, int foot) {
        for (int y = foot; y <= from; y++)
            if (blocks.isOpen(x + 1, y, z) || blocks.isOpen(x - 1, y, z) || blocks.isOpen(x, y, z + 1)
                    || blocks.isOpen(x, y, z - 1))
                return y;
        return NONE;
    }

    private static boolean isHotLiquid(IBlocks blocks, int x, int y, int z) {
        return blocks.isLiquid(x, y, z) && blocks.heat(x, y, z) > 0F;
    }
}
