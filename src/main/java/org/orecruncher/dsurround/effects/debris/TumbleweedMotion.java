// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/debris/TumbleweedMotion.java @ 9c8a959433

package org.orecruncher.dsurround.effects.debris;

import org.orecruncher.dsurround.lib.random.Mixers;

/**
 * How a tumbleweed moves, a tick at a time: a dead bush broken off by a strong wind, rolling and bouncing along with
 * it. Nothing of the game in it, as {@link DebrisMotion}: the particle hands it the wind where it is and tells it what
 * it ran into, and moves by the speed it gives.
 * <ul>
 *     <li>{@link State#ROLLING}: rolls with the wind at a share of its speed, bumping up off the ground now and then,
 *     more often the faster it goes. Stopped by a ledge, it hops up it; still stopped once the hop is spent, it has
 *     met a wall.</li>
 *     <li>{@link State#AIRBORNE}: bounced or hopped up, or falling off a ledge: carried by the wind a little more
 *     freely than on the ground, falling as anything does, and bouncing again where it lands hard enough.</li>
 *     <li>{@link State#STOPPED}: the wind fell away below what keeps it rolling, and it slowed to a stop. A wind that
 *     would break one off takes it on again, until it starts to fade.</li>
 * </ul>
 * Against a wall, on water, or after a long roll it breaks apart ({@link #isBroken}): the particle hands that over,
 * and its twigs go on as debris. It turns as it rolls, about the axis across its way, by how far it goes over its
 * size ({@link #rotation}). Everything random about it comes from its seed. Speeds are in blocks a tick, as a
 * particle's; wind strengths as {@link DebrisKind}'s.
 */
public final class TumbleweedMotion {

    public enum State {
        ROLLING,
        AIRBORNE,
        STOPPED
    }

    // The strength at which one breaks off its bush, and at which as many do as ever will
    public static final float START = 0.35F;
    public static final float FULL = 0.90F;
    // It is kept rolling by a wind down to this share of what breaks one off
    static final float HOLD = 0.6F;
    // The share of the wind's speed it rolls at, and is carried at in the air; and the share of the gap to that speed
    // it closes a tick on the ground and in the air
    static final float CARRY = 0.75F;
    static final float AIR_CARRY = 0.85F;
    static final float GROUND_CATCH = 0.06F;
    static final float AIR_CATCH = 0.03F;
    // The share of its speed it keeps a tick rolling with the wind too light to push it
    static final float FRICTION = 0.92F;
    static final float GRAVITY = 0.04F;
    static final float AIR_DRAG = 0.98F;
    // The share of its fall it bounces back up with, landing faster than BOUNCE_MIN
    static final float RESTITUTION = 0.4F;
    static final float BOUNCE_MIN = 0.06F;
    // Bumps off the ground while rolling: the chance a tick at REFERENCE_SPEED, and how fast it goes up (from the
    // least, plus up to the range)
    static final float BUMP_CHANCE = 0.06F;
    static final float REFERENCE_SPEED = 0.1F;
    static final float BUMP = 0.1F;
    static final float BUMP_RANGE = 0.12F;
    // A hop up a ledge: how fast it goes up (a block and a little over), the ticks it has to get past it, and the
    // share of its speed along that a block takes from it
    static final float STEP_HOP = 0.36F;
    static final int STEP_TICKS = 12;
    static final float BLOCKED_KEEP = 0.5F;
    // Slower than this for this many ticks, it has stopped; it then lies this many ticks before fading
    static final float STOP_SPEED = 0.005F;
    static final int STOP_AFTER = 10;
    static final int MIN_STOPPED_TICKS = 100;
    static final int STOPPED_TICKS_RANGE = 100;
    // The longest it rolls before it breaks apart, from the least plus up to the range, in ticks
    static final int MIN_LIFE_TICKS = 900;
    static final int LIFE_TICKS_RANGE = 600;
    // Ticks a fade takes
    static final int FADE_TICKS = 30;
    // Its size: its radius, from the least plus up to the range, in blocks
    static final float MIN_RADIUS = 0.35F;
    static final float RADIUS_RANGE = 0.15F;

    private static final long SALT_SHAPE = 0xD6E8FEB86659FD93L;
    private static final long SALT_BUMP = 0xA0761D6478BD642FL;

    private final long seed;
    private final float radius;
    private final int stoppedTicks;
    private final int lifeTicks;
    // Its turn, x, y, z, w, now and a tick ago
    private final float[] turn = new float[4];
    private final float[] oTurn = new float[4];

    private State state;
    private int ticks;
    private int stateTicks;
    private float xd;
    private float yd;
    private float zd;
    private int stillTicks;
    private int stepTicks;
    private boolean broken;
    private int fadeStart = -1;

