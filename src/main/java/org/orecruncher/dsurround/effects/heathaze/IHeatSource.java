// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.effects.heathaze;

/**
 * Where the {@link HeatField} finds hot surfaces: the world in the game, a stand-in in the tests
 */
public interface IHeatSource {

    /**
     * Finds the topmost hot surface open to the air in a column, looking from {@code top} down to {@code bottom}
     * (both included): lava, magma, a hot fluid, with something the air passes through right above it. A surface
     * above {@code top} counts where the column is hot from there down into the band (lava falling through it), its
     * height held at {@code top + 1}.
     *
     * @param into where to put the surface's height (the top of what is hot, in blocks) at 0, how hot it is (0 to 1)
     *             at 1, and the bottom of the hot air at 2: the surface for a pool, for a lavafall its lowest block
     *             with an open side (the air beside the fall is hot down its height), when one is found. Hot liquid
     *             covered over counts where such a fall is under it ({@link HotColumns}); and at 3, 1 where that
     *             air is under the sky (any sky light reaches it), 0 where it isn't (a cave): left as it is, the
     *             field takes it as under the sky
     * @return whether one was found
     */
    boolean hotSurface(int x, int z, int top, int bottom, float[] into);
}
