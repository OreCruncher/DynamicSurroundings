// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/aurora/RealisticAurora.java @ c2276834bf
// 26.x not taken: c2276834bf the near arcs are the realistic aurora's, which the cinematic one doesn't draw
// 26.x not taken: 5ac36f5ed1 the color character is the realistic aurora's (above)

package org.orecruncher.dsurround.effects.aurora;

import org.orecruncher.dsurround.lib.random.IRandomizer;
import org.orecruncher.dsurround.lib.random.Mixers;
import org.orecruncher.dsurround.lib.random.Randomizer;

import javax.annotation.Nonnull;

/**
 * How active a night's aurora is through the night: the part of the 26.x line's realistic aurora the cinematic one
 * takes its liveliness from ({@code RealisticAurora.at}). A quiet night stays calm; the others break up partway
 * through, brightening, moving faster and showing more distinct rays, then fade back. Drawn from the night's seed, so
 * everyone in a world sees the same night.
 */
public final class AuroraNight {

    /**
     * How active a night is: how much brighter it is at the height of its breakup (1 is twice as bright), and how much
     * faster it moves (1 is twice as fast)
     */
    public enum Activity {
        QUIET(0F, 0F), MODERATE(0.8F, 1.5F), ACTIVE(2.0F, 3F), STORM(2.0F, 5F);

        final float surgeGain;
        final float speedBoost;

        Activity(final float surgeGain, final float speedBoost) {
            this.surgeGain = surgeGain;
            this.speedBoost = speedBoost;
        }

        boolean breaksUp() {
            return this != QUIET;
        }
    }

    /**
     * How the night is at a moment: how far into its breakup (0 to 1), how bright, how fast and how distinct its rays
     */
    public static final class Moment {
        public final float surge;
        public final float gain;
        public final float speed;
        public final float rayContrast;

        Moment(final float surge, final float gain, final float speed, final float rayContrast) {
            this.surge = surge;
            this.gain = gain;
            this.speed = speed;
            this.rayContrast = rayContrast;
        }
    }

    // The breakup takes this share of the night to reach its height; afterwards the surge dies away over about this
    static final float BREAKUP_LENGTH = 0.03F;
    static final float RECOVERY_DECAY = 0.08F;
    private static final long ACTIVITY_SALT = 0x61637469L;
    private static final long TIMELINE_SALT = 0x74696D65L;

    public final Activity activity;
    // When the breakup begins, and how long its height lasts, as shares of the night
    final float onset;
    final float peakLength;

    private AuroraNight(@Nonnull final Activity activity, final float onset, final float peakLength) {
        this.activity = activity;
        this.onset = onset;
        this.peakLength = peakLength;
    }

    /**
     * The night for the given seed: a storm {@code stormChance} percent of the time, and otherwise quiet or moderate as
     * often as each other, and active half as often
     */
    @Nonnull
    public static AuroraNight of(final long seed, final int stormChance) {
        final IRandomizer random = Randomizer.create(Mixers.splitMix64(seed ^ ACTIVITY_SALT));
        final Activity activity;
        if (random.nextInt(100) < stormChance) {
            activity = Activity.STORM;
        } else {
        int roll = random.nextInt(100);
            activity = roll < 40 ? Activity.QUIET : roll < 80 ? Activity.MODERATE : Activity.ACTIVE;
        }
        final IRandomizer timeline = Randomizer.create(Mixers.splitMix64(seed ^ TIMELINE_SALT));
        final float onset = 0.3F + timeline.nextFloat() * 0.3F;
        final float peakLength = 0.1F + timeline.nextFloat() * 0.1F;
        return new AuroraNight(activity, onset, peakLength);
    }

    /**
     * When its height ends, as a share of the night
     */
    float peakEnd() {
        return this.onset + BREAKUP_LENGTH + this.peakLength;
    }

    /**
     * How the night is at a point in it
     *
     * @param progress how far through the night, 0 (dusk) to 1 (dawn)
     */
    @Nonnull
    public Moment at(float progress) {
        final float p = Math.max(0F, Math.min(1F, progress));
        final boolean breaks = this.activity.breaksUp();
        // Gathering strength until the breakup (all night, if there is none)
        float grown = breaks ? Math.min(p / this.onset, 1F) : p;
        float surge;
        // How far it has faded since its height, 0 to 1
        float recovered = 0F;
        if (!breaks || p < this.onset) {
            surge = 0F;
        } else if (p < this.onset + BREAKUP_LENGTH) {
            float t = (p - this.onset) / BREAKUP_LENGTH;
            surge = t * t * (3F - 2F * t);
        } else if (p < peakEnd()) {
            surge = 1F;
        } else {
            surge = (float) Math.exp(-(p - peakEnd()) / RECOVERY_DECAY);
            recovered = 1F - surge;
        }
        final float gain = (0.7F + 0.3F * grown) * (1F + this.activity.surgeGain * surge) * (1F - 0.4F * recovered);
        final float speed = 1F + this.activity.speedBoost * surge;
        final float rayContrast = (0.6F + 0.4F * surge) + (0.35F - (0.6F + 0.4F * surge)) * recovered;
        return new Moment(surge, gain, speed, rayContrast);
    }

    /**
     * How far through the night a world time is: 0 at dusk (12500), 1 at dawn (23500)
     */
    public static float progressOf(final long worldTime) {
        final long t = Math.floorMod(worldTime, 24000L);
        return Math.max(0F, Math.min(1F, (t - 12500L) / 11000F));
    }
}
