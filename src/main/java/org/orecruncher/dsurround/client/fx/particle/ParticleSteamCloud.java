/*
 * This file is part of Dynamic Surroundings, licensed under the MIT License (MIT).
 *
 * Copyright (c) OreCruncher
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/particles/SteamPuff.java @ 592a40e649
// 26.x not taken: 8833bc01eb newer Minecraft's geyser puffs: 1.12.2 has none
// 26.x not taken: 1b26136831 the steam style option: 1.12.2's steam is vanilla's smoke texture, its one style

package org.orecruncher.dsurround.client.fx.particle;

import java.util.Random;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.effects.QuadWriter;
import org.orecruncher.dsurround.effects.ViewSides;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.runtime.weather.SceneWind;
import org.orecruncher.dsurround.runtime.weather.Shelter;
import org.orecruncher.lib.random.XorShiftRandom;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * A puff of steam rising from water by a heat source, moving as the 26.x line's steam does (its {@code SteamPuff}): it
 * leaves the water slowly with no sideways speed, a slight lift keeping it rising against its drag, sways on each
 * axis on a slow cycle of its own, drifts with the wind out in the open, grows as it spreads, and fades in quickly
 * and out slowly. Drawn with vanilla's smoke texture, not 26.x's soft drawing, so it still stops at blocks; kept and
 * drawn by {@link SteamClouds}, after the water.
 * <p>
 * It was vanilla's cloud: shot up at 0.1 a tick from the block's center and stopping some 2.5 blocks up, each puff on
 * the same path as the last, so a jet was an even column (#737).
 */
@SideOnly(Side.CLIENT)
public class ParticleSteamCloud extends Particle {

	// Fractions of its life spent fading in at the start and out at the end
	private static final float FADE_IN = 0.1F;
	private static final float FADE_OUT = 0.6F;
	// How much it grows over its life: 1.5 makes it 2.5 times its starting size by the end
	private static final float GROWTH = 1.5F;
	// Its alpha once faded in: this, and up to this much more. 26.x's steam is 0.45 to 0.65, its mist 0.2 to 0.4:
	// vanilla's smoke frames are solid where its sprites are soft, so this is nearer the mist
	private static final float MIN_ALPHA = 0.2F;
	private static final float ALPHA_RANGE = 0.15F;
	// Near white, a touch of grey so it reads against snow and sky
	private static final float SHADE = 0.95F;
	// Its rise, in blocks a tick, as it leaves the water, and the lift a tick that keeps it rising against the drag
	private static final double RISE = 0.06D;
	private static final double LIFT = 0.0004D;
	// The share of its speed it keeps each tick
	private static final float DRAG = 0.94F;
	// Its own sway, in blocks per tick per tick
	private static final double WOBBLE = 0.003D;

	// Its size when new (particleScale: a tenth of its half-width) and its alpha once faded in
	private final float startScale;
	private final float peakAlpha;
	// How much of the wind reaches it, 0 to 1, from where it began
	private final float windExposure;
	// Its sway: a rate and a starting point in its cycle for each direction
	private final float wobbleRateX;
	private final float wobbleRateZ;
	private final float wobblePhaseX;
	private final float wobblePhaseZ;

	public static boolean isHotBlock(@Nonnull final IBlockState state) {
		return state.getMaterial() == Material.LAVA || state.getBlock() == Blocks.MAGMA;
	}

	/**
	 * A puff of steam.
	 *
	 * @param small from a small source (lava dripping onto something hot, a cauldron): a smaller, slower puff than a jet's from open water
	 */
	public ParticleSteamCloud(final World world, final double x, final double y, final double z, final boolean small) {
		// The constructor without velocity: the one with it adds a random velocity of its own
		super(world, x, y, z);
		final Random random = XorShiftRandom.current();
		final float scale = small ? 0.5F : 1F;

		this.motionX = 0D;
		this.motionY = RISE * scale;
		this.motionZ = 0D;
		this.particleMaxAge = 40 + random.nextInt(30);
		this.startScale = (2.5F + random.nextFloat() * 1.5F) * scale;
		this.particleScale = this.startScale;
		this.peakAlpha = MIN_ALPHA + random.nextFloat() * ALPHA_RANGE;
		this.particleAlpha = 0F;
		this.particleRed = this.particleGreen = this.particleBlue = SHADE;
		// One of the smoke's fuller frames, kept for its life: it grows rather than thinning frame by frame
		setParticleTextureIndex(5 + random.nextInt(3));
		this.windExposure = windExposure(world, x, y, z);

		// Each a full cycle every 1.5 to 4 seconds, from anywhere in it
		this.wobbleRateX = 0.08F + random.nextFloat() * 0.13F;
		this.wobbleRateZ = 0.08F + random.nextFloat() * 0.13F;
		this.wobblePhaseX = random.nextFloat() * (float) (Math.PI * 2D);
		this.wobblePhaseZ = random.nextFloat() * (float) (Math.PI * 2D);
	}

	@Nonnull
	World world() {
		return this.world;
	}

