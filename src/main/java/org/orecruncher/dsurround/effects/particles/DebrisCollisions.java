// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/particles/DebrisCollisions.java @ 9c8a959433

package org.orecruncher.dsurround.effects.particles;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

import java.util.List;

/**
 * Moving wind debris and tumbleweeds through the world, stopped by blocks: the game's collisions, but only where there
 * may be something to run into. They do their own, as the game's particles stop their sideways motion for good when
 * it is stopped once, and a piece lands and then slides on.
 */
final class DebrisCollisions {

    private DebrisCollisions() {
    }

    /**
     * How far a box can move of the way asked, into {@code out} as x, y, z
     */
    static void collide(World level, AxisAlignedBB box, double dx, double dy, double dz, BlockPos.MutableBlockPos probe, double[] out) {
        // Most of the way is through air, where there is nothing to run into
        if (clearOfBlocks(level, box, dx, dy, dz, probe)) {
            out[0] = dx;
            out[1] = dy;
            out[2] = dz;
            return;
        }
        // As the game's Particle.move: up or down first, then along x, then z
        List<AxisAlignedBB> list = level.getCollisionBoxes(null, box.expand(dx, dy, dz));
        double y = dy;
        for (AxisAlignedBB other : list)
            y = other.calculateYOffset(box, y);
        box = box.offset(0D, y, 0D);
        double x = dx;
        for (AxisAlignedBB other : list)
            x = other.calculateXOffset(box, x);
        box = box.offset(x, 0D, 0D);
        double z = dz;
        for (AxisAlignedBB other : list)
            z = other.calculateZOffset(box, z);
        out[0] = x;
        out[1] = y;
        out[2] = z;
    }

    /**
     * Whether every block the box passes through on its way is air or a liquid, and none under them reaches up into
     * it (a fence, a wall): nothing it could run into
     */
    static boolean clearOfBlocks(World level, AxisAlignedBB box, double dx, double dy, double dz, BlockPos.MutableBlockPos probe) {
        int x0 = MathHelper.floor(Math.min(box.minX, box.minX + dx) - 1.0E-7D);
        int x1 = MathHelper.floor(Math.max(box.maxX, box.maxX + dx) + 1.0E-7D);
        int y0 = MathHelper.floor(Math.min(box.minY, box.minY + dy) - 1.0E-7D);
        int y1 = MathHelper.floor(Math.max(box.maxY, box.maxY + dy) + 1.0E-7D);
        int z0 = MathHelper.floor(Math.min(box.minZ, box.minZ + dz) - 1.0E-7D);
        int z1 = MathHelper.floor(Math.max(box.maxZ, box.maxZ + dz) + 1.0E-7D);
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) {
                IBlockState below = level.getBlockState(probe.setPos(x, y0 - 1, z));
                if (below.getMaterial() != Material.AIR) {
                    AxisAlignedBB shape = below.getCollisionBoundingBox(level, probe);
                    if (shape != null && shape.maxY > 1D)
                        return false;
                }
                for (int y = y0; y <= y1; y++)
                    if (!passable(level.getBlockState(probe.setPos(x, y, z))))
                        return false;
            }
        return true;
    }

    private static boolean passable(IBlockState state) {
        Material material = state.getMaterial();
        return material == Material.AIR || material.isLiquid();
    }
}
