// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.client.fx.particle.mote;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.effects.debris.DebrisMotion;
import org.orecruncher.dsurround.effects.particles.DebrisLook;
import org.orecruncher.dsurround.effects.particles.WindDebris;
import org.orecruncher.dsurround.runtime.weather.SceneWind;
import org.orecruncher.dsurround.runtime.weather.Shelter;

import javax.annotation.Nonnull;

/**
 * A leaf falling from a tree (LeafFallEffect), this line's own, as newer Minecraft's leaves drop them: in its leaves'
 * color (the block's tint as the season has it, so autumn's drop yellow and red), it sinks slowly, fluttering from side
 * to side and turning as it goes, carried by the wind where it is out in the weather, and lies where it lands for a
 * moment before fading. Gone after 15 seconds in the air, as newer Minecraft's.
 */
@SideOnly(Side.CLIENT)
public class MoteFallingLeaf extends MoteMotionBase {

    // How long one falls at most, and lies once landed
    static final int LIFETIME = 300;
    static final int LANDED_TICKS = 20;
    // How fast it sinks once it has caught the air, in blocks a tick, and the share of its speed it keeps each tick
    static final double SINK = 0.035D;
    static final double DRAG = 0.9D;
    // How far it swings from side to side, in blocks a tick, and how fast
    static final double FLUTTER = 0.03D;
    static final float FLUTTER_RATE = 0.12F;
    // Where it floats on a water block: still water's surface, as the game draws it
    static final double WATER_SURFACE = 0.88D;
    // The leaf's half width, in blocks
    static final float SIZE = 0.06F;

    private final int frame;
    private final float u0, v0;
    private final float phase;
    private final float flutterX, flutterZ;
    private final float spin;
    private final float windExposure;
    // How open to the wind it was where it was made, for the wind debris it becomes when it settles (Leaves Settle);
    // 0 for one that doesn't settle
    private final float settleExposure;
    private float roll;
    private float prevRoll;
    private int landed = -1;
    private boolean floating;

    public MoteFallingLeaf(@Nonnull final World world, @Nonnull final IBlockState state, @Nonnull final BlockPos from,
            final double x, final double y, final double z) {
        super(world, x, y, z, 0D, -0.01D, 0D);
        this.gravity = SINK * (1D - DRAG);
        this.maxAge = LIFETIME + LANDED_TICKS;
        this.frame = RANDOM.nextInt(4);
        this.u0 = (this.frame % 2) * 0.5F;
        this.v0 = (this.frame / 2) * 0.5F;
        this.phase = RANDOM.nextFloat() * (float) (Math.PI * 2D);
        final float heading = RANDOM.nextFloat() * (float) (Math.PI * 2D);
        this.flutterX = MathHelper.cos(heading);
        this.flutterZ = MathHelper.sin(heading);
        this.spin = (RANDOM.nextBoolean() ? 1F : -1F) * (0.05F + RANDOM.nextFloat() * 0.1F);
        this.roll = RANDOM.nextFloat() * (float) (Math.PI * 2D);
        this.prevRoll = this.roll;
        final boolean settles = ModOptions.particleTweaks.leavesSettle;
        final float exposure = ModOptions.particleTweaks.windBlowsParticles || settles
                ? Shelter.exposure(world, new BlockPos(x, y, z)) : 0F;
        this.windExposure = ModOptions.particleTweaks.windBlowsParticles ? exposure : 0F;
        // Indoors the wind can't pick it up again, but it still lies where it fell
        this.settleExposure = settles ? Math.max(exposure, Float.MIN_VALUE) : 0F;
        // The leaves' own color, as the season tints them
        final int color = Minecraft.getMinecraft().getBlockColors().colorMultiplier(state, world, from, 0);
        if (color != -1) {
            this.red = (color >> 16) & 0xFF;
            this.green = (color >> 8) & 0xFF;
            this.blue = color & 0xFF;
        } else {
            this.red = this.green = this.blue = 255;
        }
        this.alpha = 255;
    }

    @Override
    public void configureColor() {
        // Set from the block as it fell
    }

    @Override
    protected void update() {
        this.prevRoll = this.roll;
        if (this.landed >= 0) {
            this.prevX = this.posX;
            this.prevY = this.posY;
            this.prevZ = this.posZ;
            this.landed++;
            this.alpha = Math.max(0, 255 - this.landed * 255 / LANDED_TICKS);
            if (this.landed >= LANDED_TICKS)
                kill();
            return;
        }
        if (this.age >= LIFETIME) {
            kill();
            return;
        }
        // Swinging from side to side as it sinks, a little faster down at the bottom of each swing
        final float swing = MathHelper.sin(this.age * FLUTTER_RATE + this.phase);
        this.motionX += this.flutterX * swing * FLUTTER * (1D - DRAG);
        this.motionZ += this.flutterZ * swing * FLUTTER * (1D - DRAG);
        this.motionY -= Math.abs(swing) * this.gravity * 0.5D;
        if (this.windExposure > 0F) {
            this.motionX += SceneWind.push(SceneWind.x(this.posX, this.posZ), this.windExposure, (float) DRAG);
            this.motionZ += SceneWind.push(SceneWind.z(this.posX, this.posZ), this.windExposure, (float) DRAG);
        }
        this.roll += this.spin * (0.5F + Math.abs(swing));

        // As MoteMotionBase moves, with the air's drag on a leaf
        this.prevX = this.posX;
        this.prevY = this.posY;
        this.prevZ = this.posZ;
        this.motionY -= this.gravity;
        this.posX += this.motionX;
        this.posY += this.motionY;
        this.posZ += this.motionZ;
        this.position.setPos(this.posX, this.posY, this.posZ);
        if (hasCollided()) {
            handleCollision();
        } else {
            this.motionX *= DRAG;
            this.motionY *= DRAG;
            this.motionZ *= DRAG;
        }
    }

