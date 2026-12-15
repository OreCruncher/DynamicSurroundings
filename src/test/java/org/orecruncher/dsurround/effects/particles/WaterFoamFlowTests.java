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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;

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
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.Biome;

/**
 * Foam's water in 1.12.2's blocks: the surface's height and the current (the rest of WaterFoamTests is the 26.x
 * line's). A small world of real blocks, at the height of a river; anything not set is air.
 */
public class WaterFoamFlowTests {

	static {
		Bootstrap.register();
	}

	// A river's height: the surface must come out within the block, whatever its y
	private static final int Y = 70;

	private static IBlockState water(final int level) {
		return Blocks.FLOWING_WATER.getDefaultState().withProperty(BlockLiquid.LEVEL, level);
	}

	private static final class World implements IBlockAccess {
		private final Map<BlockPos, IBlockState> blocks = new HashMap<>();

		World set(final int x, final int y, final int z, @Nonnull final IBlockState state) {
			this.blocks.put(new BlockPos(x, y, z), state);
			return this;
		}

		double height(final int x, final int y, final int z) {
			final BlockPos pos = new BlockPos(x, y, z);
			return WaterSurface.fluidHeight(this, pos, getBlockState(pos));
		}

		Vec3d flow(final int x, final int y, final int z) {
			final BlockPos pos = new BlockPos(x, y, z);
			return WaterSurface.flow(this, pos, getBlockState(pos));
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
	void theSurfaceIsItsHeightInTheBlock() {
		final World world = new World().set(0, Y, 0, water(0)).set(1, Y, 0, water(1)).set(2, Y, 0, water(7));
		// A still surface at 8/9 of the block, flowing water lower the further it has run
		assertEquals(8D / 9D, world.height(0, Y, 0), 1E-6);
		assertEquals(7D / 9D, world.height(1, Y, 0), 1E-6);
		assertEquals(1D / 9D, world.height(2, Y, 0), 1E-6);
	}

	@Test
	void waterUnderWaterIsFull() {
		final World world = new World().set(0, Y, 0, water(0)).set(0, Y + 1, 0, water(0));
		assertEquals(1D, world.height(0, Y, 0), 1E-6);
	}

	@Test
	void noSurfaceWithoutWater() {
		final World world = new World().set(0, Y, 0, Blocks.STONE.getDefaultState())
				.set(1, Y, 0, Blocks.LAVA.getDefaultState());
		assertTrue(Double.isNaN(world.height(0, Y, 0)), "stone");
		assertTrue(Double.isNaN(world.height(1, Y, 0)), "lava");
		assertTrue(Double.isNaN(world.height(2, Y, 0)), "air");
	}

	@Test
	void theCurrentRunsAwayFromTheSource() {
		// A source with water running east from it, over stone
		final World world = new World();
		for (int x = -1; x <= 4; x++)
			for (int z = -1; z <= 1; z++)
				world.set(x, Y - 1, z, Blocks.STONE.getDefaultState());
		world.set(0, Y, 0, water(0)).set(1, Y, 0, water(1)).set(2, Y, 0, water(2)).set(3, Y, 0, water(3));
		final Vec3d flow = world.flow(2, Y, 0);
		assertEquals(1D, flow.x, 1E-3, "east: " + flow);
		assertEquals(0D, flow.z, 1E-3, "east: " + flow);
	}

	@Test
	void stillWaterHasNoCurrent() {
		final World world = new World();
		for (int x = -2; x <= 2; x++)
			for (int z = -2; z <= 2; z++)
				world.set(x, Y - 1, z, Blocks.STONE.getDefaultState()).set(x, Y, z, water(0));
		final Vec3d flow = world.flow(0, Y, 0);
		assertEquals(0D, flow.lengthSquared(), 1E-9, "still: " + flow);
	}

	// ---- The surface as 1.12.2 draws it

	private static WaterSurface.Surface surface(final World world, final int x, final int y, final int z) {
		final BlockPos pos = new BlockPos(x, y, z);
		return WaterSurface.surface(world, pos, world.getBlockState(pos), 0L);
	}

	@Test
	void aStillPoolIsLevelAtEightNinths() {
		final World world = new World();
		for (int x = -2; x <= 2; x++)
			for (int z = -2; z <= 2; z++)
				world.set(x, Y - 1, z, Blocks.STONE.getDefaultState()).set(x, Y, z, water(0));
		final WaterSurface.Surface s = surface(world, 0, Y, 0);
		// Vanilla works the corners out in floats
		assertEquals(Y + 8D / 9D, s.heightAt(0.5D, 0.5D), 1E-5);
		assertEquals(0D, s.slopeXAt(0.3D), 1E-6);
		assertEquals(0D, s.slopeZAt(0.7D), 1E-6);
	}

	@Test
	void aCornerUnderWaterIsFull() {
		final World world = new World().set(0, Y, 0, water(0)).set(0, Y + 1, 0, water(0));
		assertEquals(1F, WaterSurface.drawnCorner(world, new BlockPos(0, Y, 0)), 1E-6);
	}

	@Test
	void anEdgeBesideAirIsLowerThanBesideStone() {
		// A source with stone on its west side and air on its east: vanilla draws the east corners lower
		final World world = new World().set(0, Y, 0, water(0)).set(-1, Y, 0, Blocks.STONE.getDefaultState())
				.set(-1, Y, 1, Blocks.STONE.getDefaultState()).set(-1, Y, -1, Blocks.STONE.getDefaultState());
		final WaterSurface.Surface s = surface(world, 0, Y, 0);
		assertTrue(s.heightAt(1D, 0.5D) < s.heightAt(0D, 0.5D), "east " + s.heightAt(1D, 0.5D) + ", west " + s.heightAt(0D, 0.5D));
		assertTrue(s.slopeXAt(0.5D) < 0D, "falls toward the air");
	}

	@Test
	void theSurfaceRunsDownhillWithTheCurrent() {
		// A source with water running east from it, a block wide in a channel of stone
		final World world = new World();
		for (int x = -1; x <= 5; x++) {
			world.set(x, Y - 1, 0, Blocks.STONE.getDefaultState());
			world.set(x, Y, -1, Blocks.STONE.getDefaultState()).set(x, Y, 1, Blocks.STONE.getDefaultState());
		}
		world.set(-1, Y, 0, Blocks.STONE.getDefaultState());
		world.set(0, Y, 0, water(0)).set(1, Y, 0, water(1)).set(2, Y, 0, water(2)).set(3, Y, 0, water(3)).set(4, Y, 0, water(4));
		final WaterSurface.Surface s = surface(world, 2, Y, 0);
		assertTrue(s.slopeXAt(0.5D) < 0D, "east is downhill: " + s.slopeXAt(0.5D));
		assertEquals(0D, s.slopeZAt(0.5D), 1E-6, "level across the channel");
		// Between the blocks' own heights either side
		assertTrue(s.heightAt(0.5D, 0.5D) < Y + 8D / 9D && s.heightAt(0.5D, 0.5D) > Y + 4D / 9D);
	}

	/**
	 * What vanilla's BlockLiquid.getSlopeAngle gives for a flow (x, z): its angle less a quarter turn
	 */
	private static float slopeAngle(final double x, final double z) {
		return (float) Math.atan2(z, x) - (float) (Math.PI / 2D);
	}

	@Test
	void theFlowComesBackFromVanillasSlopeAngle() {
		final double[][] flows = { { 1, 0 }, { 0, 1 }, { -1, 0 }, { 0, -1 }, { 0.6, 0.8 }, { -0.8, 0.6 }, { 0.28, -0.96 } };
		for (final double[] flow : flows) {
			final Vec3d back = WaterSurface.fromSlopeAngle(slopeAngle(flow[0], flow[1]));
			// Mth's sine table is good to about 1e-4
			assertEquals(flow[0], back.x, 1E-3, "x of " + flow[0] + ", " + flow[1]);
			assertEquals(0D, back.y);
			assertEquals(flow[1], back.z, 1E-3, "z of " + flow[0] + ", " + flow[1]);
		}
	}
}
