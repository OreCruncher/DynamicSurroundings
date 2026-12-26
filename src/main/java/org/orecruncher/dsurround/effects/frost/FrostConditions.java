// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/frost/FrostConditions.java @ 4fc4036bf3

package org.orecruncher.dsurround.effects.frost;

import net.minecraft.util.EnumFacing;
import org.orecruncher.dsurround.lib.mc.Mth;

import javax.annotation.Nonnull;

/**
 * How much frost a window has, 0 to 1. Ported from the 26.x line. Frost follows the cold: none at a temperature of
 * {@link #NO_FROST_TEMPERATURE} and above, as much as the cold allows at {@link #FULL_FROST_TEMPERATURE} and below (a
 * snowy plain). It is thickest just before sunrise and thinnest in the afternoon; in the bitter cold it lasts all day,
 * in a cool biome only the night. The sun melts it where it shines on the glass: in Minecraft the sun crosses the sky
 * from east to west, so windows facing east clear in the morning and those facing west in the evening, while north and
 * south windows keep theirs; glass under a roof (eaves, a porch) is in the shade, and the sun doesn't melt it. Glass
 * under cover, out of the open sky, frosts less. The bitter cold holds on: there the sun melts a third as much, and
 * cover takes less off. What is shown eases toward that over minutes, as frost creeps in and melts away.
 */
public final class FrostConditions {

    // The temperatures, as the game's (a snowy plain is 0, a plain 0.8), between which frost comes on
    static final float NO_FROST_TEMPERATURE = 0.3F;
    static final float FULL_FROST_TEMPERATURE = 0.0F;
    // The share of the night's frost that is left in the afternoon, at its warmest, in the bitter cold
    static final float AFTERNOON_SHARE = 0.6F;
    // From this coldness some of the night's frost lasts through the day, the share growing up to AFTERNOON_SHARE at
    // BITTER_COLD (a cold taiga, or high in the mountains)
    static final float DAY_COLDNESS = 0.5F;
    static final float BITTER_COLD = 1.6F;
    // The coldest time of day, as the game's celestial angle (0 is noon, 0.75 sunrise): just before sunrise
    static final float COLDEST = 0.72F;
    // How much the sun shining straight onto the glass takes off, in clear weather
    static final float SUN_MELT = 0.9F;
    // In the bitter cold, the sun melts this share as much as at DAY_COLDNESS
    static final float BITTER_SUN_SHARE = 1F / 3F;
    // Glass with no sky light in front of it frosts this share as much as glass in the open, rising to
    // BITTER_SHELTERED_SHARE in the bitter cold
    static final float SHELTERED_SHARE = 0.5F;
    static final float BITTER_SHELTERED_SHARE = 0.8F;
    // How fast what is shown moves toward what it should be, per tick: frost creeps in over a couple of minutes, and
    // melts in about one
    static final float GROW_PER_TICK = 1F / 2400F;
    static final float MELT_PER_TICK = 1F / 1200F;

    private FrostConditions() {
    }

    /**
     * How cold it is for frost, 0 to 1 and beyond: 0 at {@link #NO_FROST_TEMPERATURE} and above, 1 at
     * {@link #FULL_FROST_TEMPERATURE}, more for colder
     */
    public static float coldness(float temperature) {
        return Math.max(0F, (NO_FROST_TEMPERATURE - temperature) / (NO_FROST_TEMPERATURE - FULL_FROST_TEMPERATURE));
    }

    /**
     * How much the time of day favors frost, 0 to 1: 1 just before sunrise, 0 in the afternoon
     *
     * @param timeOfDay the game's celestial angle, 0 to 1, with 0 at noon
     */
    static float night(float timeOfDay) {
        return 0.5F + 0.5F * Mth.cos(Mth.TWO_PI * (timeOfDay - COLDEST));
    }

    /**
     * The sun's direction, as a unit vector's x and y: it rises in the east (positive x), is overhead at noon, and sets
     * in the west; under the horizon at night. There is no z: it never leans north or south.
     *
     * @param timeOfDay the game's celestial angle, 0 to 1, with 0 at noon
     */
    static float sunX(float timeOfDay) {
        return -Mth.sin(Mth.TWO_PI * timeOfDay);
    }

    static float sunY(float timeOfDay) {
        return Mth.cos(Mth.TWO_PI * timeOfDay);
    }

    /**
     * How much the sun shines onto a window's side, 0 to 1: straight onto it is 1; on a side looking north or south, or
     * at night, none
     *
     * @param face the side of the glass, which way it looks
     */
    static float sunOn(@Nonnull final EnumFacing face, final float timeOfDay) {
        if (sunY(timeOfDay) <= 0F)
            return 0F;
        return Math.max(0F, sunX(timeOfDay) * face.getFrontOffsetX());
    }

    /**
     * How much frost a side of a window should have, 0 to 1
     *
     * @param timeOfDay the game's celestial angle, 0 to 1, with 0 at noon
     * @param clearSky  how clear the sky is, 0 to 1
     */
    public static float target(@Nonnull final FrostFace face, final float timeOfDay, final float clearSky) {
        return target(face.temperature, face.side, face.skyShare, face.roofed, timeOfDay, clearSky);
    }

    /**
     * How much frost a window with nothing over the space in front of it should have, 0 to 1
     */
    static float target(final float temperature, @Nonnull final EnumFacing face, final float skyShare,
            final float timeOfDay, final float clearSky) {
        return target(temperature, face, skyShare, false, timeOfDay, clearSky);
    }

    /**
     * How bitter the cold is, 0 to 1: 0 up to {@link #DAY_COLDNESS}, 1 from {@link #BITTER_COLD}
     */
    static float bitterness(final float coldness) {
        return Mth.clamp((coldness - DAY_COLDNESS) / (BITTER_COLD - DAY_COLDNESS), 0F, 1F);
    }

    /**
     * How much frost a window should have, 0 to 1
     *
     * @param temperature the temperature in front of it
     * @param face        the side of the glass, which way it looks
     * @param skyShare    the sky light in front of it, 0 to 1: glass under cover frosts less, and the sun doesn't reach
     *                    it
     * @param roofed      whether a roof is over the space in front of it, which shades it from the sun
     * @param timeOfDay   the game's celestial angle, 0 to 1, with 0 at noon
     * @param clearSky    how clear the sky is, 0 to 1: the sun melts less through cloud
     */
    static float target(final float temperature, @Nonnull final EnumFacing face, final float skyShare,
            final boolean roofed, final float timeOfDay, final float clearSky) {
        float coldness = coldness(temperature);
        if (coldness <= 0F)
            return 0F;
        // The colder, the more of the night's frost lasts through the day, the less the sun melts and the less cover
        // takes off
        final float bitter = bitterness(coldness);
        float time = Mth.lerp(night(timeOfDay), bitter * AFTERNOON_SHARE, 1F);
        final float sheltered = Mth.lerp(bitter, SHELTERED_SHARE, BITTER_SHELTERED_SHARE);
        float frost = Math.min(coldness, 1F) * time * Mth.lerp(skyShare, sheltered, 1F);
        if (!roofed) {
            final float melt = SUN_MELT * Mth.lerp(bitter, 1F, BITTER_SUN_SHARE);
            frost *= 1F - melt * sunOn(face, timeOfDay) * clearSky * skyShare;
        }
        return Mth.clamp(frost, 0F, 1F);
    }

    /**
     * What is shown a tick later: a step toward the target, smaller to grow than to melt
     */
    static float ease(float shown, float target) {
        if (shown < target)
            return Math.min(target, shown + GROW_PER_TICK);
        return Math.max(target, shown - MELT_PER_TICK);
    }
}
