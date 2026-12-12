// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/seasons/SeasonalColors.java @ 0656894b4f

package org.orecruncher.dsurround.effects.seasons;

/**
 * How simulated seasons color grass, leaves and leaf litter, apart from the game so it can be tested. Colors are RGB
 * (any alpha is dropped). A position in the year is in sub-seasons from the start of early spring, 0 up to 12 (see
 * SeasonCalendar).
 * <p>
 * Every change is scaled by a weight: how green the color the game worked out is ({@link #greenness}), times whether the
 * biome has seasons. A biome whose own leaves or grass are already autumnal, blue or gray keeps them all year.
 */
public final class SeasonalColors {

    // Leaves come out a fresh, light green in spring, fading into summer's
    static final int FRESH_LEAVES = 0x8CCB4E;
    static final float FRESH_AMOUNT = 0.3F;
    // What leaves still on the tree turn to after their autumn color: winter's dead brown
    static final int WINTER_LEAVES = 0x7A5C3A;
    static final float WINTER_AMOUNT = 0.7F;

    // Where in the year a leaf turns and browns, before its patch's own shift: turning from the start of early autumn
    // to past mid autumn's middle, browning from late autumn into early winter, and back to spring's fresh green over
    // late winter's second half
    static final float TURN_START = 6.0F;
    static final float TURN_END = 7.6F;
    static final float BROWN_START = 8.0F;
    static final float BROWN_END = 9.6F;
    static final float SPRING_START = 11.0F;
    static final float FRESH_FADE_START = 0.5F;
    static final float FRESH_FADE_END = 3.0F;

    // Leaf litter takes on some of its patch's autumn color while the leaves are turned, and lets it go as they brown
    static final float LITTER_AMOUNT = 0.45F;
    static final float LITTER_DARKEN = 0.8F;

    // Grass at each sub-season's middle, in SubSeason's order: the color it moves toward, and how far. Fresh in spring,
    // as it is in summer, yellowing and browning through autumn, dull straw in winter. Summer's colors are those either
    // side, so nothing odd shows as their share grows from nothing
    private static final int[] GRASS_COLORS = {
            0x7FC24A, 0x7FC24A, 0x7FC24A, // spring
            0x7FC24A, 0xA3A645, 0xA3A645, // summer
            0xA3A645, 0xA89A4E, 0x9C8B52, // autumn
            0x9A8F68, 0x978D6E, 0x9A8F68  // winter
    };
    private static final float[] GRASS_AMOUNTS = {
            0.25F, 0.30F, 0.15F,
            0.00F, 0.00F, 0.00F,
            0.15F, 0.35F, 0.55F,
            0.70F, 0.80F, 0.60F
    };

    private SeasonalColors() {
    }

    /**
     * How green a color is, 0 to 1: full from yellow-green to green-cyan (70 to 170 degrees of hue), none past orange
     * (40) or cyan (200), and less as it grays out (saturation below 0.25, none below 0.08)
     */
    public static float greenness(int rgb) {
        float r = ((rgb >> 16) & 0xFF) / 255F;
        float g = ((rgb >> 8) & 0xFF) / 255F;
        float b = (rgb & 0xFF) / 255F;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float chroma = max - min;
        if (max <= 0F || chroma <= 0F)
            return 0F;
        float saturation = chroma / max;
        float hue;
        if (max == r)
            hue = 60F * (((g - b) / chroma) % 6F);
        else if (max == g)
            hue = 60F * ((b - r) / chroma + 2F);
        else
            hue = 60F * ((r - g) / chroma + 4F);
        if (hue < 0F)
            hue += 360F;
        float hueWeight = hue < 70F ? smooth(40F, 70F, hue) : 1F - smooth(170F, 200F, hue);
        return hueWeight * smooth(0.08F, 0.25F, saturation);
    }

