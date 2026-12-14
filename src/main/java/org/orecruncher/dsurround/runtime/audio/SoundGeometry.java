// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/runtime/audio/SoundGeometry.java @ e103e95e2c

package org.orecruncher.dsurround.runtime.audio;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;

/**
 * Where a sound is treated as coming from, for ray tracing.
 */
final class SoundGeometry {

    /**
     * How far a sound in a solid block or fluid is moved towards the player.
     */
    static final double OFFSET = 0.876D;

    private SoundGeometry() {
    }

    /**
     * A sound inside a solid block or a fluid is moved most of a block towards the player. Otherwise the position
     * is unchanged.
     */
    static Vec3d offsetPositionIfNeeded(final IBlockAccess world, final Vec3d origin, final Vec3d target) {
        if (shouldOffset(world, new BlockPos(origin))) {
            var normal = target.subtract(origin).normalize();
            return origin.addVector(normal.x * OFFSET, normal.y * OFFSET, normal.z * OFFSET);
        }
        return origin;
    }

    /**
     * Whether a sound at this block should be moved before tracing: rays starting inside it would hit it at once.
     * <ul>
     *   <li>A solid block (one with a collision shape) would muffle the sound it contains.</li>
     *   <li>A fluid is a surface to the rays (they trace fluids), so a ray starting inside one hits it at its own
     *       start: every reverb ray bounces in place and no ray reaches the player. Waterfall sounds are placed in
     *       the water. Waterlogged blocks count too.</li>
     * </ul>
     * Air of any kind (cave air included), plants, torches and the like are neither, so a sound in them stays put.
     */
    static boolean shouldOffset(final IBlockAccess world, final BlockPos pos) {
        // 1.12.2's fluids are blocks; solid is having a collision box, as 26.x's BlockCompat.isSolid
        final IBlockState state = world.getBlockState(pos);
        if (state.getMaterial().isLiquid())
            return true;
        // A flat box is none (1.12.2 gives a single snow layer one; 26.x gives it no collision)
        final AxisAlignedBB box = state.getCollisionBoundingBox(world, pos);
        return box != null && box != Block.NULL_AABB && box.maxY > box.minY;
    }
}
