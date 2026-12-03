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

package org.orecruncher.dsurround.effects.particles;

import java.util.List;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.client.fx.particle.MistPuffs;
import org.orecruncher.dsurround.effects.precipitation.Snowflakes;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.lib.mc.RandomSource;
import org.orecruncher.dsurround.processing.ParticleWeather;

import net.minecraft.client.Minecraft;
import net.minecraft.world.World;

/**
 * A snowflake whirled out of a snowspout: one of the game's snow texture's flakes, found there by {@link Snowflakes} as
 * the particle weather's falling snow is drawn, so a resource pack's snow is the snowspout's too. Flung around the
 * funnel, it drifts down slowly as snow does, turning, and fades.
 * <p>
 * The 26.x line spawns the game's snowflake particle here, which 1.12.2 hasn't. Drawn with the soft puffs
 * ({@link MistPuffs}), lit by the world, sized against the texture's largest flake as the falling snow is.
 */
public class SnowspoutFlake extends SoftPuffParticle {

	// Half its width for the largest flake and for the smallest, as the particle weather's snow (DropRenderer)
	private static final float MAX_HALF_SIZE = 0.12F;
	private static final float MIN_HALF_SIZE = 0.05F;
	// How fast it falls and how its speed dies away: snow, slow and soon at its own pace
	private static final float GRAVITY = 0.15F;
	private static final float DRAG = 0.95F;
	private static final float FADE_IN = 0.05F;
	private static final float FADE_OUT = 0.4F;

	private final Snowflakes.Flake flake;

	/**
	 * Adds a flake, thrown at a speed, to those drawn
	 *
	 * @return false if the snow texture has no flakes, for the caller to show something else
	 */
	public static boolean create(@Nonnull final World level, final double x, final double y, final double z,
			final double xd, final double yd, final double zd, @Nonnull final RandomSource random) {
		final Snowflakes snowflakes = ParticleWeather.snowflakes();
		final List<Snowflakes.Flake> flakes = snowflakes.flakes(Minecraft.getMinecraft().getResourceManager());
		if (flakes.isEmpty())
			return false;
		final Snowflakes.Flake flake = flakes.get(random.nextInt(flakes.size()));
		MistPuffs.add(new SnowspoutFlake(level, x, y, z, xd, yd, zd, flake, snowflakes.largest(), random),
				Snowflakes.TEXTURE);
		return true;
	}

	protected SnowspoutFlake(@Nonnull final World level, final double x, final double y, final double z,
			final double xd, final double yd, final double zd, @Nonnull final Snowflakes.Flake flake, final int largest,
			@Nonnull final RandomSource random) {
		super(level, x, y, z, 1, random, FADE_IN, FADE_OUT, 0F);
		this.flake = flake;
		this.xd = xd;
		this.yd = yd;
		this.zd = zd;
		this.lifetime = 30 + random.nextInt(30);
		this.startSize = Mth.lerp((float) flake.size / Math.max(1, largest), MIN_HALF_SIZE, MAX_HALF_SIZE);
		this.peakAlpha = 1F;
		this.gravity = GRAVITY;
		this.friction = DRAG;
		this.roll = this.oRoll = random.nextFloat() * Mth.TWO_PI;
		this.rollSpeed = (random.nextFloat() - 0.5F) * 0.3F;
		this.easedFade = true;
	}

	@Override
	protected float u0() {
		return this.flake.u0;
	}

	@Override
	protected float u1() {
		return this.flake.u1;
	}

	@Override
	protected float v0() {
		return this.flake.v0;
	}

	@Override
	protected float v1() {
		return this.flake.v1;
	}
}
