// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/debris/DebrisKind.java @ 9c8a959433

package org.orecruncher.dsurround.effects.debris;

/**
 * The kinds of debris the wind picks up, by how they move: light petals are off at the first strong gust and stay up,
 * leaf litter a little later, grass blades mostly skitter along the ground, and twigs of dead bushes roll and tumble,
 * rarely leaving it. Strengths are the wind's, as a share of a full storm's steady wind ({@code SceneWind.strength}):
 * a breeze is about 0.12 and its strongest gusts 0.26, a windstorm 0.6 to 1.2 and more in a gust. Nothing of the game
 * in it.
 *
 * @param start      the strength at which pieces start to leave their plants; none are picked up below it
 * @param full       the strength at which they are picked up at the full rate
 * @param flight     the strength that holds one up in the air: below it, it sinks
 * @param carry      the share of the wind's speed it is carried at in the air
 * @param catchRate  the share of the gap to that speed it closes each tick
 * @param fall       how fast it sinks in still air, in blocks a tick
 * @param loft       the most it rises above where it started, in blocks
 * @param groundCarry the share of the wind's speed it slides or rolls along the ground at
 * @param hop        how fast a hop off the ground starts upward, in blocks a tick
 * @param hopChance  the chance a tick of a hop, with the wind at {@code full}
 * @param wetLift    the share of the rate pieces are picked up at when soaked: wet petals still go, wet grass hardly
 * @param size       how big it is, half its width in blocks (a particle's quad size)
 */
public enum DebrisKind {
    PETALS(0.20F, 0.80F, 0.25F, 0.90F, 0.15F, 0.03F, 8F, 0.50F, 0.12F, 0.20F, 0.60F, 0.06F),
    LITTER(0.30F, 0.90F, 0.40F, 0.80F, 0.10F, 0.04F, 6F, 0.45F, 0.14F, 0.15F, 0.50F, 0.08F),
    BLADES(0.35F, 1.00F, 0.70F, 0.70F, 0.08F, 0.06F, 3F, 0.40F, 0.16F, 0.12F, 0.15F, 0.07F),
    TWIGS(0.50F, 1.20F, 1.10F, 0.50F, 0.05F, 0.10F, 1.5F, 0.35F, 0.20F, 0.10F, 0.10F, 0.10F);

    // Worked out once the kinds are made: static fields of an enum come after its constants
    private static final float LOWEST_START = findLowestStart();

    private final float start;
    private final float full;
    private final float flight;
    private final float carry;
    private final float catchRate;
    private final float fall;
    private final float loft;
    private final float groundCarry;
    private final float hop;
    private final float hopChance;
    private final float wetLift;
    private final float size;

    DebrisKind(float start, float full, float flight, float carry, float catchRate, float fall, float loft,
               float groundCarry, float hop, float hopChance, float wetLift, float size) {
        this.start = start;
        this.full = full;
        this.flight = flight;
        this.carry = carry;
        this.catchRate = catchRate;
        this.fall = fall;
        this.loft = loft;
        this.groundCarry = groundCarry;
        this.hop = hop;
        this.hopChance = hopChance;
        this.wetLift = wetLift;
        this.size = size;
    }

    /**
     * The lowest strength any kind is picked up at: below it, there is nothing to look for
     */
    public static float lowestStart() {
        return LOWEST_START;
    }

    private static float findLowestStart() {
        float lowest = Float.MAX_VALUE;
        for (DebrisKind kind : values())
            lowest = Math.min(lowest, kind.start);
        return lowest;
    }

    /**
     * The share of the full rate pieces are picked up at in a wind of this strength: none below {@link #start}, all
     * from {@link #full}, easing in between
     */
    public float liftShare(float strength) {
        float t = (strength - this.start) / (this.full - this.start);
        if (!(t > 0F))
            return 0F;
        if (t >= 1F)
            return 1F;
        return t * t * (3F - 2F * t);
    }

    /**
     * As {@link #liftShare(float)}, on ground this wet (0 dry, 1 soaked)
     */
    public float liftShare(float strength, float wetness) {
        // Unknown wetness is dry
        float wet = wetness > 0F ? Math.min(1F, wetness) : 0F;
        return this.liftShare(strength) * (1F + (this.wetLift - 1F) * wet);
    }

    public float start() {
        return this.start;
    }

    public float full() {
        return this.full;
    }

    public float flight() {
        return this.flight;
    }

    public float carry() {
        return this.carry;
    }

    public float catchRate() {
        return this.catchRate;
    }

    public float fall() {
        return this.fall;
    }

    public float loft() {
        return this.loft;
    }

    public float groundCarry() {
        return this.groundCarry;
    }

    public float hop() {
        return this.hop;
    }

    public float hopChance() {
        return this.hopChance;
    }

    public float wetLift() {
        return this.wetLift;
    }

    public float size() {
        return this.size;
    }
}
