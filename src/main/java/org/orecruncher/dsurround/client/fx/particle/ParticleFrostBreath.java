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

package org.orecruncher.dsurround.client.fx.particle;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.effects.particles.SoftPuffParticle;
import org.orecruncher.dsurround.lib.mc.RandomSource;
import org.orecruncher.dsurround.lib.random.IRandomizer;
import org.orecruncher.dsurround.lib.random.Randomizer;
import org.orecruncher.dsurround.runtime.weather.SceneWind;
import org.orecruncher.dsurround.runtime.weather.Shelter;
import org.orecruncher.lib.random.XorShiftRandom;

import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * A puff of frosty breath. A {@link SoftPuffParticle} drawn by {@link MistPuffs}, after the water, rather than the
 * game's cloud particle: that wrote no depth (or the frost on a window behind it was left out), and was drawn before
 * the water, so water behind a puff on screen was drawn over it, tinting it blue or hiding it. Drawn late it isn't,
 * and it is fogged. Drawn plainly, not soft ({@link MistPuffs#addPlain}): a soft puff copies the frame's depth, most of
 * what the breath cost, and one this small seldom meets a wall. As 26.x's {@code FrostBreathParticle}, it is still the
 * game's cloud: its frames from the game's particle sheet, stepping from the largest to the smallest as it ages, and
 * its speed, drag, size, faintness and life.
 */
@SideOnly(Side.CLIENT)
public class ParticleFrostBreath extends SoftPuffParticle {

	private static final IRandomizer RANDOM = Randomizer.current();

	// The cloud's: half its width 0.047 to 0.094 blocks for a grown mob, half that for a child
	static final float MIN_SIZE = 0.047F;
	static final float SIZE_RANGE = 0.047F;
	// The game's particle sheet: 16 by 16 cells, the cloud's 8 frames along the top row, largest last. Bound, not
	// copied: it is the game's texture
	static final ResourceLocation SHEET = new ResourceLocation("textures/particle/particles.png");
	static final int FRAMES = 8;
	private static final float CELL = 1F / 16F;
	// A cell less a sliver, as the game draws particles, so the next frame's edge doesn't bleed in
	private static final float CELL_INSET = 0.0624375F;
	// The cloud neither fades nor grows: it reaches its size in the first 32nd of its life, and its frames shrink
	private static final float NO_FADE = 1E-4F;
	private static final float GROWN_BY = 32F;
	static final float ALPHA = 0.2F;
	private static final float DRAG = 0.96F;
	private static final double SPEED = 0.01D;

	// How much of the wind reaches it, 0 to 1; below 0 until found, on its first tick
	private float windExposure = -1F;

	/**
	 * Breathes a puff out of the entity's mouth, along its look, added to those drawn
	 */
	public static void create(@Nonnull final Entity entity) {
		final boolean child = Breath.isChild(entity);
		final Vec3d origin = Breath.mouth(entity, child ? 0.1D : 0.2D);
		final Vec3d trajectory = Breath.trajectory(entity, XorShiftRandom.current());
		MistPuffs.addPlain(new ParticleFrostBreath(entity.getEntityWorld(), origin.x, origin.y, origin.z,
				trajectory.x * SPEED, trajectory.y * SPEED, trajectory.z * SPEED, child, RANDOM),
				SHEET);
	}

	ParticleFrostBreath(final World level, final double x, final double y, final double z, final double xd,
			final double yd, final double zd, final boolean child, @Nonnull final RandomSource random) {
		super(level, x, y, z, 1, random, NO_FADE, NO_FADE, 0F);
		this.xd = xd;
		this.yd = yd;
		this.zd = zd;
		// The cloud's life: 18 to 66 ticks, most of them short
		this.lifetime = Math.max((int) ((int) (8D / (random.nextFloat() * 0.8D + 0.3D)) * 2.5F), 1);
		this.startSize = (MIN_SIZE + random.nextFloat() * SIZE_RANGE) * (child ? 0.5F : 1F);
		this.peakAlpha = ALPHA;
		this.friction = DRAG;
		this.gravity = 0F;
		// The cloud's: white to light gray
		final float shade = 1F - random.nextFloat() * 0.3F;
		this.rCol = this.gCol = this.bCol = shade;
	}

	@Override
	public void tick() {
		// Drifts downwind, as far as it is out in the open; found where it is first breathed out
		if (this.windExposure < 0F)
			this.windExposure = Shelter.exposure(this.level, new BlockPos(this.x, this.y, this.z));
		this.xd += SceneWind.push(SceneWind.x(this.x, this.z), this.windExposure, this.friction);
		this.zd += SceneWind.push(SceneWind.z(this.x, this.z), this.windExposure, this.friction);
		super.tick();
	}

	@Override
	public float getQuadSize(final float partialTick) {
		return this.startSize * Math.min(this.lifeFraction(partialTick) * GROWN_BY, 1F);
	}

	/**
	 * Which of the cloud's frames it shows: the largest (7) when new, the smallest (0) at the end, as the cloud's
	 */
	int frame() {
		return frame(this.age, this.lifetime);
	}

	static int frame(final int age, final int lifetime) {
		return Math.max(0, Math.min(FRAMES - 1, FRAMES - 1 - age * FRAMES / lifetime));
	}

	@Override
	protected float u0() {
		return this.frame() * CELL;
	}

	@Override
	protected float u1() {
		return this.frame() * CELL + CELL_INSET;
	}

	@Override
	protected float v0() {
		return 0F;
	}

	@Override
	protected float v1() {
		return CELL_INSET;
	}

	int lifetime() {
		return this.lifetime;
	}
}