    /**
     * @param seed for everything random about it
     */
    public TumbleweedMotion(long seed, float xd, float yd, float zd) {
        this.seed = seed;
        this.state = State.AIRBORNE;
        this.xd = finite(xd);
        this.yd = finite(yd);
        this.zd = finite(zd);
        this.radius = MIN_RADIUS + RADIUS_RANGE * this.unit(SALT_SHAPE, 0);
        this.stoppedTicks = MIN_STOPPED_TICKS + (int) (STOPPED_TICKS_RANGE * this.unit(SALT_SHAPE, 1));
        this.lifeTicks = MIN_LIFE_TICKS + (int) (LIFE_TICKS_RANGE * this.unit(SALT_SHAPE, 2));
        // Any way round to start with: a turn about a random axis by a random angle
        float yaw = (float) (Math.PI * 2D) * this.unit(SALT_SHAPE, 3);
        float pitch = (float) Math.PI * (this.unit(SALT_SHAPE, 4) - 0.5F);
        float half = (float) Math.PI * this.unit(SALT_SHAPE, 5);
        float sin = (float) Math.sin(half);
        float cosPitch = (float) Math.cos(pitch);
        this.turn[0] = (float) Math.cos(yaw) * cosPitch * sin;
        this.turn[1] = (float) Math.sin(pitch) * sin;
        this.turn[2] = (float) Math.sin(yaw) * cosPitch * sin;
        this.turn[3] = (float) Math.cos(half);
        System.arraycopy(this.turn, 0, this.oTurn, 0, 4);
    }

    /**
     * The share of the most often one breaks off its bush in a wind of this strength, on ground this wet (0 dry, 1
     * soaked): none below {@link #START} or on soaked ground, all from {@link #FULL} on dry, easing in between
     */
    public static float breakShare(float strength, float wetness) {
        float t = (strength - START) / (FULL - START);
        if (!(t > 0F))
            return 0F;
        float share = t >= 1F ? 1F : t * t * (3F - 2F * t);
        float wet = wetness > 0F ? Math.min(1F, wetness) : 0F;
        return share * (1F - wet);
    }

    /**
     * Takes the wind where it is, for its next move
     *
     * @param windX    the wind's speed, east, in blocks a tick
     * @param strength the wind's strength, as a share of a full storm's
     * @param exposure how open to the wind it is, 0 to 1
     */
    public void step(float windX, float windZ, float strength, float exposure) {
        System.arraycopy(this.turn, 0, this.oTurn, 0, 4);
        this.ticks++;
        this.stateTicks++;
        if (this.stepTicks > 0)
            this.stepTicks--;
        if (this.broken || this.isDone())
            return;
        if (this.fadeStart < 0 && this.ticks >= this.lifeTicks && this.state != State.STOPPED) {
            this.broken = true;
            return;
        }

        float open = exposure > 0F ? Math.min(1F, exposure) : 0F;
        float wx = finite(windX) * open;
        float wz = finite(windZ) * open;
        float felt = finite(strength) * open;
        if (this.state == State.ROLLING)
            this.roll(wx, wz, felt);
        else if (this.state == State.AIRBORNE)
            this.fly(wx, wz);
        else
            this.lie(felt);
        this.turnBy(this.xd, this.zd);
    }

    private void roll(float wx, float wz, float strength) {
        if (strength >= START * HOLD) {
            this.xd += (wx * CARRY - this.xd) * GROUND_CATCH;
            this.zd += (wz * CARRY - this.zd) * GROUND_CATCH;
        } else {
            this.xd *= FRICTION;
            this.zd *= FRICTION;
        }
        // Kept pressed to the ground, so it is told when it leaves it
        this.yd = -GRAVITY;
        float speed = (float) Math.sqrt(this.xd * this.xd + this.zd * this.zd);
        if (speed < STOP_SPEED) {
            if (++this.stillTicks >= STOP_AFTER) {
                this.setState(State.STOPPED);
                this.xd = this.yd = this.zd = 0F;
            }
            return;
        }
        this.stillTicks = 0;
        if (this.unit(SALT_BUMP, 2 * this.ticks) < BUMP_CHANCE * speed / REFERENCE_SPEED) {
            this.yd = BUMP + BUMP_RANGE * this.unit(SALT_BUMP, 2 * this.ticks + 1);
            this.setState(State.AIRBORNE);
        }
    }

    private void fly(float wx, float wz) {
        this.xd += (wx * AIR_CARRY - this.xd) * AIR_CATCH;
        this.zd += (wz * AIR_CARRY - this.zd) * AIR_CATCH;
        this.yd = (this.yd - GRAVITY) * AIR_DRAG;
    }

    private void lie(float strength) {
        if (this.fadeStart < 0 && strength >= START) {
            this.setState(State.ROLLING);
            return;
        }
        if (this.fadeStart < 0 && this.stateTicks >= this.stoppedTicks)
            this.fadeNow();
    }

