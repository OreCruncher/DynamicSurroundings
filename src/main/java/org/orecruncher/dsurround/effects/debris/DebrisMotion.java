// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/debris/DebrisMotion.java @ 9c8a959433

package org.orecruncher.dsurround.effects.debris;

import org.orecruncher.dsurround.lib.random.Mixers;

/**
 * How a piece of debris moves, a tick at a time, as the wind takes it, drops it and lets it lie. Nothing of the game in
 * it: the particle hands it the wind where it is and tells it what it ran into, and moves by the speed it gives.
 * <ul>
 *     <li>{@link State#AIRBORNE}: carried along at its kind's share of the wind, wandering a little to either side
 *     and bobbing. The wind holds it up as far as it is past its kind's {@link DebrisKind#flight}, less the higher it
 *     is over where it started; below that it sinks at its kind's {@link DebrisKind#fall}, still drifting, so a dying
 *     wind lets pieces down spread out along it. Blown against a wall, the wall takes the wind from it: it slides
 *     down the wall, and comes to rest at its foot.</li>
 *     <li>{@link State#GROUNDED}: slides and rolls with the wind, hopping now and then, while the wind is near what
 *     picks its kind up; a wind strong enough to hold it up takes it off again. Slowed to a stop, or held against a
 *     wall, it comes to rest.</li>
 *     <li>{@link State#RESTING}: lies flat where it stopped. A gust that would pick its kind up takes it on again,
 *     until it starts to fade, as snow flecks melt: whole for a while, then shrinking as it goes.</li>
 *     <li>{@link State#FLOATING}: lies flat on water, drifting with a little of the wind and the current, then fades.
 *     Washed ashore, it rests there.</li>
 * </ul>
 * It tumbles about an axis of its own while it moves, faster the faster it goes, and lies flat when it rests or
 * floats ({@link #flatness}). Everything random about it comes from its seed, so the same seed and the same winds
 * move it the same way. Speeds are in blocks a tick, as a particle's.
 */
public final class DebrisMotion {

    public enum State {
        AIRBORNE,
        GROUNDED,
        RESTING,
        FLOATING
    }

    // How far it wanders from the wind's way, along and across it, as a share of the speed it is carried at; and how
    // far it bobs, as a share of its kind's fall
    static final float WANDER = 0.2F;
    static final float BOB = 0.6F;
    // How much faster it takes up a new rise or fall than a new speed along; going up faster than that (a hop), it
    // slows at least as fast as gravity takes a particle (0.04 a tick, a tick), so a hop is a hop, not a float
    static final float VERTICAL_CATCH = 2F;
    static final float GRAVITY = 0.04F;
    // On the ground it is kept moving by a wind down to this share of what picks its kind up
    static final float GROUND_HOLD = 0.75F;
    static final float GROUND_CATCH = 0.2F;
    // How much of its speed it keeps a tick on the ground with the wind too light to push it, and how fast it is
    // pressed down to stay on the ground
    static final float GROUND_FRICTION = 0.6F;
    static final float GROUND_PRESS = 0.04F;
    // Slower than this for this many ticks, it has stopped
    static final float REST_SPEED = 0.004F;
    static final int REST_AFTER = 4;
    // Ticks held against a wall before it gives up and rests there
    static final int WALL_TICKS = 10;
    // How much faster than a hop it leaves the ground when the wind is strong enough to hold it up
    static final float TAKEOFF = 1.5F;
    // On water: the share of the wind it drifts at, how fast it takes that up, and the current's speed (foam's)
    static final float FLOAT_CARRY = 0.15F;
    static final float FLOAT_CATCH = 0.05F;
    static final float CURRENT_SPEED = 0.12F;
    // Ticks it lies before fading, floats before fading, and flies or slides at most before fading where it is
    static final int MIN_REST_TICKS = 60;
    static final int REST_TICKS_RANGE = 100;
    static final int MIN_FLOAT_TICKS = 200;
    static final int FLOAT_TICKS_RANGE = 200;
    static final int MAX_AIR_TICKS = 600;
    // Ticks a fade takes, lying or floating, and in the air
    static final int FADE_TICKS = 40;
    static final int AIR_FADE_TICKS = 20;
    // A fade keeps it whole for this share, then shrinks it to this size as it goes, as snow flecks melt
    static final float WHOLE_SHARE = 0.4F;
    static final float FADED_SIZE = 0.5F;
    // Its tumble in the air, in radians a tick, at rest and for each block a tick of speed; rolling along the ground
    // it turns by how far it goes over its size; on water it turns slowly
    static final float SPIN = 0.15F;
    static final float SPIN_PER_SPEED = 2F;
    static final float FLOAT_SPIN = 0.02F;
    // The share of the way to lying flat, or to tumbling, it eases each tick
    static final float FLATTEN = 0.25F;