    /**
     * Grass at a position in the year
     *
     * @param weight whether the biome has seasons, 0 to 1
     */
    public static int grass(int base, double position, float weight) {
        float w = weight * greenness(base);
        if (w <= 0F)
            return base & 0xFFFFFF;
        double fromMiddle = position - 0.5D;
        int before = (int) Math.floor(fromMiddle);
        float share = (float) (fromMiddle - before);
        int i = Math.floorMod(before, 12);
        int j = Math.floorMod(before + 1, 12);
        int target = lerp(GRASS_COLORS[i], GRASS_COLORS[j], share);
        float amount = GRASS_AMOUNTS[i] + (GRASS_AMOUNTS[j] - GRASS_AMOUNTS[i]) * share;
        return lerp(base, target, amount * w);
    }

    /**
     * A leaf block at a position in the year
     *
     * @param autumn     the color its patch turns in autumn
     * @param shift      how much earlier (negative) or later its patch turns, in sub-seasons
     * @param brightness how much lighter or darker it turns than its patch, around 1
     * @param weight     whether the biome has seasons, 0 to 1
     */
    public static int leaves(int base, double position, int autumn, float shift, float brightness, float weight) {
        float w = weight * greenness(base);
        if (w <= 0F)
            return base & 0xFFFFFF;
        float q = (float) floorMod(position - shift, 12D);
        if (q < TURN_START)
            return lerp(base, FRESH_LEAVES, fresh(q) * w);

        float turn = smooth(TURN_START, TURN_END, q);
        float color = 1F + (brightness - 1F) * turn;
        int turned = scale(lerp(base, autumn, turn * w), color);
        int dead = lerp(turned, WINTER_LEAVES, WINTER_AMOUNT * smooth(BROWN_START, BROWN_END, q) * w);
        if (q <= SPRING_START)
            return dead;
        // Late winter into spring: from the dead brown to spring's fresh green, which early spring starts from
        return lerp(dead, lerp(base, FRESH_LEAVES, FRESH_AMOUNT * w), smooth(SPRING_START, 12F, q));
    }

    /**
     * Leaf litter at a position in the year: some of its patch's autumn color while the leaves above are turned
     *
     * @param weight whether the biome has seasons, 0 to 1 (litter is brown already, so how green it is doesn't count)
     */
    public static int litter(int base, double position, int autumn, float shift, float weight) {
        if (weight <= 0F)
            return base & 0xFFFFFF;
        float q = (float) floorMod(position - shift, 12D);
        float turned = smooth(TURN_START, TURN_END, q) * (1F - 0.6F * smooth(BROWN_START, BROWN_END, q));
        if (q > SPRING_START)
            turned *= 1F - smooth(SPRING_START, 12F, q);
        return lerp(base, scale(autumn, LITTER_DARKEN), LITTER_AMOUNT * turned * weight);
    }

    /**
     * How much of spring's fresh green leaves have, from early spring into summer
     */
    private static float fresh(float q) {
        return FRESH_AMOUNT * (1F - smooth(FRESH_FADE_START, FRESH_FADE_END, q));
    }

    static int lerp(int a, int b, float t) {
        if (t <= 0F)
            return a & 0xFFFFFF;
        if (t >= 1F)
            return b & 0xFFFFFF;
        int r = Math.round(((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * t);
        int g = Math.round(((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * t);
        int bl = Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
        return (r << 16) | (g << 8) | bl;
    }

    static int scale(int rgb, float factor) {
        int r = Math.min(255, Math.round(((rgb >> 16) & 0xFF) * factor));
        int g = Math.min(255, Math.round(((rgb >> 8) & 0xFF) * factor));
        int b = Math.min(255, Math.round((rgb & 0xFF) * factor));
        return (r << 16) | (g << 8) | b;
    }

    static float smooth(float edge0, float edge1, float x) {
        float t = Math.max(0F, Math.min(1F, (x - edge0) / (edge1 - edge0)));
        return t * t * (3F - 2F * t);
    }

    private static double floorMod(double x, double m) {
        double r = x % m;
        if (r < 0D)
            r += m;
        // A tiny negative comes back as m itself
        return r >= m ? 0D : r;
    }
}
