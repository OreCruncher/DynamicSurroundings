// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/particles/FireflyFlash.java @ bc471c30c7

package org.orecruncher.dsurround.effects.particles;

import org.orecruncher.dsurround.lib.mc.RandomSource;

import javax.annotation.Nonnull;

/**
 * When a firefly flashes, from the 26.x line. Like real fireflies, it is dark most of the time and gives short
 * flashes, each rising quickly and fading away more slowly, in a rhythm that depends on its kind:
 * <ul>
 *     <li>{@link Pattern#SINGLE}: one flash, fading over about a second, every five or six seconds, like the common
 *     eastern firefly (Photinus pyralis)</li>
 *     <li>{@link Pattern#DOUBLE}: two quick pulses close together, every three or four seconds</li>
 *     <li>{@link Pattern#QUICK}: short, slightly irregular flashes every second and a half or so</li>
 * </ul>
 * A firefly lives for a few flashes, and until its last has faded. Times are in ticks.
 */
public final class FireflyFlash {

    // Ticks the body takes to fade in as the firefly appears, and out at the end of its life
    static final int BODY_FADE_TICKS = 20;

    /**
     * A kind of flashing: pulses in each flash, ticks between the pulses of a flash, ticks for a pulse to reach full
     * brightness, how quickly a pulse fades (ticks to fall to about a third), the shortest and longest time from one
     * flash to the next, the fewest and most flashes in a firefly's life, how far each flash may come early or late (so
     * the rhythm isn't exact), and how common the kind is, relative to the others.
     */
    public enum Pattern {
        SINGLE(1, 0, 3, 8F, 100, 120, 2, 3, 4, 5),
        DOUBLE(2, 10, 2, 4F, 60, 80, 2, 3, 3, 3),
        QUICK(1, 0, 1, 3.5F, 25, 40, 3, 6, 6, 2);

        public final int pulses;
        public final int pulseGap;
        public final int rise;
        public final float decay;
        public final int minPeriod;
        public final int maxPeriod;
        public final int minFlashes;
        public final int maxFlashes;
        public final int jitter;
        public final int weight;

        Pattern(final int pulses, final int pulseGap, final int rise, final float decay, final int minPeriod,
                final int maxPeriod, final int minFlashes, final int maxFlashes, final int jitter, final int weight) {
            this.pulses = pulses;
            this.pulseGap = pulseGap;
            this.rise = rise;
            this.decay = decay;
            this.minPeriod = minPeriod;
            this.maxPeriod = maxPeriod;
            this.minFlashes = minFlashes;
            this.maxFlashes = maxFlashes;
            this.jitter = jitter;
            this.weight = weight;
        }

        static Pattern pick(@Nonnull final RandomSource random) {
            int total = 0;
            for (var p : values())
                total += p.weight;
            int roll = random.nextInt(total);
            for (var p : values()) {
                roll -= p.weight;
                if (roll < 0)
                    return p;
            }
            return SINGLE;
        }
    }

    // The first flash comes soon after a firefly appears, so it is seen
    private static final int MIN_FIRST = 5;
    private static final int MAX_FIRST = 25;
    // How long after its last pulse begins a firefly lasts: long enough for the pulse to fade to almost nothing
    private static final float FADE_OUT_DECAYS = 5F;
    // The "J" stroke: a firefly dips just before it flashes, then rises while lit. It looks this far ahead to dip.
    private static final float ANTICIPATION = 6F;

    private final Pattern pattern;
    private final float[] pulseStarts;
    private final int lifetime;

    public FireflyFlash(@Nonnull final RandomSource random) {
        this(Pattern.pick(random), random);
    }

    public FireflyFlash(@Nonnull final Pattern pattern, @Nonnull final RandomSource random) {
        this.pattern = pattern;

        var flashes = pattern.minFlashes + random.nextInt(pattern.maxFlashes - pattern.minFlashes + 1);
        this.pulseStarts = new float[flashes * pattern.pulses];
        float flashStart = MIN_FIRST + random.nextInt(MAX_FIRST - MIN_FIRST + 1);
        int i = 0;
        for (int f = 0; f < flashes; f++) {
            for (int p = 0; p < pattern.pulses; p++)
                this.pulseStarts[i++] = flashStart + p * pattern.pulseGap;
            var period = pattern.minPeriod + random.nextInt(pattern.maxPeriod - pattern.minPeriod + 1);
            var jitter = pattern.jitter > 0 ? random.nextInt(pattern.jitter * 2 + 1) - pattern.jitter : 0;
            flashStart += period + jitter;
        }

        var last = this.pulseStarts[this.pulseStarts.length - 1];
        this.lifetime = (int) Math.ceil(last + pattern.rise + pattern.decay * FADE_OUT_DECAYS);
    }

    @Nonnull
    public Pattern pattern() {
        return this.pattern;
    }

    /**
     * How long the firefly lives, in ticks.
     */
    public int lifetime() {
        return this.lifetime;
    }

    /**
     * When each pulse begins, in ticks from the firefly appearing.
     */
    @Nonnull
    public float[] pulseStarts() {
        return this.pulseStarts.clone();
    }

    /**
     * How brightly the firefly is lit, 0 (dark) to 1.
     *
     * @param age ticks since it appeared, including the part of a tick for smooth drawing
     */
    public float brightness(float age) {
        // Only the two latest pulses begun can be the brightest: any before them has faded further than the one after
        // it, which is past its rise (pulses are further apart than a rise)
        int last = -1;
        while (last + 1 < this.pulseStarts.length && this.pulseStarts[last + 1] <= age)
            last++;
        if (last < 0)
            return 0F;
        final float brightness = pulse(age - this.pulseStarts[last]);
        return last == 0 ? brightness : Math.max(brightness, pulse(age - this.pulseStarts[last - 1]));
    }

    /**
     * How much of its body is seen, lit or not, 0 to 1: it is seen between flashes, as the game's fireflies are,
     * fading in over its first {@link #BODY_FADE_TICKS} and out over its last (at most a quarter of its life each).
     *
     * @param age ticks since it appeared, including the part of a tick for smooth drawing
     */
    public float bodyAlpha(float age) {
        var fade = Math.max(1F, Math.min(BODY_FADE_TICKS, this.lifetime / 4F));
        return Math.max(0F, Math.min(1F, Math.min(age, this.lifetime - age) / fade));
    }

    /**
     * How much it climbs (positive) or sinks: a dip just before each flash, then a rise while it is lit.
     */
    public float climb(float age) {
        return 1.2F * brightness(age) - 0.4F * brightness(age + ANTICIPATION);
    }

    private float pulse(float dt) {
        var rise = this.pattern.rise;
        if (dt < rise) {
            var t = dt / rise;
            return t * t * (3F - 2F * t);
        }
        return (float) Math.exp(-(dt - rise) / this.pattern.decay);
    }
}
