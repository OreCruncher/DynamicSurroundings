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

package org.orecruncher.dsurround.client.fx;

import java.util.Random;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.client.fx.particle.system.ParticleJet;
import org.orecruncher.dsurround.client.fx.particle.system.ParticleWaterSplash;
import org.orecruncher.dsurround.client.fx.particle.system.ParticleWaterStep;
import org.orecruncher.lib.chunk.IBlockAccessEx;

import net.minecraft.block.BlockLiquid;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * A waterfall's splash where falling water lands (see {@link WaterfallColumn}): a {@link ParticleWaterSplash}, as
 * strong as the drop is high, whose sound {@link org.orecruncher.dsurround.client.fx.particle.system.WaterfallSounds}
 * plays.
 */
@SideOnly(Side.CLIENT)
public class WaterSplashJetEffect extends JetEffect {

	public WaterSplashJetEffect(final int chance) {
		super(chance);
	}

	@Override
	@Nonnull
	public BlockEffectType getEffectType() {
		return BlockEffectType.SPLASH_JET;
	}

	public static boolean isValidSpawnBlock(final IBlockAccessEx provider, final BlockPos pos) {
		return WaterfallColumn.isLandingSite(provider, pos);
	}

	/**
	 * Where water drops a single block, with Water Froth on: a step's froth, as the 26.x line has
	 */
	static boolean isFrothingStep(final IBlockAccessEx provider, final BlockPos pos) {
		return ModOptions.waterfallOptions.enableFroth && WaterfallColumn.isStep(provider, pos);
	}

	@Override
	public boolean canTrigger(@Nonnull final IBlockAccessEx provider, @Nonnull final IBlockState state,
			@Nonnull final BlockPos pos, @Nonnull final Random random) {
		return (WaterfallColumn.isLandingSite(provider, pos) || isFrothingStep(provider, pos))
				&& super.canTrigger(provider, state, pos, random);
	}

	@Override
	public void doEffect(@Nonnull final IBlockAccessEx provider, @Nonnull final IBlockState state,
			@Nonnull final BlockPos pos, @Nonnull final Random random) {
		final int strength = WaterfallColumn.strength(provider, pos);
		if (strength > 0) {
			final float height = BlockLiquid.getLiquidHeightPercent(state.getBlock().getMetaFromState(state)) + 0.1F;
			final double y = height + pos.getY();
			final ParticleJet effect = new ParticleWaterSplash(strength, provider.getWorld(), pos, pos.getX() + 0.5D, y,
					pos.getZ() + 0.5D);
			addEffect(pos, effect);
		} else if (isFrothingStep(provider, pos)) {
			addEffect(pos, new ParticleWaterStep(provider.getWorld(), pos));
		}
	}
}
