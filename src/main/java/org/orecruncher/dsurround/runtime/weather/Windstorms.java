// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/runtime/weather/Windstorms.java @ 9c8a959433

package org.orecruncher.dsurround.runtime.weather;

import org.orecruncher.dsurround.lib.random.Mixers;

/**
 * Dry windstorms that blow through in autumn and early spring (in like a lion, out like a lamb): on some days, for a few hours, the wind rises to a storm's with
 * no rain, building and dying away at either end. When, how long and how strong come from the day alone, so every
 * player in a world has the same windstorm at the same time. A storm can start late one day and blow on past midnight.
 */
public final class Windstorms {

    // Keeps the windstorms' random numbers apart from other per-day ones
    private static final long SALT = 0x3C6EF372FE94F82BL;
    static final int TICKS_PER_DAY = 24000;
    /**
     * The share of days a windstorm blows on: autumn's, and spring's early, mid and late
     */
    static final float AUTUMN_CHANCE = 0.3F;
    static final float[] SPRING_CHANCE = {0.35F, 0.15F, 0.03F};
    // And with no seasons, of any day: the default simulated year's share is about 12%
    static final float NO_SEASONS_CHANCE = 0.08F;
    // How long one blows, in ticks (about 3 to 8 hours of the game's day)
    static final int MIN_TICKS = 4000;
    static final int TICKS_RANGE = 6000;
    // How strong, as a share of a full storm's wind
    static final float MIN_STRENGTH = 0.6F;
    static final float STRENGTH_RANGE = 0.6F;
    // The share of its length it takes to build at the start and to die away at the end
    static final float RAMP = 0.2F;

    private Windstorms() {
    }

    /**
     * The share of days a windstorm blows on in a season: autumn's all through, spring's mostly early and next to
     * none late; none in summer or winter. With no seasons, a small share of every day.
     *
     * @param hasSeasons whether a seasons mod, or simulated seasons, gives the season
     * @param part       0 early, 1 mid, 2 late
     */
    public static float chance(boolean hasSeasons, boolean spring, boolean autumn, int part) {
        if (!hasSeasons)
            return NO_SEASONS_CHANCE;
        if (autumn)
            return AUTUMN_CHANCE;
        if (spring)
            return SPRING_CHANCE[Math.max(0, Math.min(2, part))];
        return 0F;
    }

    /**
     * The windstorm's wind at a time, as a share of a full storm's: 0 when none is blowing
     *
     * @param clockTime the world's clock, in ticks
     * @param chance    the share of days one blows on now (see {@link #chance})
     */
    public static float strength(long clockTime, float chance) {
        return strength(clockTime, chance, chance);
    }

    /**
     * As {@link #strength(long, float)}, yesterday's windstorm, still blowing past the day's turn, judged by yesterday's
     * chance: by today's, one that began in late autumn ended the moment winter came (a chance of 0), and spring's
     * stopped as its chance fell
     *
     * @param chance          the share of days one blows on today
     * @param yesterdayChance the share of days one blew on yesterday
     */
    public static float strength(long clockTime, float chance, float yesterdayChance) {
        long day = Math.floorDiv(clockTime, TICKS_PER_DAY);
        float today = chance > 0F ? ofDay(day, clockTime, chance) : 0F;
        float yesterday = yesterdayChance > 0F ? ofDay(day - 1, clockTime, yesterdayChance) : 0F;
        return Math.max(today, yesterday);
    }

    /**
     * The day a clock time falls in, as the windstorms count days
     */
    public static long dayOf(long clockTime) {
        return Math.floorDiv(clockTime, TICKS_PER_DAY);
    }

    // The windstorm of one day at a time, which may be after that day has ended
    static float ofDay(long day, long clockTime, float chance) {
        long hash = Mixers.splitMix64(day ^ SALT);
        if (unit(hash, 0) >= chance)
            return 0F;
        double start = day * (double) TICKS_PER_DAY + unit(hash, 16) * TICKS_PER_DAY;
        double length = MIN_TICKS + unit(hash, 32) * TICKS_RANGE;
        float t = (float) ((clockTime - start) / length);
        if (t <= 0F || t >= 1F)
            return 0F;
        float strength = MIN_STRENGTH + unit(hash, 48) * STRENGTH_RANGE;
        float envelope = t < RAMP ? smooth(t / RAMP) : t > 1F - RAMP ? smooth((1F - t) / RAMP) : 1F;
        return strength * envelope;
    }

    private static float unit(long hash, int shift) {
        return ((hash >>> shift) & 0xFFFF) / 65536F;
    }

    private static float smooth(float t) {
        return t * t * (3F - 2F * t);
    }
}
