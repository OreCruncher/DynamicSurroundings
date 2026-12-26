// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/effects/debris/TumbleweedMotionTests.java @ 9c8a959433

package org.orecruncher.dsurround.effects.debris;

import org.junit.jupiter.api.Test;

import java.util.function.IntUnaryOperator;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for how a tumbleweed rolls, bounces, climbs a ledge, breaks against a wall and stops in a lull, moved over a
 * ground of whole blocks east to west (its height a block column at a time) as the particle would
 */
public class TumbleweedMotionTests {

    // A full storm's wind, east, as SceneWind gives it: 0.25 blocks a tick at strength 1
    private static final float GALE_SPEED = 0.25F;
    private static final float GALE = 1F;

    /**
     * Where it is over the ground, moving it a tick at a time and telling it what it ran into
     */
    private static final class Walk {
        final TumbleweedMotion motion;
        final IntUnaryOperator ground;
        double x;
        double y;
        int airTicks;

        Walk(long seed, IntUnaryOperator ground) {
            this.motion = new TumbleweedMotion(seed, 0F, 0.1F, 0F);
            this.ground = ground;
            this.y = ground.applyAsInt(0) + 0.5D;
        }

        void tick(float windX, float strength) {
            this.motion.step(windX, 0F, strength, 1F);
            if (this.motion.state() == TumbleweedMotion.State.STOPPED || this.motion.isBroken())
                return;
            double nx = this.x + this.motion.xd();
            double ny = this.y + this.motion.yd();
            // Blocked: the column it would move into is higher than its bottom, wherever that is after the move (not
            // under the floor it lands on)
            double bottom = Math.max(ny, this.ground.applyAsInt((int) Math.floor(this.x)));
            boolean blocked = this.ground.applyAsInt((int) Math.floor(nx)) > bottom + 1.0E-6D;
            if (blocked)
                nx = this.x;
            int floor = this.ground.applyAsInt((int) Math.floor(nx));
            boolean onGround = false;
            if (this.motion.yd() < 0F && ny <= floor) {
                ny = floor;
                onGround = true;
            }
            this.x = nx;
            this.y = ny;
            this.motion.moved(onGround, blocked, false);
            if (this.motion.state() == TumbleweedMotion.State.AIRBORNE)
                this.airTicks++;
        }
    }

    @Test
    void inAGaleItRollsDownwindAndBounces() {
        var walk = new Walk(1L, x -> 0);
        for (int i = 0; i < 400; i++)
            walk.tick(GALE_SPEED, GALE);
        assertFalse(walk.motion.isBroken());
        // Near its share of the wind: 400 ticks at up to 0.125 a tick, less the start
        assertTrue(walk.x > 25D, "went " + walk.x);
        assertTrue(walk.x < 400 * GALE_SPEED * TumbleweedMotion.AIR_CARRY, "went " + walk.x);
        // It spends some of its time bouncing, not all of it
        assertTrue(walk.airTicks > 20, "in the air " + walk.airTicks);
        assertTrue(walk.airTicks < 350, "in the air " + walk.airTicks);
    }

    @Test
    void itHopsUpALedgeAndGoesOn() {
        var walk = new Walk(2L, x -> x >= 20 ? 1 : 0);
        for (int i = 0; i < 400; i++)
            walk.tick(GALE_SPEED, GALE);
        assertFalse(walk.motion.isBroken());
        assertTrue(walk.x > 30D, "went " + walk.x);
        assertTrue(walk.y >= 1D, "at " + walk.y);
    }

    @Test
    void againstAWallItBreaksApart() {
        var walk = new Walk(3L, x -> x >= 10 ? 4 : 0);
        for (int i = 0; i < 600 && !walk.motion.isBroken(); i++)
            walk.tick(GALE_SPEED, GALE);
        assertTrue(walk.motion.isBroken());
        assertTrue(walk.x < 10D);
    }

