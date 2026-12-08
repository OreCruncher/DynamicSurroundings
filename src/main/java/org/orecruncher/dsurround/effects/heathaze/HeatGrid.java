// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.effects.heathaze;

import org.orecruncher.dsurround.lib.mc.Mth;

/**
 * How the {@link HeatField} is handed to the haze shader: a texel a column, red the heat, green the surface's height
 * above a base just below the lowest surface, in {@link #HEIGHT_RANGE} blocks (a quarter block a step), read smoothly
 * between columns ({@code shaders/heat_haze.frag}).
 */
public final class HeatGrid {

    /**
     * The heights a texel holds, from the base up: the band looked through, and room
     */
    public static final float HEIGHT_RANGE = 64F;
    /**
     * The base is this far below the lowest surface, so the lowest isn't at the bottom of the range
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
     * A cell as a texel, ARGB: red the heat, green the height above the base, blue and alpha 0
     */
    public static int texel(HeatField field, int i, int j, int baseY) {
        int heat = Math.round(Mth.clamp(field.heat(i, j), 0F, 1F) * 255F);
        int height = field.hasSurface(i, j)
                ? Math.round(Mth.clamp((field.surface(i, j) - baseY) / HEIGHT_RANGE, 0F, 1F) * 255F) : 0;
        return heat << 16 | height << 8;
    }

    /**
     * The height a texel's green stands for
     */
    public static float height(int texel, int baseY) {
        return baseY + ((texel >> 8) & 0xFF) / 255F * HEIGHT_RANGE;
    }
}
