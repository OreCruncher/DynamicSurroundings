// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/sound/RecordDucking.java @ eb1c0a3480
// 26.x package: not followed (this line's sound classes are in client/sound)

package org.orecruncher.dsurround.client.sound;

import net.minecraft.client.audio.ISound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.lib.mc.Mth;

import javax.annotation.Nonnull;

/**
 * Lowering the mod's sounds while a jukebox plays a record nearby (issue #230). The record's own sound fades evenly to
 * nothing 64 blocks out, so the ducking follows it: whole within {@link #NEAR} blocks, easing to none at {@link #FAR},
 * and as far as the game's Records slider lets the record be heard. It eases in over a second and back out over three
 * once the record ends or the player walks away.
 * <p>
 * What ducks: Biomes and Animals (see {@link VolumeCategory}) and the mod's weather sounds (its rain, the game's heavier
 * rain its storm sounds blend in, its thunder), down to the configured volume; and music, which clashes most with a
 * record, further, to the square of it (30% leaves music at 9%). Footsteps, block sounds and other mods' sounds don't.
 * The state is read wherever the game works out a sound's volume, so it is kept in volatile fields.
 * <p>
 * Unlike 26.x's, a ducked sound's gain never reaches 0 ({@link #MIN_GAIN}): 1.12.2's sound manager stops a playing
 * sound whose volume is worked out again as 0, which would end the biome loops rather than quieten them.
 */
public final class RecordDucking {

    /**
     * Within this many blocks of a record, the ducking is whole
     */
    public static final double NEAR = 8D;
    /**
     * A record isn't heard past this many blocks (its sound's range: volume 4, fading evenly)
     */
    public static final double FAR = 64D;
    // How far the ducking moves a tick: in over a second, out over three
    static final float IN_STEP = 1F / 20F;
    static final float OUT_STEP = 1F / 60F;
    // The least gain a ducked sound gets (MusicFader's floor, for the same reason)
    static final float MIN_GAIN = 0.001F;

    private static final ResourceLocation VANILLA_RAIN = new ResourceLocation("minecraft", "weather.rain");
    private static final ResourceLocation VANILLA_RAIN_ABOVE = new ResourceLocation("minecraft", "weather.rain.above");

    // How ducked the sounds are now, 0 to 1
    private static volatile float amount;
    // The nearest record's distance, for diagnostics; negative for none
    private static volatile double recordDistance = -1D;

    private RecordDucking() {
    }

    /**
     * How ducked the sounds should be, 0 to 1, for a record this far away
     */
    public static float target(final double distance) {
        if (distance <= NEAR)
            return 1F;
        return (float) Mth.clamp((FAR - distance) / (FAR - NEAR), 0D, 1D);
    }

    /**
     * Moves the ducking a tick toward where it should be, quicker in than out
     *
     * @return the ducking now
     */
    static float step(final float current, final float target) {
        return target > current ? Math.min(target, current + IN_STEP) : Math.max(target, current - OUT_STEP);
    }

    /**
     * How ducked the sounds should be, 0 to 1, for a record this far away played at this loudness
     *
     * @param recordsVolume the game's Records slider, 0 to 1: a record turned down ducks less, one turned off not at all
     */
    public static float target(final double distance, final float recordsVolume) {
        return target(distance) * Mth.clamp(recordsVolume, 0F, 1F);
    }

    /**
     * Ticks the ducking toward a record this far away, or none (a negative distance)
     *
     * @param recordsVolume the game's Records slider, 0 to 1 (not Master: it turns the record and the ducked
     *                      sounds down alike)
     * @return whether the ducking changed
     */
    public static boolean tick(final double nearestRecord, final float recordsVolume) {
        recordDistance = nearestRecord;
        final float current = amount;
        final float next = step(current, nearestRecord < 0D ? 0F : target(nearestRecord, recordsVolume));
        amount = next;
        return next != current;
    }

    public static void reset() {
        amount = 0F;
        recordDistance = -1D;
    }

    /**
     * Sets the ducking, for tests
     */
    static void setAmount(final float value) {
        amount = value;
    }

    public static float amount() {
        return amount;
    }

    public static double recordDistance() {
        return recordDistance;
    }

    /**
     * The gain a ducked sound gets, with the ducking at {@code amount} and the configured volume under a record
     *
     * @param volume the configured volume under a record, 0 (silent) to 1 (no ducking)
     */
    static float gain(final float amount, final float volume) {
        return Math.max(MIN_GAIN, 1F - amount * (1F - volume));
    }

    /**
     * The scale the ducking gives a sound: 1 for one that doesn't duck or while no record plays
     *
     * @param stormSounds   whether the mod plays the rain (its storm sounds), so the game's rain sound is its
     * @param volumePercent the configured volume under a record, 0 to 100
     */
    public static float scale(@Nonnull final ISound sound, @Nonnull final SoundCategory category,
            final boolean stormSounds, final int volumePercent) {
        final float now = amount;
        if (now <= 0F)
            return 1F;
        final float volume = volumePercent / 100F;
        switch (category) {
        case MUSIC:
            return gain(now, volume * volume);
        case WEATHER:
            return isModWeather(sound.getSoundLocation(), stormSounds) ? gain(now, volume) : 1F;
        case RECORDS:
            return 1F;
        default:
            final VolumeCategory group = VolumeCategories.of(sound);
            return group == VolumeCategory.BIOMES || group == VolumeCategory.ANIMALS ? gain(now, volume) : 1F;
        }
    }

    /**
     * Whether a weather sound is the mod's: its own, or the game's rain sound while its storm sounds play it
     */
    static boolean isModWeather(@Nonnull final ResourceLocation id, final boolean stormSounds) {
        if (id.getResourceDomain().equals(ModInfo.MOD_ID))
            return true;
        return stormSounds && (id.equals(VANILLA_RAIN) || id.equals(VANILLA_RAIN_ABOVE));
    }
}
