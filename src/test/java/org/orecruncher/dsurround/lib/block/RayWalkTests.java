// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.lib.block;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.Biome;

public class RayWalkTests {

    static {
        Bootstrap.register();
    }

    /**
     * Blocks set one by one, air elsewhere (the enhanced sounds' tests use it too)
     */
    public static final class World implements IBlockAccess {
        private final Map<BlockPos, IBlockState> blocks = new HashMap<>();

        public World set(final int x, final int y, final int z, @Nonnull final IBlockState state) {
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

    private static final RayWalk.SectionTest NEVER_AIR = (x, y, z) -> false;

    @Test
    public void clipThroughAirMisses() {
        assertNull(RayWalk.clip(new World(), new Vec3d(0.5, 64.5, 0.5), new Vec3d(20.5, 70.5, -3.5), NEVER_AIR, null));
    }

    @Test
    public void clipHitsTheFirstBlockOnItsNearFace() {
        final World world = new World().set(5, 64, 0, Blocks.STONE.getDefaultState()).set(8, 64, 0,
                Blocks.STONE.getDefaultState());
        final RayTraceResult hit = RayWalk.clip(world, new Vec3d(0.5, 64.5, 0.5), new Vec3d(10.5, 64.5, 0.5), NEVER_AIR,
                null);
        assertNotNull(hit);
        assertEquals(new BlockPos(5, 64, 0), hit.getBlockPos());
        assertEquals(EnumFacing.WEST, hit.sideHit);
        assertEquals(5D, hit.hitVec.x, 1e-6);
    }

    @Test
    public void clipFollowsADiagonalThroughEveryBlock() {
        // A block only grazed on the diagonal's way: the walk visits each block the line passes through
        final World world = new World().set(3, 3, 2, Blocks.STONE.getDefaultState());
        final RayTraceResult hit = RayWalk.clip(world, new Vec3d(0.2, 0.5, 0.5), new Vec3d(6.2, 6.5, 3.5), NEVER_AIR,
                null);
        assertNotNull(hit);
        assertEquals(new BlockPos(3, 3, 2), hit.getBlockPos());
    }

    @Test
    public void clipStartingInsideABlockHitsAtItsStart() {
        // A sound in water: its rays meet the water at once
        final World world = new World().set(0, 64, 0, water(0)).set(0, 65, 0, water(0));
        final Vec3d from = new Vec3d(0.5, 64.5, 0.5);
        final RayTraceResult hit = RayWalk.clip(world, from, new Vec3d(10.5, 64.5, 0.5), NEVER_AIR, null);
        assertNotNull(hit);
        assertEquals(BlockPos.ORIGIN.up(64), hit.getBlockPos());
        assertTrue(hit.hitVec.distanceTo(from) < 0.1);
    }

    @Test
    public void clipPassesBlocksWithoutCollision() {
        final World world = new World().set(2, 64, 0, Blocks.TALLGRASS.getDefaultState()).set(3, 64, 0,
                Blocks.TORCH.getDefaultState());
        assertNull(RayWalk.clip(world, new Vec3d(0.5, 64.5, 0.5), new Vec3d(10.5, 64.5, 0.5), NEVER_AIR, null));
    }

    @Test
    public void clipSkipsSectionsHoldingOnlyAir() {
        // A section said to hold only air isn't read: the stone in it isn't met, and few blocks are looked at
        final World world = new World().set(40, 64, 0, Blocks.STONE.getDefaultState());
        final RayWalk.Counts counts = new RayWalk.Counts();
        assertNull(RayWalk.clip(world, new Vec3d(0.5, 64.5, 0.5), new Vec3d(60.5, 64.5, 0.5), (x, y, z) -> true,
                counts));
        assertTrue(counts.blocks() < 10, "blocks looked at: " + counts.blocks());

        final RayWalk.Counts all = new RayWalk.Counts();
        assertNotNull(RayWalk.clip(world, new Vec3d(0.5, 64.5, 0.5), new Vec3d(60.5, 64.5, 0.5), NEVER_AIR, all));
        assertTrue(all.blocks() >= 40, "blocks looked at: " + all.blocks());
    }
}
