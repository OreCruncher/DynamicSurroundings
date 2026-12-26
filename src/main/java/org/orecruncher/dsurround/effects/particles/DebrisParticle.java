// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/particles/DebrisParticle.java @ 9c8a959433

package org.orecruncher.dsurround.effects.particles;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.orecruncher.dsurround.client.fx.particle.mote.ParticleQuad;
import org.orecruncher.dsurround.effects.QuadWriter;

/**
 * What the wind blown debris and tumbleweeds share: a look cut from a texture of the block atlas, light read every
 * few ticks, how open to the wind it is (kept up by the handler), a fade the handler can ask for, and its ticks timed
 * for the handler's row in the diagnostics. It moves itself ({@link DebrisCollisions}), so the game's physics are
 * off, and lives until its motion says it is done.
 * <p>
 * On 1.12.2's {@link Particle}, in the block atlas's layer (1), drawn a quad at a time with {@link ParticleQuad}, each
 * quad turned by a rotation as 26.x's particles are. Ticks are on the client thread here; the shape is the 26.x line's,
 * where they may not be.
 */
public abstract class DebrisParticle extends Particle {

    // How often it reads its light, in ticks
    private static final int LIGHT_TICKS = 4;
    // The ticks' time since the handler last took it
    private static long tickNanos;

    protected final BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
    protected final double[] moved = new double[3];
    private final float u0;
    private final float u1;
    private final float v0;
    private final float v1;
    private final int lightPhase;
    private int light;
    private boolean fadeRequested;
    private float exposure;

    /**
     * @param seed     spreads the light reads over the ticks
     * @param exposure how open to the wind it is where it starts
     */
    protected DebrisParticle(World level, double x, double y, double z, DebrisLook look, long seed, float exposure) {
        super(level, x, y, z);
        this.setParticleTexture(look.sprite());
        this.u0 = look.u0();
        this.u1 = look.u1();
        this.v0 = look.v0();
        this.v1 = look.v1();
        this.exposure = exposure;
        this.setRBGColorF(look.red(), look.green(), look.blue());
        this.canCollide = false;
        this.particleGravity = 0F;
        // Its life is its motion's
        this.particleMaxAge = Integer.MAX_VALUE;
        this.lightPhase = (int) Math.floorMod(seed, (long) LIGHT_TICKS);
        this.light = QuadWriter.packedLight(super.getBrightnessForRender(0F));
    }

    /**
     * The time the ticks took since last asked
     */
    public static long takeTickNanos() {
        long nanos = tickNanos;
        tickNanos = 0L;
        return nanos;
    }

    @Override
    public int getFXLayer() {
        return 1;
    }

    @Override
    public final void onUpdate() {
        long start = System.nanoTime();
        this.prevPosX = this.posX;
        this.prevPosY = this.posY;
        this.prevPosZ = this.posZ;
        this.particleAge++;
        if ((this.particleAge + this.lightPhase) % LIGHT_TICKS == 0)
            this.light = QuadWriter.packedLight(super.getBrightnessForRender(0F));
        this.step();
        tickNanos += System.nanoTime() - start;
    }

    /**
     * Its tick, after its last position is kept
     */
    protected abstract void step();

    /**
     * Starts it fading: there are too many, or it was carried too far
     */
    public void requestFade() {
        this.fadeRequested = true;
    }

    public boolean isFadeRequested() {
        return this.fadeRequested;
    }

    /**
     * How open to the wind it is where it is now, read by the handler a few a tick
     */
    public void setExposure(float exposure) {
        this.exposure = exposure;
    }

    protected float exposure() {
        return this.exposure;
    }

    public double x() {
        return this.posX;
    }

    public double y() {
        return this.posY;
    }

    public double z() {
        return this.posZ;
    }

    /**
     * Moves it by the box's move, its position from the box as the game's particles keep it
     */
    protected void moveBox(double dx, double dy, double dz) {
        this.setBoundingBox(this.getBoundingBox().offset(dx, dy, dz));
        this.resetPositionToBB();
    }

    /**
     * Sets where it is, its box with it
     */
    protected void place(double x, double y, double z) {
        this.setPosition(x, y, z);
    }

    @Override
    public void renderParticle(BufferBuilder buffer, Entity entityIn, float partialTicks, float rotationX, float rotationZ,
                               float rotationYZ, float rotationXY, float rotationXZ) {
        float x = (float) (this.prevPosX + (this.posX - this.prevPosX) * partialTicks - interpPosX);
        float y = (float) (this.prevPosY + (this.posY - this.prevPosY) * partialTicks - interpPosY);
        float z = (float) (this.prevPosZ + (this.posZ - this.prevPosZ) * partialTicks - interpPosZ);
        this.draw(buffer, x, y, z, partialTicks);
    }

    /**
     * Draws it, at x, y, z from the camera
     */
    protected abstract void draw(BufferBuilder buffer, float x, float y, float z, float partialTicks);

    /**
     * A quad of its look, {@code size} from its middle to its sides, turned by the rotation {@code q} (x, y, z, w) as
     * 26.x's rotated particle quads are: its corners (1, -1), (1, 1), (-1, 1), (-1, -1) in its own plane
     */
    protected void quad(BufferBuilder buffer, float[] q, float x, float y, float z, float size, float alpha) {
        int color = QuadWriter.color(this.particleRed, this.particleGreen, this.particleBlue, alpha);
        corner(0, q, x, y, z, size, 1F, -1F, this.u1, this.v1, color, this.light);
        corner(1, q, x, y, z, size, 1F, 1F, this.u1, this.v0, color, this.light);
        corner(2, q, x, y, z, size, -1F, 1F, this.u0, this.v0, color, this.light);
        corner(3, q, x, y, z, size, -1F, -1F, this.u0, this.v1, color, this.light);
        ParticleQuad.draw(buffer);
    }

    // (a, b, 0) turned by q, scaled and moved to x, y, z
    private static void corner(int i, float[] q, float x, float y, float z, float size, float a, float b, float u, float v,
                               int color, int light) {
        float qx = q[0], qy = q[1], qz = q[2], qw = q[3];
        // t = 2 (q x v); v' = v + w t + q x t
        float tx = 2F * (-qz * b);
        float ty = 2F * (qz * a);
        float tz = 2F * (qx * b - qy * a);
        float rx = a + qw * tx + (qy * tz - qz * ty);
        float ry = b + qw * ty + (qz * tx - qx * tz);
        float rz = qw * tz + (qx * ty - qy * tx);
        ParticleQuad.vertex(i, x + rx * size, y + ry * size, z + rz * size, u, v, color, light);
    }
}
