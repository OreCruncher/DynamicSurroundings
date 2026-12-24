// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/particles/Tumbleweed.java @ c5c3773e2e
// 26.x not taken: f6aa0e04 its first version's queue and light ticks, replaced on 26.x since by the BoundedQueue and DebrisParticle's light kept here; the rest is newer Minecraft's names

package org.orecruncher.dsurround.effects.particles;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.world.World;
import org.orecruncher.dsurround.effects.debris.DebrisTumble;
import org.orecruncher.dsurround.effects.debris.TumbleweedMotion;
import org.orecruncher.dsurround.lib.Lifetime;
import org.orecruncher.dsurround.lib.collections.BoundedQueue;
import org.orecruncher.dsurround.runtime.weather.SceneWind;

import java.util.function.Consumer;

/**
 * A tumbleweed: a dead bush broken off by the wind, rolling and bouncing along with it. {@link TumbleweedMotion} says
 * how it moves; this hands it the wind, moves it through the world and tells it what it ran into, as
 * {@link WindDebris} does for a piece of debris.
 * <p>
 * Drawn as three crossed planes of the bush's texture, a ball turning as it rolls, each plane turned to show its
 * front to the camera.
 * <p>
 * Broken apart (against a wall, on water, after a long roll), it hands its place to the handler
 * ({@link #drainBreakups}), where its twigs are made, and is gone.
 */
public class Tumbleweed extends DebrisParticle {

    private static final float HALF_SQRT2 = (float) Math.sqrt(0.5D);
    // The planes after the first: a quarter turn about up, and about east
    private static final float[][] PLANES = {
            {0F, HALF_SQRT2, 0F, HALF_SQRT2},
            {HALF_SQRT2, 0F, 0F, HALF_SQRT2}
    };
    // Its box, as a share of its width: a bramble is mostly gaps, so it settles into the ground a little
    private static final float BOX = 0.8F;
    // Those broken apart waiting for the handler: past these many, more are dropped
    @Lifetime(value = Lifetime.Scope.BOUNDED, note = "at most 32; drained each tick by WindDebrisHandler, emptied as the world ends")
    private static final BoundedQueue<Breakup> BREAKUPS = new BoundedQueue<>(32);

    /**
     * Where one broke apart, for its twigs to be made by the handler
     */
    public static final class Breakup {
        public final double x, y, z;
        // The bush it was, for the twigs' look
        public final IBlockState bush;
        public final float xd, zd;
        // How open to the wind it was where it was made
        public final float exposure;

        Breakup(double x, double y, double z, IBlockState bush, float xd, float zd, float exposure) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.bush = bush;
            this.xd = xd;
            this.zd = zd;
            this.exposure = exposure;
        }
    }

    private final TumbleweedMotion motion;
    private final IBlockState bush;
    private final float[] turn = new float[4];
    private final float[] plane = new float[4];

    /**
     * @param look     the bush's whole texture
     * @param bush     the bush it was
     * @param seed     for everything random about how it moves
     * @param exposure how open to the wind it is where it starts (kept up by the handler after)
     */
    public Tumbleweed(World level, double x, double y, double z, DebrisLook look, IBlockState bush, long seed,
                      float xd, float yd, float zd, float exposure) {
        super(level, x, y, z, look, seed, exposure);
        this.motion = new TumbleweedMotion(seed, xd, yd, zd);
        this.bush = bush;
        float width = this.motion.radius() * 2F * BOX;
        this.setSize(width, width);
    }

    /**
     * Hands each place one broke apart, to make its twigs
     */
    public static void drainBreakups(Consumer<Breakup> breakup) {
        BREAKUPS.drain(breakup);
    }

    public static void clearQueue() {
        BREAKUPS.clear();
    }

    @Override
    protected void step() {
        if (this.isFadeRequested())
            this.motion.fadeNow();
        if (this.motion.isDone() || this.posY < -8D) {
            this.setExpired();
            return;
        }
        this.motion.step(SceneWind.x(this.posX, this.posZ), SceneWind.z(this.posX, this.posZ), SceneWind.strength(this.posX, this.posZ), this.exposure());
        if (!this.motion.isBroken() && this.motion.state() != TumbleweedMotion.State.STOPPED)
            this.moveThrough();
        if (this.motion.isBroken()) {
            BREAKUPS.offer(new Breakup(this.posX, this.posY + this.height * 0.5D, this.posZ, this.bush, this.motion.xd(), this.motion.zd(), this.exposure()));
            this.setExpired();
            return;
        }
        this.motionX = this.motion.xd();
        this.motionY = this.motion.yd();
        this.motionZ = this.motion.zd();
    }

    private void moveThrough() {
        double dx = this.motion.xd(), dy = this.motion.yd(), dz = this.motion.zd();
        AxisAlignedBB box = this.getBoundingBox();
        DebrisCollisions.collide(this.world, box, dx, dy, dz, this.probe, this.moved);
        double mx = this.moved[0], my = this.moved[1], mz = this.moved[2];
        if (mx != 0D || my != 0D || mz != 0D)
            this.moveBox(mx, my, mz);
        this.motion.moved(dy < 0D && my != dy, mx != dx, mz != dz);

        Material material = this.world.getBlockState(this.probe.setPos(this.posX, this.posY + this.height * 0.3D, this.posZ)).getMaterial();
        if (!material.isLiquid())
            return;
        if (material == Material.WATER)
            this.motion.onWater();
        else
            this.setExpired();
    }

    @Override
    protected void draw(BufferBuilder buffer, float x, float y, float z, float partialTicks) {
        float alpha = this.motion.alpha(partialTicks);
        float size = this.motion.radius();
        y += this.height * 0.5F;
        this.motion.rotation(partialTicks, this.turn);
        // Each plane turned over on its own, the ball's turn kept as it is
        System.arraycopy(this.turn, 0, this.plane, 0, 4);
        this.drawPlane(buffer, this.plane, x, y, z, size, alpha);
        for (float[] turnTo : PLANES) {
            multiply(this.turn, turnTo, this.plane);
            this.drawPlane(buffer, this.plane, x, y, z, size, alpha);
        }
    }

    // One plane, its front turned to the camera; x, y, z from the camera to it
    private void drawPlane(BufferBuilder buffer, float[] q, float x, float y, float z, float size, float alpha) {
        DebrisTumble.turnOverToFace(q, -x, -y, -z);
        this.quad(buffer, q, x, y, z, size, alpha);
    }

    // a times b, into out
    private static void multiply(float[] a, float[] b, float[] out) {
        float ax = a[0], ay = a[1], az = a[2], aw = a[3];
        float bx = b[0], by = b[1], bz = b[2], bw = b[3];
        out[0] = aw * bx + ax * bw + ay * bz - az * by;
        out[1] = aw * by - ax * bz + ay * bw + az * bx;
        out[2] = aw * bz + ax * by - ay * bx + az * bw;
        out[3] = aw * bw - ax * bx - ay * by - az * bz;
    }
}
