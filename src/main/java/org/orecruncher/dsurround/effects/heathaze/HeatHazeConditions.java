// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.effects.heathaze;

import org.orecruncher.dsurround.lib.mc.Mth;

/**
 * How much of a hot biome's heat haze there is for the conditions, 0 to 1, as a share of what the biomes give it
 * ({@code heatHaze} in the biome configs): the air over sun-baked ground wavers with the sun high and the sky clear.
 * None with the sun low or down, less as the clouds close in, gone in rain, and none where the player is shut away from
 * the sky (underground, deep inside), whose sky light it goes by: by a window the haze outside still shows. Where a
 * seasons mod gives hot land a wet season (Serene Seasons' tropical biomes) and it rains there, less between the rains:
 * the ground is damp and the air humid.
 */
public final class HeatHazeConditions {

    /**
     * The sun's height above the horizon, in degrees, from which the ground has warmed enough to haze, and from which
     * it hazes fully: the morning builds it up, the afternoon keeps it, the evening takes it away as it came
     */
    static final float SUN_FROM = 15F;
    static final float SUN_FULL = 50F;
    /**
     * The dynamic clouds' coverage (0 to 1) at which they start to thin it, and at which they have thinned it the most,
     * to {@link #OVERCAST}: broken cloud lets the sun through between
     */
    static final float CLOUDS_FROM = 0.3F;
    static final float CLOUDS_FULL = 0.9F;
    static final float OVERCAST = 0.25F;
    /**
     * The sky light where the player's eyes are from which it shows, and at which all of it does: 15 out under the sky,
     * a few less by a window or under a roof's edge, nothing deep underground
     */
    static final float SKY_FROM = 6F;
    static final float SKY_FULL = 13F;
    /**
     * What is left of a biome's haze in the middle of its wet season, between the rains
     */
    static final float WET_SEASON = 0.6F;

    private HeatHazeConditions() {
    }

    /**
     * How much of the haze the sun gives
     *
     * @param elevation the sun's height above the horizon, in degrees
     */
    public static float sun(float elevation) {
        return smooth((elevation - SUN_FROM) / (SUN_FULL - SUN_FROM));
    }

    /**
     * How much of the haze is left in rain (or with the sky gray for it, where it doesn't rain)
     *
     * @param rainLevel the storm's strength, 0 to 1
     */
    public static float rain(float rainLevel) {
        return 1F - smooth(rainLevel);
    }

    /**
     * How much of the haze is left under the dynamic clouds
     *
     * @param coverage how much of the sky they cover, 0 to 1; 0 where they aren't drawn (vanilla's say nothing)
     */
    public static float clouds(float coverage) {
        return Mth.lerp(smooth((coverage - CLOUDS_FROM) / (CLOUDS_FULL - CLOUDS_FROM)), 1F, OVERCAST);
    }

    /**
     * How much of the haze shows from where the player is
     *
     * @param skyLight the sky light at the player's eyes, 0 to 15
     */
    public static float sky(float skyLight) {
        return smooth((skyLight - SKY_FROM) / (SKY_FULL - SKY_FROM));
    }

    /**
     * How much of a biome's haze its season leaves
     *
     * @param wetSeason how far into its wet season the biome is, 0 to 1 ({@code ISeasonInfo.getWetSeason}); 0 where it
     *                  doesn't rain (a desert's wet season brings it no rain)
     */
    public static float season(float wetSeason) {
        return Mth.lerp(Mth.clamp(wetSeason, 0F, 1F), 1F, WET_SEASON);
    }

    /**
     * How strong the biomes' haze is, all told
     *
     * @param biomes   the biomes' heat haze around the player, 0 to 1
     * @param elevation the sun's height, as {@link #sun} takes it
     */
    public static float strength(float biomes, float elevation, float rainLevel, float coverage, float skyLight) {
        return Mth.clamp(biomes, 0F, 1F) * sun(elevation) * rain(rainLevel) * clouds(coverage) * sky(skyLight);
    }

    private static float smooth(float t) {
        t = Mth.clamp(t, 0F, 1F);
        return t * t * (3F - 2F * t);
    }
}
