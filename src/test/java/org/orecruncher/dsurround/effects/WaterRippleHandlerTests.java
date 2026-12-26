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

package org.orecruncher.dsurround.effects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.HashMap;
import java.util.Map;
import java.util.OptionalDouble;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.junit.jupiter.api.Test;

import net.minecraft.block.BlockLiquid;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Biomes;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.Biome;

/**
 * Where rings go on the water (WaterRippleHandler.stillSurface), in 1.12.2's blocks: the surface of still water, from
 * a point in it or just above it. A small world of real blocks; anything not set is air.
 */
public class WaterRippleHandlerTests {

	static {
		Bootstrap.register();
	}

	private static final int Y = 62;
	private static final double SURFACE = Y + 8D / 9D;

	private static IBlockState water(final int level) {
		return Blocks.WATER.getDefaultState().withProperty(BlockLiquid.LEVEL, level);
	}

	private static final class World implements IBlockAccess {
		private final Map<BlockPos, IBlockState> blocks = new HashMap<>();

		World set(final int x, final int y, final int z, @Nonnull final IBlockState state) {
			this.blocks.put(new BlockPos(x, y, z), state);
			return this;
		}

		OptionalDouble surface(final double y) {
			return WaterRippleHandler.stillSurface(this, 0.5D, y, 0.5D);
		}

		@Override
		@Nonnull
		public IBlockState getBlockState(@Nonnull final BlockPos pos) {
			final IBlockState state = this.blocks.get(pos);
			return state != null ? state : Blocks.AIR.getDefaultState();
		}

		@Override
		public boolean isAirBlock(@Nonnull final BlockPos pos) {
			return getBlockState(pos).getBlock() == Blocks.AIR;
		}

		@Override
		@Nullable
		public TileEntity getTileEntity(@Nonnull final BlockPos pos) {
			return null;
		}

		@Override
		public int getCombinedLight(@Nonnull final BlockPos pos, final int lightValue) {
			return 0;
		}

		@Override
		@Nonnull
		public Biome getBiome(@Nonnull final BlockPos pos) {
			return Biomes.PLAINS;
		}

		@Override
		public int getStrongPower(@Nonnull final BlockPos pos, @Nonnull final EnumFacing direction) {
			return 0;
		}

		@Override
		@Nonnull
		public WorldType getWorldType() {
			return WorldType.DEFAULT;
		}

		@Override
		public boolean isSideSolid(@Nonnull final BlockPos pos, @Nonnull final EnumFacing side, final boolean _default) {
			return getBlockState(pos).isSideSolid(this, pos, side);
		}
	}

	@Test
	void stillWaterIsFoundFromInItOrJustAbove() {
		final World world = new World().set(0, Y, 0, water(0));
		assertEquals(SURFACE, world.surface(Y + 0.5D).getAsDouble(), 1e-6, "in it");
		assertEquals(SURFACE, world.surface(Y + 1.2D).getAsDouble(), 1e-6, "just above it");
	}

	@Test
	void deepWaterIsFoundFromBelowItsSurface() {
		// A swimmer a couple of blocks down: the surface is found above
		final World world = new World().set(0, Y - 2, 0, water(0)).set(0, Y - 1, 0, water(0)).set(0, Y, 0, water(0));
		assertEquals(SURFACE, world.surface(Y - 1.5D).getAsDouble(), 1e-6);
	}

	@Test
	void noRingOnFlowingWater() {
		final World world = new World().set(0, Y, 0, water(2));
		assertFalse(world.surface(Y + 0.5D).isPresent());
	}

	@Test
	void noRingWithoutWater() {
		final World world = new World().set(0, Y, 0, Blocks.STONE.getDefaultState());
		assertFalse(world.surface(Y + 0.5D).isPresent(), "stone");
		assertFalse(new World().surface(Y + 0.5D).isPresent(), "air");
	}
}
