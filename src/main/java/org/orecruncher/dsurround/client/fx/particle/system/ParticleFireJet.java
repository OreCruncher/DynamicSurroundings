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

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/blocks/FlameJetEffect.java @ 4924dfd187

package org.orecruncher.dsurround.client.fx.particle.system;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.client.handlers.SoundEffectHandler;
import org.orecruncher.dsurround.client.sound.Sounds;
import org.orecruncher.dsurround.effects.blocks.FlameJetBurn;
import org.orecruncher.dsurround.effects.particles.FlameSpark;
import org.orecruncher.dsurround.effects.particles.FlameTongue;
import org.orecruncher.dsurround.effects.particles.LavaDroplet;
import org.orecruncher.dsurround.effects.particles.SmokePuff;
import org.orecruncher.dsurround.lib.gui.ColorPalette;
import org.orecruncher.dsurround.lib.random.IRandomizer;
import org.orecruncher.dsurround.lib.random.Randomizer;
import org.orecruncher.lib.gfx.ParticleHelper;

import net.minecraft.util.EnumParticleTypes;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * A jet of flame, from the 26.x line's flame jets: many short-lived tongues of flame ({@link FlameTongue}), hot
 * white-yellow at the source cooling to red, the first of each batch lighting its surroundings; sparks now and then,
 * arcing over ({@link FlameSpark}); smoke rising from above the flames ({@link SmokePuff}). It flares up, burns
 * steadily and dies down ({@link FlameJetBurn}). One in three over lava throws up droplets of molten rock instead
 * ({@link LavaDroplet}), more the deeper the lava, and now and then pops as vanilla's lava does. A small source (a
 * block that isn't a full one, as nether wart) burns smaller and lower.
 */
@SideOnly(Side.CLIENT)
public class ParticleFireJet extends ParticleJet {

	// Emits every other tick: the tongues of flame are short-lived
	private static final int EMIT_TICKS = 2;
	// Tongues at a time: this many, and one more for each block of strength, at most this many
	private static final int MIN_TONGUES = 2;
	private static final int MAX_TONGUES = 10;
	// The chance each time it emits that a puff of smoke rises from above the flames, at full burn
	private static final float SMOKE_CHANCE = 0.6F;
	// The chance each time it emits that sparks fly, at full burn, and how many at most
	private static final float SPARK_CHANCE = 0.35F;
	private static final int MAX_SPARKS = 2;
	// A lava jet: how far from its middle droplets are thrown up, how fast sideways, and the chance each time it
	// emits of a vanilla lava pop, at full burn
	private static final double DROPLET_SPREAD = 0.15D;
	private static final double DROPLET_SCATTER = 0.035D;
	private static final float LAVA_POP_CHANCE = 0.08F;

	protected final boolean isLava;
	protected final boolean isNonLiquidBlock;
	protected boolean soundFired;

	/**
	 * @param strength         the depth of the lava under it, in blocks; for a block, 2 for a full one, else 1
	 * @param isNonLiquidBlock over a block rather than lava
	 */
	public ParticleFireJet(final int strength, final World world, final double x, final double y, final double z,
			final boolean isNonLiquidBlock) {
		super(0, strength, world, x, y, z, EMIT_TICKS);
		this.isLava = !isNonLiquidBlock && RANDOM.nextInt(3) == 0;
		this.isNonLiquidBlock = isNonLiquidBlock;
	}

	@Override
	protected void soundUpdate() {
		if (!this.soundFired) {
			this.soundFired = true;
			if (this.jetStrength > 1)
				SoundEffectHandler.INSTANCE.playSoundAt(getPos(), Sounds.FIRE, 0);
		}
	}

