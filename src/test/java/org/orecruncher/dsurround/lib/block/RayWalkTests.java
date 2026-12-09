// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.lib.block;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.Biome;

public class RayWalkTests {

    static {
        Bootstrap.register();
    }

    private static final class World implements IBlockAccess {
        private final Map<BlockPos, IBlockState> blocks = new HashMap<>();

        World set(final int x, final int y, final int z, @Nonnull final IBlockState state) {
            this.blocks.put(new BlockPos(x, y, z), state);
            return this;
        }

        @Override
        @Nonnull
        public IBlockState getBlockState(@Nonnull final BlockPos pos) {
            final IBlockState state = this.blocks.get(pos.toImmutable());
            return state == null ? Blocks.AIR.getDefaultState() : state;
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
        public boolean isAirBlock(@Nonnull final BlockPos pos) {
            return getBlockState(pos).getBlock() == Blocks.AIR;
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

    private static IBlockState water(final int level) {
        return Blocks.FLOWING_WATER.getDefaultState().withProperty(BlockLiquid.LEVEL, level);
    }

    @Test
    public void stillWaterOpenAboveStopsAtItsSurface() {
        final World world = new World().set(0, 0, 0, water(0));
        assertEquals(8D / 9D, RayWalk.shapeOf(world, BlockPos.ORIGIN).maxY, 1e-6);
    }

    @Test
    public void fallingWaterUnderMoreFillsItsBlock() {
        // A waterfall's column: a drop blown into it can't pass through the top of each block
        final World world = new World().set(0, 0, 0, water(8)).set(0, 1, 0, water(8));
        assertEquals(1D, RayWalk.shapeOf(world, BlockPos.ORIGIN).maxY, 1e-6);
    }

    @Test
    public void aSourceUnderWaterFillsItsBlock() {
        final World world = new World().set(0, 0, 0, water(0)).set(0, 1, 0, water(0));
        assertEquals(1D, RayWalk.shapeOf(world, BlockPos.ORIGIN).maxY, 1e-6);
    }
}
