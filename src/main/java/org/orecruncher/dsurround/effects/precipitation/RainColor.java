// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/precipitation/RainColor.java @ 4924dfd187

package org.orecruncher.dsurround.effects.precipitation;

import org.orecruncher.dsurround.lib.mc.Mth;

/**
 * The color particle rain is drawn in, falling and running down windows: from a nearly colorless pale gray to a
 * deep, clear blue, as the player sets its tint. Lit by the lightmap as it is drawn, so it darkens at night and in
 * shade. A class, as the 26.x line's record can't be here.
 */
public final class RainColor {

    /**
     * The tint rain has unless the player changes it: a pale blue-gray, the color it has always been drawn in
     */
    public static final int DEFAULT_TINT = 15;
    // The color at the default tint, which rain had before it could be tinted, and at full tint. The color at no tint
    // follows from them: the default tint lies that share of the way from it to full.
    static final RainColor LONG_STANDING = new RainColor(0.72F, 0.78F, 0.88F);
    static final RainColor BLUE = new RainColor(0.20F, 0.42F, 1.0F);
    static final RainColor NEUTRAL = beforeTint(LONG_STANDING, BLUE, DEFAULT_TINT / 100F);
    public static final RainColor USUAL = ofTint(DEFAULT_TINT);

    public final float red;
    public final float green;
    public final float blue;

    public RainColor(final float red, final float green, final float blue) {
        this.red = red;
        this.green = green;
        this.blue = blue;
    }

    /**
     * The rain's color for a tint
     *
     * @param percent how blue, 0 for nearly colorless to 100 for a deep blue; clamped
     */
    public static RainColor ofTint(final int percent) {
        final float t = Mth.clamp(percent / 100F, 0F, 1F);
        return new RainColor(Mth.lerp(t, NEUTRAL.red, BLUE.red), Mth.lerp(t, NEUTRAL.green, BLUE.green),
                Mth.lerp(t, NEUTRAL.blue, BLUE.blue));
    }

    /**
     * The color at no tint, such that a share of the way from it to {@code full} is {@code at}
     */
    private static RainColor beforeTint(final RainColor at, final RainColor full, final float share) {
        return new RainColor((at.red - share * full.red) / (1F - share), (at.green - share * full.green) / (1F - share),
                (at.blue - share * full.blue) / (1F - share));
    }

    @Override
    public boolean equals(final Object o) {
        if (!(o instanceof RainColor))
            return false;
        final RainColor other = (RainColor) o;
        return Float.compare(this.red, other.red) == 0 && Float.compare(this.green, other.green) == 0
                && Float.compare(this.blue, other.blue) == 0;
    }

    @Override
    public int hashCode() {
        return (Float.hashCode(this.red) * 31 + Float.hashCode(this.green)) * 31 + Float.hashCode(this.blue);
    }

    @Override
    public String toString() {
        return "RainColor[red=" + this.red + ", green=" + this.green + ", blue=" + this.blue + "]";
    }
}