    private static final long SALT_WANDER = 0x9E3779B97F4A7C15L;
    private static final long SALT_HOP = 0xBF58476D1CE4E5B9L;
    // Its own, apart from the hop's: one number for both, and in a wind that holds it up every hop the take-off
    // missed was missed too
    private static final long SALT_TAKEOFF = 0xD6E8FEB86659FD93L;

    private final DebrisKind kind;
    private final long seed;
    // Two waves for each of along, across and up, each a speed and a phase
    private final float[] waveSpeed = new float[6];
    private final float[] wavePhase = new float[6];
    private final int restTicks;
    private final int floatTicks;
    private final float spinDirection;
    private final float[] axis = new float[3];

    private State state;
    private int ticks;
    private int stateTicks;
    private float xd;
    private float yd;
    private float zd;
    private float spin;
    private float oSpin;
    private float flatness;
    private float oFlatness;
    private float currentX;
    private float currentZ;
    // Whether the wind pushed it along the ground this tick, for telling a wall from a lull
    private boolean pushed;
    private int stillTicks;
    private int wallTicks;
    // Blown against a wall last tick, in the air: the wall takes the wind that held it up
    private boolean walled;
    // Came to rest against a wall: the wall keeps the wind off it
    private boolean pinned;
    // When its fade started, in ticks, and how long it takes; none started
    private int fadeStart = -1;
    private int fadeLength;

    /**
     * @param state where it starts: in the air (lifted, or a falling leaf), on the ground or the water
     * @param seed  for everything random about it
     */
    public DebrisMotion(DebrisKind kind, State state, long seed, float xd, float yd, float zd) {
        this.kind = kind;
        this.seed = seed;
        this.state = state;
        this.xd = finite(xd);
        this.yd = finite(yd);
        this.zd = finite(zd);
        for (int i = 0; i < 6; i++) {
            // 0.04 to 0.16 radians a tick: a wave every 2 to 8 seconds
            this.waveSpeed[i] = 0.04F + 0.12F * this.unit(SALT_WANDER, 2 * i);
            this.wavePhase[i] = (float) (Math.PI * 2D) * this.unit(SALT_WANDER, 2 * i + 1);
        }
        this.restTicks = MIN_REST_TICKS + (int) (REST_TICKS_RANGE * this.unit(SALT_WANDER, 20));
        this.floatTicks = MIN_FLOAT_TICKS + (int) (FLOAT_TICKS_RANGE * this.unit(SALT_WANDER, 21));
        this.spinDirection = this.unit(SALT_WANDER, 22) < 0.5F ? -1F : 1F;
        float axisYaw = (float) (Math.PI * 2D) * this.unit(SALT_WANDER, 23);
        float axisPitch = (float) Math.PI * (this.unit(SALT_WANDER, 24) - 0.5F);
        DebrisTumble.axis(axisYaw, axisPitch, this.axis);
        this.spin = this.oSpin = (float) (Math.PI * 2D) * this.unit(SALT_WANDER, 25);
        this.flatness = this.oFlatness = state == State.RESTING || state == State.FLOATING ? 1F : 0F;
    }

    /**
     * Works out its speed for this tick, before it moves
     *
     * @param windX    the wind where it is, east, in blocks a tick
     * @param windZ    and south
     * @param strength the wind's strength where it is, as a share of a full storm's (see {@link DebrisKind})
     * @param exposure how far it is out in the wind, 0 to 1
     * @param height   how far above where it started it is, in blocks
     */
    public void step(float windX, float windZ, float strength, float exposure, float height) {
        this.oSpin = this.spin;
        this.oFlatness = this.flatness;
        this.ticks++;
        this.stateTicks++;
        float open = clamp01(finite(exposure));
        float wx = finite(windX) * open;
        float wz = finite(windZ) * open;
        float s = Math.max(0F, finite(strength)) * open;

        if (this.state == State.AIRBORNE)
            this.fly(wx, wz, s, finite(height));
        else if (this.state == State.GROUNDED)
            this.slide(wx, wz, s);
        else if (this.state == State.RESTING)
            this.lie(s);
        else
            this.drift(wx, wz);
        // Kept moving by a steady gale, it would never settle
        if (this.fadeStart < 0 && (this.state == State.AIRBORNE || this.state == State.GROUNDED) && this.ticks > MAX_AIR_TICKS)
            this.beginFade(AIR_FADE_TICKS);
    }