    /**
     * What its move ran into
     *
     * @param onGround whether its fall was stopped
     * @param blockedX whether its way east or west was
     */
    public void moved(boolean onGround, boolean blockedX, boolean blockedZ) {
        if (this.state == State.STOPPED || this.broken)
            return;
        if (blockedX || blockedZ) {
            // Still stopped once a hop up is spent and it is coming down: a wall
            if (this.stepTicks > 0 && this.yd <= 0F && !onGround) {
                this.broken = true;
                return;
            }
            if (blockedX)
                this.xd *= BLOCKED_KEEP;
            if (blockedZ)
                this.zd *= BLOCKED_KEEP;
            if (this.stepTicks == 0 && (onGround || this.state == State.ROLLING)) {
                this.setState(State.AIRBORNE);
                this.yd = STEP_HOP;
                this.stepTicks = STEP_TICKS;
                return;
            }
        }
        if (this.state == State.AIRBORNE && onGround) {
            float fall = -this.yd;
            if (fall > BOUNCE_MIN) {
                this.yd = fall * RESTITUTION;
            } else {
                this.setState(State.ROLLING);
                this.yd = -GRAVITY;
            }
        } else if (this.state == State.ROLLING && !onGround) {
            // Rolled off a ledge
            this.setState(State.AIRBORNE);
            this.yd = 0F;
        }
    }

    /**
     * It came down on water: it breaks apart there
     */
    public void onWater() {
        this.broken = true;
    }

    /**
     * Starts it fading now, if it hasn't: there are too many, or it was carried too far
     */
    public void fadeNow() {
        if (this.fadeStart < 0)
            this.fadeStart = this.ticks;
    }

    private void setState(State state) {
        this.state = state;
        this.stateTicks = 0;
        this.stillTicks = 0;
    }

    // Turns it by its move along the ground: about the axis across its way, by how far it went over its radius
    private void turnBy(float dx, float dz) {
        float distance = (float) Math.sqrt(dx * dx + dz * dz);
        if (!(distance > 1.0E-5F))
            return;
        float half = distance / this.radius * 0.5F;
        float sin = (float) Math.sin(half) / distance;
        // The axis: up crossed with its way, (dz, 0, -dx) over the distance
        float ax = dz * sin, az = -dx * sin, aw = (float) Math.cos(half);
        float x = this.turn[0], y = this.turn[1], z = this.turn[2], w = this.turn[3];
        // (ax, 0, az, aw) times the turn
        float nx = aw * x + ax * w - az * y;
        float ny = aw * y + az * x - ax * z;
        float nz = aw * z + az * w + ax * y;
        float nw = aw * w - ax * x - az * z;
        float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz + nw * nw);
        this.turn[0] = nx / length;
        this.turn[1] = ny / length;
        this.turn[2] = nz / length;
        this.turn[3] = nw / length;
    }

    /**
     * Its turn between ticks, into {@code out} as x, y, z, w: a quarter of a turn a tick at most, so blended straight
     */
    public void rotation(float partialTick, float[] out) {
        float sign = this.oTurn[0] * this.turn[0] + this.oTurn[1] * this.turn[1] + this.oTurn[2] * this.turn[2]
                + this.oTurn[3] * this.turn[3] < 0F ? -1F : 1F;
        float length = 0F;
        for (int i = 0; i < 4; i++) {
            out[i] = this.oTurn[i] + (sign * this.turn[i] - this.oTurn[i]) * partialTick;
            length += out[i] * out[i];
        }
        length = (float) Math.sqrt(length);
        for (int i = 0; i < 4; i++)
            out[i] /= length;
    }

    /**
     * Whether it has broken apart: against a wall, on water, or after a long roll. Its twigs are the particle's to hand
     * over; it is then gone.
     */
    public boolean isBroken() {
        return this.broken;
    }

    /**
     * Whether it has faded away
     */
    public boolean isDone() {
        return this.fadeStart >= 0 && this.ticks - this.fadeStart >= FADE_TICKS;
    }

    /**
     * How opaque it is, between ticks
     */
    public float alpha(float partialTick) {
        if (this.fadeStart < 0)
            return 1F;
        float fade = (this.ticks - 1 + partialTick - this.fadeStart) / FADE_TICKS;
        return fade <= 0F ? 1F : fade >= 1F ? 0F : 1F - fade;
    }

    public float radius() {
        return this.radius;
    }

    public State state() {
        return this.state;
    }

    public float xd() {
        return this.xd;
    }

    public float yd() {
        return this.yd;
    }

    public float zd() {
        return this.zd;
    }

    // A number from 0 to 1 for the seed, a salt and an index
    private float unit(long salt, int index) {
        return (Mixers.splitMix64(this.seed ^ salt ^ ((long) index * 0x94D049BB133111EBL)) >>> 40) / (float) (1 << 24);
    }

    private static float finite(float value) {
        return Float.isFinite(value) ? value : 0F;
    }
}