    @Test
    void inALullItStopsThenFades() {
        var walk = new Walk(4L, x -> 0);
        for (int i = 0; i < 100; i++)
            walk.tick(GALE_SPEED, GALE);
        int ticks = 0;
        while (!walk.motion.isDone() && ticks < 1000) {
            walk.tick(0.01F, 0.05F);
            ticks++;
        }
        assertTrue(walk.motion.isDone(), "still going after " + ticks);
        assertFalse(walk.motion.isBroken());
        assertEquals(TumbleweedMotion.State.STOPPED, walk.motion.state());
        assertEquals(0F, walk.motion.alpha(1F));
    }

    @Test
    void stoppedItIsTakenOnAgainByAStrongWind() {
        var walk = new Walk(5L, x -> 0);
        for (int i = 0; i < 100; i++)
            walk.tick(GALE_SPEED, GALE);
        for (int i = 0; i < 60; i++)
            walk.tick(0F, 0F);
        assertEquals(TumbleweedMotion.State.STOPPED, walk.motion.state());
        double stoppedAt = walk.x;
        for (int i = 0; i < 100; i++)
            walk.tick(GALE_SPEED, GALE);
        assertTrue(walk.x > stoppedAt + 2D);
    }

    @Test
    void onWaterOrAfterALongRollItBreaksApart() {
        var motion = new TumbleweedMotion(6L, 0F, 0F, 0F);
        motion.onWater();
        assertTrue(motion.isBroken());

        var walk = new Walk(7L, x -> 0);
        int ticks = 0;
        while (!walk.motion.isBroken() && ticks < 3000) {
            walk.tick(GALE_SPEED, GALE);
            ticks++;
        }
        assertTrue(walk.motion.isBroken());
        assertTrue(ticks >= TumbleweedMotion.MIN_LIFE_TICKS);
        assertTrue(ticks <= TumbleweedMotion.MIN_LIFE_TICKS + TumbleweedMotion.LIFE_TICKS_RANGE + 1);
    }

    @Test
    void rollingEastItTurnsAboutTheAxisAcrossItsWay() {
        var motion = new TumbleweedMotion(8L, 0.1F, 0F, 0F);
        var before = new float[4];
        motion.rotation(1F, before);
        // On the ground with a steady push east
        motion.moved(true, false, false);
        motion.step(0F, 0F, 0F, 1F);
        var after = new float[4];
        motion.rotation(1F, after);
        // The turn made this tick, in the world's frame
        var made = Quaternions.mul(after, Quaternions.invert(before));
        float length = (float) Math.sqrt(made[0] * made[0] + made[1] * made[1] + made[2] * made[2]);
        float axisX = made[0] / length, axisY = made[1] / length, axisZ = made[2] / length;
        // Rolling east, its top goes east: a turn about -z, by how far it went over its radius
        assertEquals(0F, axisX, 1.0E-3F);
        assertEquals(0F, axisY, 1.0E-3F);
        assertEquals(-1F, Math.signum(axisZ * Math.signum(made[3])), 1.0E-3F);
        float angle = 2F * (float) Math.acos(Math.min(1F, Math.abs(made[3])));
        assertEquals(Math.abs(motion.xd()) / motion.radius(), angle, 1.0E-3F);
        assertEquals(1F, Quaternions.dot(after, after), 1.0E-4F);
    }

    @Test
    void theSameSeedAndWindsMoveItTheSameWay() {
        var a = new Walk(9L, x -> x >= 15 ? 1 : 0);
        var b = new Walk(9L, x -> x >= 15 ? 1 : 0);
        for (int i = 0; i < 300; i++) {
            float wind = GALE_SPEED * (0.5F + 0.5F * (float) Math.sin(i * 0.05D));
            a.tick(wind, wind / GALE_SPEED);
            b.tick(wind, wind / GALE_SPEED);
        }
        assertEquals(a.x, b.x);
        assertEquals(a.y, b.y);
        assertEquals(a.motion.state(), b.motion.state());
    }
}
