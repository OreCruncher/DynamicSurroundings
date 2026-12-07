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

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/systems/RandomBlockSampler.java @ 4924dfd187
// 26.x not taken: b68f3f9e4a one sampler for all distances fixed two running a block's effects at once; here ParticleSystemHandler keys effects by position, so they can't, and the tail past 32 blocks isn't in this line

package org.orecruncher.dsurround.client.handlers.scanners;

import java.util.Random;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.client.fx.BlockEffect;
import org.orecruncher.dsurround.client.handlers.ParticleSystemHandler;
import org.orecruncher.dsurround.client.sound.SoundEffect;
import org.orecruncher.dsurround.lib.scanner.RandomScanner;
import org.orecruncher.dsurround.lib.scanner.ScanLocus;
import org.orecruncher.dsurround.profiling.RandomBlockSamples;
import org.orecruncher.dsurround.registry.blockstate.BlockStateData;
import org.orecruncher.dsurround.registry.blockstate.BlockStateUtil;
import org.orecruncher.lib.chunk.IBlockAccessEx;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Modeled after WorldClient::doVoidFogParticles() which handles the random
 * block update client side as well as barrier particles.
 *
 * The routine iterates 667 times. During each iteration it creates particles up
 * to a max of 16 blocks, and then up to a max of 32 blocks. There is some
 * overlap with the 16 block range when generating the 32 block version, but
 * since the iteration has been reduce to 667 (from 1000 in MC 1.7.10) it should
 * compensate.
 */
@SideOnly(Side.CLIENT)
public class RandomBlockEffectScanner extends RandomScanner {

	private static final int ITERATION_COUNT = 667;

	public static final int NEAR_RANGE = 16;
	public static final int FAR_RANGE = 32;

	// What the samplers find this tick, by distance from the player, while /dsprofile records (RandomBlockSamples):
	// both samplers count into it. Null while nothing records; the client thread only
	@Nullable
	private static int[] counts;
	private static BlockPos center = BlockPos.ORIGIN;

	/**
	 * Starts a tick's counts, if a recording wants them
	 */
	public static void beginCounts(@Nullable final int[] counts, @Nonnull final BlockPos center) {
		RandomBlockEffectScanner.counts = counts;
		RandomBlockEffectScanner.center = center;
	}

	private static void count(@Nonnull final BlockPos pos, final int kind, final int amount) {
		final int[] c = counts;
		if (c != null && amount != 0)
			c[RandomBlockSamples.index(pos, center, kind)] += amount;
	}

	public RandomBlockEffectScanner(@Nonnull final ScanLocus locus, final int range) {
		super(locus, "RandomBlockScanner: " + range, range, ITERATION_COUNT);
		setLogger(ModBase.log());
	}

	/**
	 * Whether a sampled block may start its effects under the Particles option, as the 26.x line has it: all of them at
	 * All, about two in three at Decreased, none at Minimal. The effects spawn their particles straight into the
	 * particle manager, which skips the option; sounds aren't affected.
	 *
	 * @param particleSetting the option: 0 All, 1 Decreased, 2 Minimal
	 */
	static boolean startsEffects(final int particleSetting, @Nonnull final Random rand) {
		if (particleSetting >= 2)
			return false;
		return particleSetting != 1 || rand.nextInt(3) != 0;
	}

	/**
	 * How many blocks a tick it samples
	 */
	public int samplesPerTick() {
		return this.blocksPerTick;
	}

	@Override
	@Nonnull
	protected BlockPos nextPos(@Nonnull final BlockPos.MutableBlockPos workingPos, @Nonnull final Random rand) {
		final BlockPos pos = super.nextPos(workingPos, rand);
		if (counts != null)
			count(pos, RandomBlockSamples.SAMPLES, 1);
		return pos;
	}

	/**
	 * A block sampled elsewhere (the game's random display tick, VanillaDisplayTicks), as one of its own samples
	 */
	void scan(@Nonnull final IBlockState state, @Nonnull final BlockPos pos) {
		if (counts != null)
			count(pos, RandomBlockSamples.SAMPLES, 1);
		if (interestingBlock(state))
			blockScan(state, pos, this.random);
	}

	@Override
	protected boolean interestingBlock(@Nonnull final IBlockState state) {
		return BlockStateUtil.getStateData(state).hasSoundsOrEffects();
	}

	@Override
	public void blockScan(@Nonnull final IBlockState state, @Nonnull final BlockPos pos, @Nonnull final Random rand) {
		final IBlockAccessEx provider = this.locus.getWorld();
		final BlockStateData profile = BlockStateUtil.getStateData(state);
		final BlockEffect[] effects = profile.getEffects();
		final boolean counting = counts != null;
		if (counting && effects != BlockStateData.NO_EFFECTS)
			count(pos, RandomBlockSamples.EFFECT_BLOCKS, 1);
		if (effects != BlockStateData.NO_EFFECTS && startsEffects(Minecraft.getMinecraft().gameSettings.particleSetting, rand)) {
			final int systems = counting ? ParticleSystemHandler.systemsAdded() : 0;
			final int particles = counting ? RandomBlockSamples.particlesAdded() : 0;
			for (final BlockEffect be : effects) {
				if (be.canTrigger(provider, state, pos, rand))
					be.doEffect(provider, state, pos, rand);
			}
			if (counting) {
				count(pos, RandomBlockSamples.STARTS, ParticleSystemHandler.systemsAdded() - systems);
				count(pos, RandomBlockSamples.PARTICLES, RandomBlockSamples.particlesAdded() - particles);
			}
		}

		final SoundEffect sound = profile.getSoundToPlay(rand);
		if (sound != null) {
			sound.doEffect(provider, state, pos, rand);
			if (counting)
				count(pos, RandomBlockSamples.SOUNDS, 1);
		}
	}

}
