// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/runtime/audio/SoundGeometryTests.java @ e103e95e2c

package org.orecruncher.dsurround.runtime.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.lib.block.RayWalk;
import org.orecruncher.dsurround.lib.block.RayWalkTests;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;

/**
 * The 26.x line's SoundGeometryTests, on 1.12.2's blocks (no cave air, waterlogging or seagrass here)
 */
public class SoundGeometryTests {

    static {
        Bootstrap.register();
    }

    private static final BlockPos POS = new BlockPos(0, 64, 0);

    private static RayWalkTests.World worldWith(IBlockState state) {
        return new RayWalkTests.World().set(POS.getX(), POS.getY(), POS.getZ(), state);
    }

    private static boolean offsets(Block block) {
        return SoundGeometry.shouldOffset(worldWith(block.getDefaultState()), POS);
    }

    @Test
    void openBlocksDoNotMoveTheSound() {
        assertFalse(offsets(Blocks.AIR));
        assertFalse(offsets(Blocks.TALLGRASS));
        assertFalse(offsets(Blocks.TORCH));
        assertFalse(offsets(Blocks.SNOW_LAYER), "a single snow layer has no collision");
    }

    @Test
    void solidBlocksMoveTheSound() {
        assertTrue(offsets(Blocks.STONE));
        assertTrue(offsets(Blocks.WOODEN_SLAB));
        assertTrue(offsets(Blocks.GLASS));
    }

    @Test
    void fluidsMoveTheSound() {
        // Regression (26.x): after the change to solid blocks only, sounds in water (waterfalls) stayed inside it
        assertTrue(offsets(Blocks.WATER));
        assertTrue(offsets(Blocks.FLOWING_WATER));
        assertTrue(offsets(Blocks.LAVA));
    }

    @Test
    void soundMovesTowardsTheTarget() {
        Vec3d origin = new Vec3d(0.5, 64.5, 0.5);
        Vec3d target = new Vec3d(10.5, 64.5, 0.5);

        Vec3d moved = SoundGeometry.offsetPositionIfNeeded(worldWith(Blocks.WATER.getDefaultState()), origin, target);

        assertEquals(0.5 + SoundGeometry.OFFSET, moved.x, 1.0E-9);
        assertEquals(64.5, moved.y, 1.0E-9);
        assertEquals(0.5, moved.z, 1.0E-9);
    }

    @Test
    void soundInAirStaysPut() {
        Vec3d origin = new Vec3d(0.5, 64.5, 0.5);

        Vec3d result = SoundGeometry.offsetPositionIfNeeded(worldWith(Blocks.AIR.getDefaultState()), origin, new Vec3d(10, 64, 0));

        assertSame(origin, result);
    }

    @Test
    void rayFromInsideWaterHitsAtItsStartButNotOnceMovedOut() {
        // Why fluids count: the sound's rays trace fluids, so one starting in water hits the water immediately
        RayWalkTests.World world = worldWith(Blocks.WATER.getDefaultState()).set(0, 65, 0, Blocks.WATER.getDefaultState());
        Vec3d inWater = new Vec3d(0.5, 64.5, 0.5);
        Vec3d player = new Vec3d(10.5, 64.5, 0.5);

        RayTraceResult fromWater = RayWalk.clip(world, inWater, player, (x, y, z) -> false, null);
        assertNotNull(fromWater);
        assertTrue(fromWater.hitVec.distanceTo(inWater) < 0.1, "hit at its own start");

        Vec3d moved = SoundGeometry.offsetPositionIfNeeded(world, inWater, player);
        assertNull(RayWalk.clip(world, moved, player, (x, y, z) -> false, null), "reaches the player once moved out");
    }
}