    private void fly(float wx, float wz, float s, float height) {
        float along = 1F + WANDER * this.wave(0);
        float across = WANDER * this.wave(1);
        float carry = this.kind.carry();
        // Along the wind, and across it: its way turned a quarter
        float tx = (wx * along - wz * across) * carry;
        float tz = (wz * along + wx * across) * carry;
        this.xd += (tx - this.xd) * this.kind.catchRate();
        this.zd += (tz - this.zd) * this.kind.catchRate();

        // Held up as far as the wind is past what holds its kind up, less the higher it is: it rises to where the two
        // meet, and sinks in a lull
        float support = this.walled ? 0F : Math.min(s / this.kind.flight(), 2F);
        float ceiling = clamp01(1F - Math.max(0F, height) / this.kind.loft());
        float rise = this.kind.fall() * (support * ceiling - 1F) + this.kind.fall() * BOB * this.wave(2) * Math.min(support, 1F);
        float catchUp = Math.min(1F, this.kind.catchRate() * VERTICAL_CATCH);
        if (this.yd > rise)
            this.yd = Math.max(rise, this.yd - Math.max((this.yd - rise) * catchUp, GRAVITY));
        else
            this.yd += (rise - this.yd) * catchUp;

        float moving = (float) Math.sqrt(this.xd * this.xd + this.zd * this.zd);
        this.spin += this.spinDirection * (SPIN + SPIN_PER_SPEED * moving);
        this.flatness -= this.flatness * FLATTEN;
    }

    private void slide(float wx, float wz, float s) {
        // A wind that holds it up takes it off, a gust at a time
        float lift = this.kind.liftShare(s);
        // Pressed against a wall, the wall keeps it down
        boolean free = this.wallTicks == 0;
        if (free && s >= this.kind.flight() && this.unit(SALT_TAKEOFF, this.ticks) < this.kind.hopChance() * 2F * Math.max(lift, 0.5F)) {
            this.takeOff(this.kind.hop() * TAKEOFF);
            return;
        }
        this.pushed = s >= this.kind.start() * GROUND_HOLD;
        if (this.pushed) {
            this.xd += (wx * this.kind.groundCarry() - this.xd) * GROUND_CATCH;
            this.zd += (wz * this.kind.groundCarry() - this.zd) * GROUND_CATCH;
            this.stillTicks = 0;
            // And hops now and then, more often the stronger the wind; the wind not holding it up, it comes back down
            if (free && this.unit(SALT_HOP, this.ticks) < this.kind.hopChance() * lift) {
                this.takeOff(this.kind.hop());
                return;
            }
        } else {
            this.xd *= GROUND_FRICTION;
            this.zd *= GROUND_FRICTION;
        }
        this.yd = -GROUND_PRESS;
        float moving = (float) Math.sqrt(this.xd * this.xd + this.zd * this.zd);
        // Rolling: it turns by how far it goes over its size
        this.spin += this.spinDirection * moving / this.kind.size();
        this.flatness -= this.flatness * FLATTEN;
        if (!this.pushed && moving < REST_SPEED && ++this.stillTicks >= REST_AFTER)
            this.rest();
    }

    private void lie(float s) {
        this.xd = this.yd = this.zd = 0F;
        this.flatness += (1F - this.flatness) * FLATTEN;
        if (this.fadeStart >= 0)
            return;
        // Picked up again by a gust, until it starts to fade; not the tick it came to rest
        if (!this.pinned && this.stateTicks > 1 && s >= this.kind.start()) {
            this.setState(State.GROUNDED);
            this.stillTicks = 0;
            this.yd = -GROUND_PRESS;
        } else if (this.stateTicks >= this.restTicks) {
            this.beginFade(FADE_TICKS);
        }
    }

    private void drift(float wx, float wz) {
        float tx = wx * FLOAT_CARRY + this.currentX * CURRENT_SPEED;
        float tz = wz * FLOAT_CARRY + this.currentZ * CURRENT_SPEED;
        this.xd += (tx - this.xd) * FLOAT_CATCH;
        this.zd += (tz - this.zd) * FLOAT_CATCH;
        this.yd = 0F;
        this.spin += this.spinDirection * FLOAT_SPIN;
        this.flatness += (1F - this.flatness) * FLATTEN;
        if (this.fadeStart < 0 && this.stateTicks >= this.floatTicks)
            this.beginFade(FADE_TICKS);
    }

