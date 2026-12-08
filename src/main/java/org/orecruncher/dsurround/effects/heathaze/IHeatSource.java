// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.effects.heathaze;

/**
 * Where the {@link HeatField} finds hot surfaces: the world in the game, a stand-in in the tests
 */
public interface IHeatSource {

    /**
     * Finds the topmost hot surface open to the air in a column, looking from {@code top} down to {@code bottom}
     * (both included): lava, magma, a hot fluid, with something the air passes through right above it
     *
     * @param into where to put the surface's height (the top of what is hot, in blocks) at 0 and how hot it is (0 to
     *             1) at 1, when one is found
     * @return whether one was found
     */
    boolean hotSurface(int x, int z, int top, int bottom, float[] into);
}