    /**
     * Comes down on anything solid, as other motes do, and on water, where it floats
     */
    @Override
    protected boolean hasCollided() {
        if (super.hasCollided())
            return true;
        if (!this.world.getBlockState(this.position).getMaterial().isLiquid()
                || this.posY >= this.position.getY() + WATER_SURFACE)
            return false;
        this.floating = true;
        return true;
    }

    @Override
    protected void handleCollision() {
        if (this.settleExposure > 0F && this.settle())
            return;
        // Lies where it came down: on the top of what it hit, or on the water
        final double top = this.position.getY() + (this.floating ? WATER_SURFACE + 0.01D
                : this.world.getBlockState(this.position).getBoundingBox(this.world, this.position).maxY + 0.02D);
        this.posY = Math.min(this.prevY, top);
        this.prevY = this.posY;
        this.posX = this.prevX;
        this.posZ = this.prevZ;
        this.motionX = this.motionY = this.motionZ = 0D;
        this.landed = 0;
    }

    /**
     * Hands it over to the wind debris (WindDebris.Handoff): lying where it came down on top of something, sliding
     * down a wall it ran into, or floating on water, where the debris would come down on it
     *
     * @return whether it was handed over, and is gone
     */
    private boolean settle() {
        final DebrisLook look = DebrisLook.ofFallingLeaf(this.frame, this.red / 255F, this.green / 255F, this.blue / 255F);
        if (look == null)
            return false;
        final DebrisMotion.State state;
        final double y;
        if (this.floating) {
            final double floats = WindDebris.floatsAt(this.world, this.position, this.posX, this.posY, this.posZ);
            state = DebrisMotion.State.FLOATING;
            y = Double.isNaN(floats) ? this.position.getY() + WATER_SURFACE + 0.01D : floats;
        } else {
            final double top = this.position.getY()
                    + this.world.getBlockState(this.position).getBoundingBox(this.world, this.position).maxY;
            if (this.prevY >= top) {
                state = DebrisMotion.State.GROUNDED;
                y = top;
            } else {
                // Against a wall: it slides down it, from where it was
                state = DebrisMotion.State.AIRBORNE;
                y = this.prevY;
            }
        }
        final double x = this.floating || state == DebrisMotion.State.GROUNDED ? this.posX : this.prevX;
        final double z = this.floating || state == DebrisMotion.State.GROUNDED ? this.posZ : this.prevZ;
        WindDebris.handOff(new WindDebris.Handoff(x, y, z, look, SIZE, state, (float) (this.posX - this.prevX),
                (float) (this.posZ - this.prevZ), this.settleExposure));
        kill();
        return true;
    }

    @Override
    public void renderParticle(BufferBuilder buffer, Entity entityIn, float partialTicks, float rotationX,
            float rotationZ, float rotationYZ, float rotationXY, float rotationXZ) {
        final float x = renderX(partialTicks);
        final float y = renderY(partialTicks);
        final float z = renderZ(partialTicks);
        final float r = this.prevRoll + (this.roll - this.prevRoll) * partialTicks;
        final float cos = MathHelper.cos(r) * SIZE;
        final float sin = MathHelper.sin(r) * SIZE;
        final float u1 = this.u0 + 0.5F;
        final float v1 = this.v0 + 0.5F;
        // The camera-facing quad turned about its middle: corners (-1,-1), (-1,1), (1,1), (1,-1) rolled
        corner(0, x, y, z, -cos + sin, -sin - cos, rotationX, rotationZ, rotationYZ, rotationXY, rotationXZ, u1, v1);
        corner(1, x, y, z, -cos - sin, -sin + cos, rotationX, rotationZ, rotationYZ, rotationXY, rotationXZ, u1, this.v0);
        corner(2, x, y, z, cos - sin, sin + cos, rotationX, rotationZ, rotationYZ, rotationXY, rotationXZ, this.u0, this.v0);
        corner(3, x, y, z, cos + sin, sin - cos, rotationX, rotationZ, rotationYZ, rotationXY, rotationXZ, this.u0, v1);
        drawQuad(buffer);
    }

    // A corner a along the camera's left and b along its up
    private void corner(final int i, final float x, final float y, final float z, final float a, final float b,
            final float rotationX, final float rotationZ, final float rotationYZ, final float rotationXY,
            final float rotationXZ, final float u, final float v) {
        drawVertex(i, x + rotationX * a + rotationXY * b, y + rotationZ * b, z + rotationYZ * a + rotationXZ * b, u, v);
    }
}
