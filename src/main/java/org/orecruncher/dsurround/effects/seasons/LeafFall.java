// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/seasons/LeafFall.java @ 0656894b4f

package org.orecruncher.dsurround.effects.seasons;

import org.orecruncher.dsurround.lib.seasons.SeasonCalendar;

/**
 * How often leaves fall from a leaf block, against the game's own chance: many more while the trees thin in autumn
 * (on {@link LeafThinning}'s calendar), few from bare ones, and far more in a strong wind, most of all in an autumn
 * windstorm. Nothing of the game in it.
 */
public final class LeafFall {

    /**
     * How much more often than the game's leaves fall at the height of the fall, over the change from all there to bare
     */
    static final float SHEDDING_PEAK = 4F;
    /**
     * How often leaves fall from bare trees, against the game's
     */
    static final float BARE_RATE = 0.2F;
    /**
     * How much more often they fall in a full storm's wind: the rate grows with the square of the wind's strength, so a
     * breeze changes little
     */
    static final float WIND_GAIN = 9F;
    // The strongest wind counted, as a share of a full storm's: a thunderstorm's gust adds nothing past it
    static final float MAX_WIND = 1.3F;
    /**
     * The highest chance a block's sample drops a leaf: leaves last 15 seconds, and a forest in a gale would
     * otherwise be thick with them. A late autumn gale reaches it (a forest in one, 2026-12-09: twice the leaves in
     * the air of a breeze, and 0.24 ms a tick for all its particles)
     */
    static final float MAX_CHANCE = 0.3F;

    private LeafFall() {
    }

    /**
     * How much more often than the game's leaves fall at a place in the year
     *
     * @param position where in the year, in sub-seasons from the start of early spring
     * @param shift    how much later this patch turns, in sub-seasons (negative: earlier)
     */
    public static float season(double position, float shift) {
        double q = position - shift;
        q -= Math.floor(q / SeasonCalendar.SUB_SEASONS) * SeasonCalendar.SUB_SEASONS;
        if (q < LeafThinning.FALL_START)
            return 1F;
        if (q < LeafThinning.BARE) {
            float t = (float) ((q - LeafThinning.FALL_START) / (LeafThinning.BARE - LeafThinning.FALL_START));
            return lerp(1F, BARE_RATE, smooth(t)) + SHEDDING_PEAK * (float) Math.sin(Math.PI * t);
        }
        if (q < LeafThinning.BUD)
            return BARE_RATE;
        return lerp(BARE_RATE, 1F, smooth((float) ((q - LeafThinning.BUD) / (LeafThinning.LEAFED - LeafThinning.BUD))));
    }

    /**
     * How much more often leaves fall in a wind
     *
     * @param strength the wind's, as a share of a full storm's (SceneWind.strength)
     */
    public static float wind(float strength) {
        float s = Math.max(0F, Math.min(MAX_WIND, strength));
        return 1F + WIND_GAIN * s * s;
    }

    /**
     * The chance a sample drops a leaf, from the game's and how much more often they fall
     */
    public static float chance(float vanilla, float factor) {
        float chance = vanilla * factor;
        // A block whose own chance is already over the cap (cherry's 10%) keeps it
        return chance <= vanilla ? chance : Math.min(chance, Math.max(vanilla, MAX_CHANCE));
    }

    /**
     * The most {@link #chance} can give for a block whose game's chance is {@code vanilla}, whatever the season and
     * wind: a roll at or past it needs neither worked out
     */
    public static float ceiling(float vanilla) {
        return Math.max(vanilla, MAX_CHANCE);
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static float smooth(float t) {
        float c = Math.max(0F, Math.min(1F, t));
        return c * c * (3F - 2F * c);
    }
}
