// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/particles/VortexDebris.java @ d3c3c351

package org.orecruncher.dsurround.effects.particles;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.ParticleDigging;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.orecruncher.dsurround.client.fx.particle.mote.ParticleQuad;
import org.orecruncher.dsurround.effects.QuadWriter;
import org.orecruncher.dsurround.effects.actors.VortexPath;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.lib.mc.RandomSource;

/**
 * A bit of what a vortex picks up (a fleck of sand, a scrap of a dead bush, a lily pad's), drawn from the block it came
 * from as the game's block particles are: whirled up the inside of the funnel to a height, then thrown out to fall. The
 * world itself is never changed.
 * <p>
 * The game's block particles are flecks, a quarter of a particle's usual size and a quarter of the block's texture
 * across: right for a grain of sand, but of a plant's texture, mostly see-through, that is a pixel or two or nothing. A
 * scrap of a plant is bigger, and shows more of the texture, so a twig or a few blades can be made out.
 * <p>
 * On 1.12.2's block particle ({@link ParticleDigging}): its motion is set each tick from the orbit, and a scrap draws
 * its own part of the texture.
 */
public class VortexDebris extends ParticleDigging {

    // How far in from the funnel's edge it goes around, as a share of the radius
    private static final float INSIDE = 0.7F;
    // How fast it climbs, in blocks a tick, and the share of the vortex's height it can be thrown out from, at most
    private static final float MIN_RISE = 0.08F;
    private static final float MAX_RISE = 0.18F;
    private static final float MAX_RELEASE = 0.7F;
    // And the highest it is thrown from, in blocks: a waterspout reaches the clouds, but what it lifts from the sea
    // falls back long before
    private static final float MAX_RELEASE_BLOCKS = 14F;
    // How fast it leaves the funnel when thrown out, in blocks a tick, and how long it has to fall, in ticks
    private static final double THROW = 0.25D;
    private static final int FALL_TICKS = 60;
    // A plant's scrap: how much bigger than a fleck, and how much of the texture across it shows
    private static final float SCRAP_SCALE = 3.5F;
    private static final float SCRAP_TEXTURE = 0.5F;

    private final FunnelOrbit orbit;
    private final float rise;
    private final float release;
    private boolean thrown;
    // The part of the texture a scrap shows, from its corner; a fleck shows the game's quarter
    private final boolean scrap;
    private final float scrapU;
    private final float scrapV;

    /**
     * A piece of a block, picked up by a vortex, added to the game's particles
     *
     * @param vortexAge the vortex's age now, in ticks
     * @param groundY   the ground (or water) under the vortex
     * @param state    what it is a piece of
     * @param pos      where that block is, for its tint
     * @param scrap    a scrap of a plant, rather than a fleck of the ground
     */
    public static void create(World level, VortexPath path, int vortexAge, double groundY, IBlockState state, BlockPos pos, boolean scrap, RandomSource random) {
        Minecraft.getMinecraft().effectRenderer.addEffect(new VortexDebris(level, path, vortexAge, groundY, state, pos, scrap, random));
    }

    protected VortexDebris(World level, VortexPath path, int vortexAge, double groundY, IBlockState state, BlockPos pos, boolean scrap, RandomSource random) {
        super(level, path.x(vortexAge), groundY, path.z(vortexAge), 0D, 0D, 0D, state);
        this.setBlockPos(pos);
        this.orbit = new FunnelOrbit(path, vortexAge, groundY, 0F, random.nextFloat() * Mth.TWO_PI, path.radius(0F) * INSIDE);
        this.rise = Mth.lerp(random.nextFloat(), MIN_RISE, MAX_RISE);
        this.release = Math.min(path.height() * MAX_RELEASE, MAX_RELEASE_BLOCKS) * (0.3F + random.nextFloat() * 0.7F);
        this.particleMaxAge = Mth.ceil(this.release / this.rise) + FALL_TICKS;
        this.canCollide = false;
        this.particleGravity = 0F;
        this.motionX = this.motionY = this.motionZ = 0D;
        this.scrap = scrap;
        this.scrapU = random.nextFloat() * (1F - SCRAP_TEXTURE);
        this.scrapV = random.nextFloat() * (1F - SCRAP_TEXTURE);
        if (scrap)
            this.particleScale *= SCRAP_SCALE;
        this.setPosition(this.orbit.x(0), this.orbit.y(), this.orbit.z(0));
        this.prevPosX = this.posX;
        this.prevPosY = this.posY;
        this.prevPosZ = this.posZ;
    }

