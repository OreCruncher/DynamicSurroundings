// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.client.sound;

import net.minecraft.client.audio.ISound;
import net.minecraft.util.SoundCategory;

import javax.annotation.Nonnull;

/**
 * Quieting the mod's sounds in thin air, as Galacticraft quiets the world's (#854). In its dimensions, without a
 * frequency module and out of breathable air, Galacticraft plays each sound again at its volume divided by the
 * dimension's reduction (20 with no atmosphere). It skips sounds with no position, and the mod's loops around the
 * player have none, so they played at full volume on the Moon. This turns those down by the same amount. Sounds with a
 * position are left to Galacticraft, or they would be quieted twice.
 * <p>
 * Only ever quieter: where Galacticraft's reduction is under 1 (a dense atmosphere), it makes sounds louder, which the
 * mod's loops don't follow. The gain eases over about half a second, so stepping out of an airlock fades the loops
 * rather than cutting them. The state is read wherever the game works out a sound's volume, so it is volatile.
 */
public final class ThinAir {

    // The quietest the gain goes (Galacticraft's own floor on the reduction, 0.01, allows 100 times louder: unused)
    static final float MIN_GAIN = 0.01F;
    // How far the gain moves a tick, in natural log: 1 to 1/20 in ten ticks
    static final float LOG_STEP = (float) (Math.log(20D) / 10D);

    private static volatile float gain = 1F;

    private ThinAir() {
    }

    /**
     * The gain for a Galacticraft reduction: 1 / reduction, never louder than 1
     */
    public static float target(final float reduction) {
        return Math.max(MIN_GAIN, Math.min(1F, 1F / Math.max(MIN_GAIN, reduction)));
    }

    /**
     * Moves the gain a tick toward the target, evenly in loudness
     */
    static float step(final float current, final float target) {
        final double distance = Math.log(target / current);
        // A little over a step snaps, or rounding leaves a last sliver of one
        if (Math.abs(distance) <= LOG_STEP * 1.001D)
            return target;
        return (float) (current * Math.exp(Math.copySign(LOG_STEP, distance)));
    }

    /**
     * Ticks the gain toward the target
     *
     * @return whether it changed
     */
    public static boolean tick(final float target) {
        final float current = gain;
        final float next = step(current, target);
        gain = next;
        return next != current;
    }

    public static void reset() {
        gain = 1F;
    }

    public static float gain() {
        return gain;
    }

    /**
     * Whether thin air quiets this sound: one of the mod's with no position (Galacticraft quiets the rest), but not
     * music, which Galacticraft leaves alone, nor a sound played from the settings screens
     */
    static boolean applies(@Nonnull final ISound sound) {
        return sound instanceof SoundInstance && !(sound instanceof ConfigSoundInstance)
                && sound.getAttenuationType() == ISound.AttenuationType.NONE
                && sound.getCategory() != SoundCategory.MUSIC;
    }

    /**
     * The scale thin air gives a sound: 1 for one it doesn't reach, or out of thin air
     */
    public static float scale(@Nonnull final ISound sound) {
        final float now = gain;
        return now >= 1F || !applies(sound) ? 1F : now;
    }
}
