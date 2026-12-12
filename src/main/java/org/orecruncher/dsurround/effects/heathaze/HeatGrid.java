// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.effects.heathaze;

import org.orecruncher.dsurround.lib.mc.Mth;

/**
 * How the {@link HeatField} is handed to the haze shader: a texel a column, red the heat, green the surface's height
 * and blue the bottom of the hot air (lower than the surface under a lavafall), above a base just below the lowest
 * bottom, in {@link #HEIGHT_RANGE} blocks (a quarter block a step), read smoothly between columns
 * ({@code shaders/heat_haze.frag}). The band the field looks through is 49 blocks with the held surface, so fits.
 */
public final class HeatGrid {

    /**
     * The heights a texel holds, from the base up: the band looked through, and room
     */
    public static final float HEIGHT_RANGE = 64F;
    /**
     * The base is this far below the lowest bottom, so the lowest isn't at the bottom of the range
     */
    static final int BASE_MARGIN = 1;
    /**
     * How high over a surface the hot air reaches, in blocks: the shader thins it to nothing there
     */
    public static final float LAYER = 5F;

    private HeatGrid() {
    }

    /**
     * The height the texels' heights are above
     */
    public static int baseY(HeatField field) {
        return Mth.floor(field.lowest()) - BASE_MARGIN;
    }

    /**
     * A cell as a texel, ARGB: red the heat, green the surface's height above the base, blue the bottom's, alpha 0
     */
    public static int texel(HeatField field, int i, int j, int baseY) {
        int heat = Math.round(Mth.clamp(field.heat(i, j), 0F, 1F) * 255F);
        if (!field.hasSurface(i, j))
            return heat << 16;
        return heat << 16 | encode(field.surface(i, j), baseY) << 8 | encode(field.bottom(i, j), baseY);
    }

    private static int encode(float height, int baseY) {
        return Math.round(Mth.clamp((height - baseY) / HEIGHT_RANGE, 0F, 1F) * 255F);
    }

    /**
     * The height a texel's green (the surface) stands for
     */
    public static float height(int texel, int baseY) {
        return baseY + ((texel >> 8) & 0xFF) / 255F * HEIGHT_RANGE;
    }

    /**
     * The height a texel's blue (the bottom of the hot air) stands for
     */
    public static float bottom(int texel, int baseY) {
        return baseY + (texel & 0xFF) / 255F * HEIGHT_RANGE;
    }
}