    @Override
    public void onUpdate() {
        if (!this.thrown) {
            this.orbit.climb(this.rise);
            this.orbit.around(this.orbit.path().radius(this.orbit.height()) * INSIDE);
            if (this.orbit.height() >= this.release) {
                // Out of the funnel the way it was going around, and down
                this.thrown = true;
                this.canCollide = true;
                this.particleGravity = 1F;
                var tangent = this.orbit.tangent();
                this.motionX = Mth.cos(tangent) * THROW;
                this.motionZ = Mth.sin(tangent) * THROW;
                this.motionY = 0D;
            } else {
                this.motionX = this.orbit.x(this.particleAge + 1) - this.posX;
                this.motionY = this.orbit.y() - this.posY;
                this.motionZ = this.orbit.z(this.particleAge + 1) - this.posZ;
            }
        }
        super.onUpdate();
    }

    @Override
    public void renderParticle(BufferBuilder buffer, Entity entityIn, float partialTicks, float rotationX, float rotationZ,
                               float rotationYZ, float rotationXY, float rotationXZ) {
        // As the game draws a block particle (ParticleDigging), but a quad at a time (ParticleQuad); a scrap shows its
        // own part of the texture
        float u0, u1, v0, v1;
        if (this.particleTexture == null) {
            u0 = (this.particleTextureIndexX + this.particleTextureJitterX / 4F) / 16F;
            u1 = u0 + 0.015609375F;
            v0 = (this.particleTextureIndexY + this.particleTextureJitterY / 4F) / 16F;
            v1 = v0 + 0.015609375F;
        } else if (this.scrap) {
            u0 = this.particleTexture.getInterpolatedU(this.scrapU * 16F);
            u1 = this.particleTexture.getInterpolatedU((this.scrapU + SCRAP_TEXTURE) * 16F);
            v0 = this.particleTexture.getInterpolatedV(this.scrapV * 16F);
            v1 = this.particleTexture.getInterpolatedV((this.scrapV + SCRAP_TEXTURE) * 16F);
        } else {
            u0 = this.particleTexture.getInterpolatedU(this.particleTextureJitterX / 4F * 16F);
            u1 = this.particleTexture.getInterpolatedU((this.particleTextureJitterX + 1F) / 4F * 16F);
            v0 = this.particleTexture.getInterpolatedV(this.particleTextureJitterY / 4F * 16F);
            v1 = this.particleTexture.getInterpolatedV((this.particleTextureJitterY + 1F) / 4F * 16F);
        }
        float size = 0.1F * this.particleScale;
        float x = (float) (this.prevPosX + (this.posX - this.prevPosX) * partialTicks - interpPosX);
        float y = (float) (this.prevPosY + (this.posY - this.prevPosY) * partialTicks - interpPosY);
        float z = (float) (this.prevPosZ + (this.posZ - this.prevPosZ) * partialTicks - interpPosZ);
        int color = QuadWriter.color(this.particleRed, this.particleGreen, this.particleBlue, 1F);
        int light = QuadWriter.packedLight(this.getBrightnessForRender(partialTicks));
        ParticleQuad.vertex(0, x - rotationX * size - rotationXY * size, y - rotationZ * size, z - rotationYZ * size - rotationXZ * size, u0, v1, color, light);
        ParticleQuad.vertex(1, x - rotationX * size + rotationXY * size, y + rotationZ * size, z - rotationYZ * size + rotationXZ * size, u0, v0, color, light);
        ParticleQuad.vertex(2, x + rotationX * size + rotationXY * size, y + rotationZ * size, z + rotationYZ * size + rotationXZ * size, u1, v0, color, light);
        ParticleQuad.vertex(3, x + rotationX * size - rotationXY * size, y - rotationZ * size, z + rotationYZ * size - rotationXZ * size, u1, v1, color, light);
        ParticleQuad.draw(buffer);
    }
}