	@Override
	protected void spawnJetParticle() {
		// Fewer with the Particles setting lowered; on Minimal just a flame or two and no smoke
		final int status = SETTINGS.particleSetting;
		final float share = status <= 0 ? 1F : status == 1 ? 0.5F : 0.2F;
		final float burn = FlameJetBurn.burn(this.particleAge, this.particleMaxAge);
		if (burn <= 0F)
			return;
		final IRandomizer random = Randomizer.forThisThread();
		if (this.isLava) {
			lavaJet(burn, share, random);
			return;
		}

		// A small source (a single block that isn't a full one) burns smaller and lower
		final boolean small = this.isNonLiquidBlock && this.jetStrength == 1;
		final float scale = (small ? 0.5F : 1F) * (1F + 0.25F * (this.jetStrength - 1));
		final double speed = this.jetStrength / 10.0D * (small ? 0.5D : 1D);
		final double spread = this.isNonLiquidBlock ? 0.25D : 0.12D + 0.03D * this.jetStrength;
		final boolean lights = ModOptions.flameJetOptions.enableLight;

		final int tongues = Math.max(1, Math.round(Math.min(MAX_TONGUES, MIN_TONGUES + this.jetStrength) * burn * share));
		for (int i = 0; i < tongues; i++) {
			final double x = this.posX + random.nextGaussian() * spread;
			final double z = this.posZ + random.nextGaussian() * spread;
			// Weaker as it flares and as it dies down, as well as fewer
			final double rise = speed * (0.8D + random.nextDouble() * 0.4D) * (0.5D + 0.5D * burn);
			final double sideways = 0.01D;
			// The first of each batch carries the jet's light: a handful alive at once, rising and fading
			FlameTongue.create(this.world, x, this.posY, z, (random.nextDouble() - 0.5D) * sideways, rise,
					(random.nextDouble() - 0.5D) * sideways, scale, lights && i == 0, random);
		}

		// Now and then sparks fly up out of the flames, and arc over
		if (status < 2 && random.nextFloat() < SPARK_CHANCE * burn * share) {
			final int sparks = 1 + random.nextInt(MAX_SPARKS);
			for (int i = 0; i < sparks; i++) {
				final double x = this.posX + random.nextGaussian() * spread;
				final double z = this.posZ + random.nextGaussian() * spread;
				final double up = 0.15D + speed * 0.6D + random.nextDouble() * 0.15D;
				final double scatter = 0.06D;
				FlameSpark.create(this.world, x, this.posY + 0.2D, z, (random.nextDouble() - 0.5D) * scatter, up,
						(random.nextDouble() - 0.5D) * scatter, random);
			}
		}

		// Smoke from above the flames, where they burn out
		if (status < 2 && random.nextFloat() < SMOKE_CHANCE * burn * share) {
			final double top = this.posY + 0.3D + speed * 8D;
			final double x = this.posX + random.nextGaussian() * spread;
			final double z = this.posZ + random.nextGaussian() * spread;
			SmokePuff.create(this.world, x, top, z, 0.03D + speed * 0.3D, scale, random);
		}
	}

	/**
	 * Lava throws up droplets of molten rock that arc over and fall back, more the deeper the lava, and now and then a
	 * pop as vanilla's lava does
	 */
	private void lavaJet(final float burn, final float share, @Nonnull final IRandomizer random) {
		final int droplets = FlameJetBurn.droplets(this.jetStrength, burn, share, random.nextFloat(), random.nextFloat());
		for (int i = 0; i < droplets; i++) {
			final double up = FlameJetBurn.dropletSpeed(this.jetStrength, burn, random.nextFloat());
			final double x = this.posX + random.nextGaussian() * DROPLET_SPREAD;
			final double z = this.posZ + random.nextGaussian() * DROPLET_SPREAD;
			LavaDroplet.create(this.world, x, this.posY, z, random.nextGaussian() * DROPLET_SCATTER, up,
					random.nextGaussian() * DROPLET_SCATTER, random);
		}
		if (random.nextFloat() < LAVA_POP_CHANCE * burn)
			ParticleHelper.spawnParticle(EnumParticleTypes.LAVA, this.posX, this.posY, this.posZ);
	}

	@Override
	@Nonnull
	public String getDiagnosticName() {
		return "Fire jet";
	}

	@Override
	public int getDiagnosticColor() {
		return ColorPalette.ORANGE;
	}

}