	// Pushed by the wind itself, knowing its drag, rather than marked for the drift given particles whose drag is
	// unknown (IWindBlown): nothing with the option off, or off the client thread (Shelter's scratch state is its)
	private static float windExposure(@Nonnull final World world, final double x, final double y, final double z) {
		if (!ModOptions.particleTweaks.windBlowsParticles || !Minecraft.getMinecraft().isCallingFromMinecraftThread())
			return 0F;
		return Shelter.exposure(world, new BlockPos(x, y, z));
	}

	@Override
	public void onUpdate() {
		this.prevPosX = this.posX;
		this.prevPosY = this.posY;
		this.prevPosZ = this.posZ;

		if (this.particleAge++ >= this.particleMaxAge) {
			setExpired();
			return;
		}

		this.motionX += Mth.sin(this.particleAge * this.wobbleRateX + this.wobblePhaseX) * WOBBLE;
		this.motionZ += Mth.sin(this.particleAge * this.wobbleRateZ + this.wobblePhaseZ) * WOBBLE;
		// Drifts downwind, as far as it is out in the open
		if (this.windExposure > 0F) {
			this.motionX += SceneWind.push(SceneWind.x(this.posX, this.posZ), this.windExposure, DRAG);
			this.motionZ += SceneWind.push(SceneWind.z(this.posX, this.posZ), this.windExposure, DRAG);
		}
		this.motionY += LIFT;

		move(this.motionX, this.motionY, this.motionZ);
		this.motionX *= DRAG;
		this.motionY *= DRAG;
		this.motionZ *= DRAG;
	}

	/**
	 * Whether any of it can be in view this frame: drawn in a pass of its own (SteamClouds), which the game doesn't cull
	 *
	 * @param sides the edges of the view; null to draw everything
	 */
	public boolean inView(@Nullable final ViewSides sides, final float partialTicks) {
		if (sides == null)
			return true;
		final float life = Mth.clamp((this.particleAge + partialTicks) / this.particleMaxAge, 0F, 1F);
		final float size = 0.1F * this.startScale * (1F + GROWTH * life);
		return sides.contain((float) (this.prevPosX + (this.posX - this.prevPosX) * partialTicks - interpPosX),
				(float) (this.prevPosY + (this.posY - this.prevPosY) * partialTicks - interpPosY),
				(float) (this.prevPosZ + (this.posZ - this.prevPosZ) * partialTicks - interpPosZ), size * Mth.SQRT_OF_TWO);
	}

	/**
	 * Writes its quad, as vanilla's {@code Particle.renderParticle} works it out (its sprite of the particle sheet,
	 * facing the camera, relative to {@code Particle.interpPos}; the turn's arguments in vanilla's order), the corners
	 * whole: SteamClouds draws it in a pass of its own
	 */
	public void render(@Nonnull final QuadWriter quads, final float partialTicks, final float rotationX,
			final float rotationZ, final float rotationYZ, final float rotationXY, final float rotationXZ) {
		// Set each frame, so it grows and fades smoothly rather than stepping once a tick
		final float life = Mth.clamp((this.particleAge + partialTicks) / this.particleMaxAge, 0F, 1F);
		this.particleScale = this.startScale * (1F + GROWTH * life);
		this.particleAlpha = this.peakAlpha * fade(life, FADE_IN, FADE_OUT);

		final float u0 = this.particleTextureIndexX / 16.0F;
		final float u1 = u0 + 0.0624375F;
		final float v0 = this.particleTextureIndexY / 16.0F;
		final float v1 = v0 + 0.0624375F;
		final float size = 0.1F * this.particleScale;
		final float x = (float) (this.prevPosX + (this.posX - this.prevPosX) * partialTicks - interpPosX);
		final float y = (float) (this.prevPosY + (this.posY - this.prevPosY) * partialTicks - interpPosY);
		final float z = (float) (this.prevPosZ + (this.posZ - this.prevPosZ) * partialTicks - interpPosZ);
		final int color = QuadWriter.color(this.particleRed, this.particleGreen, this.particleBlue, this.particleAlpha);
		final int light = QuadWriter.packedLight(this.getBrightnessForRender(partialTicks));
		final float ax = rotationX * size, az = rotationZ * size, ayz = rotationYZ * size, axy = rotationXY * size,
				axz = rotationXZ * size;
		quads.vertex(x - ax - axy, y - az, z - ayz - axz, u1, v1, color, light);
		quads.vertex(x - ax + axy, y + az, z - ayz + axz, u1, v0, color, light);
		quads.vertex(x + ax + axy, y + az, z + ayz + axz, u0, v0, color, light);
		quads.vertex(x + ax - axy, y - az, z + ayz - axz, u0, v1, color, light);
	}

	/**
	 * How faded in it is, 0 to 1, at a point in its life: rising over the first {@code fadeIn} of it, falling over the
	 * last {@code fadeOut}, and whole in between
	 *
	 * @param life how far through its life it is, 0 to 1
	 */
	static float fade(final float life, final float fadeIn, final float fadeOut) {
		return Mth.clamp(Math.min(life / fadeIn, (1F - life) / fadeOut), 0F, 1F);
	}
}
