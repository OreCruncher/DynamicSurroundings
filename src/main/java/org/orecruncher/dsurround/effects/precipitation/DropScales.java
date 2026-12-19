// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/precipitation/DropScales.java @ 4924dfd187

package org.orecruncher.dsurround.effects.precipitation;

/**
 * How big rain and snow are drawn, as a multiple of their usual size: the player's settings. Only the drawing
 * changes; a drop's size as the weather knows it (how fast it falls, whether it splashes) stays the same. A class, as
 * the 26.x line's record can't be here.
 */
public final class DropScales {

    public static final DropScales USUAL = new DropScales(1F, 1F);

    public final float rain;
    public final float snow;

    public DropScales(final float rain, final float snow) {
        this.rain = rain;
        this.snow = snow;
    }

    @Override
    public boolean equals(final Object o) {
        if (!(o instanceof DropScales))
            return false;
        final DropScales other = (DropScales) o;
        return Float.compare(this.rain, other.rain) == 0 && Float.compare(this.snow, other.snow) == 0;
    }

    @Override
    public int hashCode() {
        return Float.hashCode(this.rain) * 31 + Float.hashCode(this.snow);
    }

    @Override
    public String toString() {
        return "DropScales[rain=" + this.rain + ", snow=" + this.snow + "]";
    }
}
