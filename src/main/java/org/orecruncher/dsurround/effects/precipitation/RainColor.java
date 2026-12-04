// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/precipitation/RainColor.java @ 4924dfd187

package org.orecruncher.dsurround.effects.precipitation;

/**
 * The color particle rain is drawn in: a pale blue-grey, lit by the lightmap as it is drawn, so it darkens at night
 * and in shade. The 26.x line's default tint; that line lets the player change it.
 */
public final class RainColor {

    public static final RainColor USUAL = new RainColor(0.72F, 0.78F, 0.88F);

    public final float red;
    public final float green;
    public final float blue;

    public RainColor(final float red, final float green, final float blue) {
        this.red = red;
        this.green = green;
        this.blue = blue;
    }
}