    /**
     * What it ran into as it moved by this tick's speed
     *
     * @param onGround  its fall was stopped by the ground
     * @param blockedX  its way east or west was stopped
     * @param blockedZ  its way north or south was stopped
     */
    public void moved(boolean onGround, boolean blockedX, boolean blockedZ) {
        if (blockedX)
            this.xd = 0F;
        if (blockedZ)
            this.zd = 0F;
        if (this.state == State.AIRBORNE) {
            this.walled = blockedX || blockedZ;
            if (onGround && this.yd <= 0F) {
                boolean walled = this.walled;
                this.setState(State.GROUNDED);
                this.yd = 0F;
                this.stillTicks = 0;
                // Slid down a wall: still against it, not to take off again at its foot
                if (walled)
                    this.wallTicks = 1;
            }
        } else if (this.state == State.GROUNDED) {
            if (!onGround) {
                // Off an edge: it falls
                this.setState(State.AIRBORNE);
            } else if (this.pushed && (blockedX || blockedZ)) {
                if (++this.wallTicks >= WALL_TICKS) {
                    this.rest();
                    this.pinned = true;
                }
            } else {
                this.wallTicks = 0;
            }
        }
    }

    /**
     * It is on water this tick, which flows this way (0 for still water): it floats from now, if it wasn't
     *
     * @return whether it has just come down on the water
     */
    public boolean onWater(float flowX, float flowZ) {
        this.currentX = finite(flowX);
        this.currentZ = finite(flowZ);
        if (this.state == State.FLOATING)
            return false;
        this.setState(State.FLOATING);
        this.yd = 0F;
        return true;
    }

    /**
     * It was floating and the water is gone from under it: washed ashore, or over a drop
     *
     * @param falling nothing under it: it falls rather than resting
     */
    public void offWater(boolean falling) {
        if (this.state != State.FLOATING)
            return;
        if (falling)
            this.setState(State.AIRBORNE);
        else
            this.rest();
    }

    /**
     * Starts it fading now, if it hasn't: there are too many
     */
    public void fadeNow() {
        this.beginFade(FADE_TICKS);
    }

    private void takeOff(float speed) {
        this.setState(State.AIRBORNE);
        this.yd = speed;
    }

    private void rest() {
        this.setState(State.RESTING);
        this.xd = this.yd = this.zd = 0F;
    }

    private void setState(State state) {
        this.state = state;
        this.stateTicks = 0;
        this.wallTicks = 0;
        this.walled = false;
        this.pinned = false;
    }

    private void beginFade(int length) {
        if (this.fadeStart >= 0)
            return;
        this.fadeStart = this.ticks;
        this.fadeLength = length;
    }

    /**
     * Whether it has faded away
     */
    public boolean isDone() {
        return this.fadeStart >= 0 && this.ticks - this.fadeStart >= this.fadeLength;
    }

    /**
     * How far through its fade it is, 0 (none) to 1 (gone), between ticks
     */
    public float fade(float partialTick) {
        if (this.fadeStart < 0)
            return 0F;
        return clamp01((this.ticks - 1 + partialTick - this.fadeStart) / this.fadeLength);
    }

    /**
     * How opaque it is at a point in its fade, as a share of whole
     */
    public static float alpha(float fade) {
        return fade <= WHOLE_SHARE ? 1F : 1F - (fade - WHOLE_SHARE) / (1F - WHOLE_SHARE);
    }

    /**
     * How big it is at a point in its fade, as a share of whole
     */
    public static float size(float fade) {
        return fade <= WHOLE_SHARE ? 1F : 1F + (FADED_SIZE - 1F) * (fade - WHOLE_SHARE) / (1F - WHOLE_SHARE);
    }

    /**
     * How far it has turned about its axis, in radians, between ticks
     */
    public float spin(float partialTick) {
        return this.oSpin + (this.spin - this.oSpin) * partialTick;
    }

    /**
     * How flat it lies, 0 tumbling to 1 flat on what it rests or floats on, between ticks
     */
    public float flatness(float partialTick) {
        return this.oFlatness + (this.flatness - this.oFlatness) * partialTick;
    }

    /**
     * The axis it tumbles about as a unit vector, x, y, z, for {@link DebrisTumble#orientation(float[], float, float,
     * float[])}: not to be changed
     */
    public float[] axis() {
        return this.axis;
    }

    public DebrisKind kind() {
        return this.kind;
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

    // Two waves summed, -1 to 1: smooth, never quite repeating
    private float wave(int channel) {
        int a = channel * 2;
        int b = a + 1;
        return 0.6F * (float) Math.sin(this.ticks * this.waveSpeed[a] + this.wavePhase[a])
                + 0.4F * (float) Math.sin(this.ticks * this.waveSpeed[b] + this.wavePhase[b]);
    }

    // A number from 0 to 1 for the seed, a salt and an index
    private float unit(long salt, int index) {
        return (Mixers.splitMix64(this.seed ^ salt ^ ((long) index * 0x94D049BB133111EBL)) >>> 40) / (float) (1 << 24);
    }

    private static float clamp01(float value) {
        return value < 0F ? 0F : Math.min(value, 1F);
    }

    private static float finite(float value) {
        return Float.isFinite(value) ? value : 0F;
    }
}
