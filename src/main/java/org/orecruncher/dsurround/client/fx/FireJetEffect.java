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

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/blocks/producers/FlameJetProducer.java @ 4924dfd187

package org.orecruncher.dsurround.client.fx;

import java.util.Random;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.client.fx.particle.system.ParticleFireJet;
import org.orecruncher.dsurround.client.fx.particle.system.ParticleJet;
import org.orecruncher.lib.chunk.IBlockAccessEx;

import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.IFluidBlock;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Starts flame jets ({@link ParticleFireJet}), as the 26.x line's producer: over lava, as strong as the lava is deep;
 * over any other block the configs give the effect (nether wart), from the top of its shape, stronger over a full block
 * than a small one. Only with open air above.
 */
@SideOnly(Side.CLIENT)
public class FireJetEffect extends JetEffect {

	public FireJetEffect(final int chance) {
		super(chance);
	}

	@Override
	@Nonnull
	public BlockEffectType getEffectType() {
		return BlockEffectType.FIRE_JET;
	}

	@Override
	public boolean canTrigger(@Nonnull final IBlockAccessEx provider, @Nonnull final IBlockState state,
			@Nonnull final BlockPos pos, @Nonnull final Random random) {
		return provider.isAirBlock(pos.up()) && super.canTrigger(provider, state, pos, random);
	}

	/**
	 * The top of a liquid: vanilla's from its level, a Forge fluid's from how full it is (vanilla's level property isn't
	 * one of its states, and asking for it threw)
	 */
	private static float liquidTop(@Nonnull final IBlockAccessEx provider, @Nonnull final IBlockState state,
			@Nonnull final BlockPos pos) {
		if (state.getBlock() instanceof BlockLiquid)
			return BlockLiquid.getLiquidHeight(state, provider, pos);
		if (state.getBlock() instanceof IFluidBlock)
			return pos.getY() + Math.min(1F, Math.abs(((IFluidBlock) state.getBlock()).getFilledPercentage(provider.getWorld(), pos)));
		return pos.getY() + 1F;
	}

	@Override
	public void doEffect(@Nonnull final IBlockAccessEx provider, @Nonnull final IBlockState state,
			@Nonnull final BlockPos pos, @Nonnull final Random random) {
		final int blockCount;
		final float spawnHeight;
		final boolean isNonLiquidBlock;

		if (state.getMaterial().isLiquid()) {
			blockCount = countBlocks(provider, pos, s -> s.getMaterial() == Material.LAVA, -1);
			if (blockCount <= 0)
				return;
			spawnHeight = liquidTop(provider, state, pos) + 0.1F;
			isNonLiquidBlock = false;
		} else {
			final AxisAlignedBB box = state.getBoundingBox(provider, pos);
			if (box == Block.NULL_AABB || box.maxY <= 0D)
				return;
			spawnHeight = (float) (pos.getY() + box.maxY);
			isNonLiquidBlock = true;
			blockCount = state.isSideSolid(provider, pos, EnumFacing.UP) ? 2 : 1;
		}

		if (blockCount > 0) {
			final ParticleJet effect = new ParticleFireJet(blockCount, provider.getWorld(), pos.getX() + 0.5D,
					spawnHeight, pos.getZ() + 0.5D, isNonLiquidBlock);
			addEffect(pos, effect);
		}
	}
}
