// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/lib/block/RayWalk.java @ e103e95e2c

package org.orecruncher.dsurround.lib.block;

import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import org.orecruncher.dsurround.lib.mc.Mth;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Follows a line through the blocks to the first thing in its way: a block's collision box, or a fluid's surface, as
 * the 26.x line's clip with a collider and any fluid. 1.12.2's own ray trace is on {@code World} only, and tests have a
 * fake block access. Blocks are walked in the order the line enters them, so the first box met is the nearest (a fence
 * or wall's box, taller than its block, can be met late).
 * <p>
 * {@link #clip} is 26.x's ray from one point to another, for the enhanced sounds' traces: where the ray is in a
 * section (16 by 16 by 16 blocks) that holds only air, nothing is read; air stops no ray, and reading every block of
 * open sky was most of a reverb ray's time, as each goes out a long way. Its blocks are tested as {@link #trace}'s
 * (the collision box, a fluid to its surface), as 26.x's sounds trace a collider with any fluid; 26.x's occlusion
 * traces the visual shape, which for nearly every block is the collision shape, so both use this.
 */
public final class RayWalk {

    /**
     * Whether a section, by its section coordinates, holds only air
     */
    @FunctionalInterface
    public interface SectionTest {
        boolean holdsOnlyAir(int sectionX, int sectionY, int sectionZ);
    }

    /**
     * What one thread's rays did, added up until read: rays walked, and blocks tested (state and shape asked for). Not
     * thread safe: one per thread, as the view it is counted for.
     */
    public static final class Counts {
        private long rays;
        private long blocks;

        public long rays() {
            return this.rays;
        }

        public long blocks() {
            return this.blocks;
        }
    }

    private RayWalk() {
    }

    /**
     * The first block or fluid a ray from {@code from} to {@code to} meets, as 26.x's clip finds it, or null if none.
     * A ray starting inside a block's box meets it just past its start (26.x's: a box containing the start is hit
     * there), so an occlusion walk stepping a block at a time counts the block it is in.
     */
    @Nullable
    public static RayTraceResult clip(@Nonnull final IBlockAccess blocks, @Nonnull final Vec3d from,
            @Nonnull final Vec3d to, @Nonnull final SectionTest air, @Nullable final Counts counts) {
        if (counts != null)
            counts.rays++;
        if (from.equals(to))
            return null;

        // Both ends pulled in a hair, as vanilla's: a ray starting on a block's face is in the block it faces
        final double endX = Mth.lerp(-1.0E-7D, to.x, from.x);
        final double endY = Mth.lerp(-1.0E-7D, to.y, from.y);
        final double endZ = Mth.lerp(-1.0E-7D, to.z, from.z);
        final double startX = Mth.lerp(-1.0E-7D, from.x, to.x);
        final double startY = Mth.lerp(-1.0E-7D, from.y, to.y);
        final double startZ = Mth.lerp(-1.0E-7D, from.z, to.z);
        int x = Mth.floor(startX);
        int y = Mth.floor(startY);
        int z = Mth.floor(startZ);
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, y, z);

        // The section in hand, and whether it holds only air
        int sectionX = x >> 4;
        int sectionY = y >> 4;
        int sectionZ = z >> 4;
        boolean empty = air.holdsOnlyAir(sectionX, sectionY, sectionZ);

        if (!empty) {
            final RayTraceResult hit = test(blocks, from, to, pos, counts);
            if (hit != null)
                return hit;
        }

        final double dx = endX - startX;
        final double dy = endY - startY;
        final double dz = endZ - startZ;
        final int stepX = Mth.sign(dx);
        final int stepY = Mth.sign(dy);
        final int stepZ = Mth.sign(dz);
        // How far along the ray, 0 to 1, a step of a block takes on each axis; and where the next block boundary is
        final double deltaX = stepX == 0 ? Double.MAX_VALUE : stepX / dx;
        final double deltaY = stepY == 0 ? Double.MAX_VALUE : stepY / dy;
        final double deltaZ = stepZ == 0 ? Double.MAX_VALUE : stepZ / dz;
        double nextX = deltaX * (stepX > 0 ? 1.0D - Mth.frac(startX) : Mth.frac(startX));
        double nextY = deltaY * (stepY > 0 ? 1.0D - Mth.frac(startY) : Mth.frac(startY));
        double nextZ = deltaZ * (stepZ > 0 ? 1.0D - Mth.frac(startZ) : Mth.frac(startZ));

        while (nextX <= 1.0D || nextY <= 1.0D || nextZ <= 1.0D) {
            // Ties go as vanilla's do
            if (nextX < nextY) {
                if (nextX < nextZ) {
                    x += stepX;
                    nextX += deltaX;
                } else {
                    z += stepZ;
                    nextZ += deltaZ;
                }
            } else if (nextY < nextZ) {
                y += stepY;
                nextY += deltaY;
            } else {
                z += stepZ;
                nextZ += deltaZ;
            }

            final int sx = x >> 4;
            final int sy = y >> 4;
            final int sz = z >> 4;
            if (sx != sectionX || sy != sectionY || sz != sectionZ) {
                sectionX = sx;
                sectionY = sy;
                sectionZ = sz;
                empty = air.holdsOnlyAir(sx, sy, sz);
            }
            if (empty)
                continue;

            final RayTraceResult hit = test(blocks, from, to, pos.setPos(x, y, z), counts);
            if (hit != null)
                return hit;
        }
        return null;
    }

    /**
     * Whether the ray meets the block at {@code pos}, and where
     */
    @Nullable
    private static RayTraceResult test(@Nonnull final IBlockAccess blocks, @Nonnull final Vec3d from,
            @Nonnull final Vec3d to, @Nonnull final BlockPos pos, @Nullable final Counts counts) {
        if (counts != null)
            counts.blocks++;
        final AxisAlignedBB shape = shapeOf(blocks, pos);
        if (shape == null || shape == Block.NULL_AABB)
            return null;
        final AxisAlignedBB box = shape.offset(pos);
        if (box.contains(from)) {
            final Vec3d way = to.subtract(from);
            if (way.lengthSquared() < 1.0E-7D)
                return null;
            return new RayTraceResult(from.add(way.scale(0.001D)),
                    EnumFacing.getFacingFromVector((float) way.x, (float) way.y, (float) way.z).getOpposite(),
                    pos.toImmutable());
        }
        final RayTraceResult hit = box.calculateIntercept(from, to);
        return hit == null ? null : new RayTraceResult(hit.hitVec, hit.sideHit, pos.toImmutable());
    }

    /**
     * What a line from a point the way given meets within a reach: the block, the side of it met and where. Null if
     * nothing is within reach, it started inside something, or it has no direction.
     */
    @Nullable
    public static RayTraceResult trace(@Nonnull final IBlockAccess blocks, @Nonnull final Vec3d from, final float dx,
            final float dy, final float dz, final double reach) {
        final float length = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        if (length <= 0F)
            return null;
        final double ux = dx / length, uy = dy / length, uz = dz / length;
        final Vec3d to = from.addVector(ux * reach, uy * reach, uz * reach);

        int x = Mth.floor(from.x), y = Mth.floor(from.y), z = Mth.floor(from.z);
        final int stepX = ux > 0 ? 1 : ux < 0 ? -1 : 0;
        final int stepY = uy > 0 ? 1 : uy < 0 ? -1 : 0;
        final int stepZ = uz > 0 ? 1 : uz < 0 ? -1 : 0;
        // How far along the line, in blocks, the next boundary each way is, and how far apart they are
        double nextX = boundary(from.x, x, ux), nextY = boundary(from.y, y, uy), nextZ = boundary(from.z, z, uz);
        final double gapX = stepX == 0 ? Double.MAX_VALUE : Math.abs(1D / ux);
        final double gapY = stepY == 0 ? Double.MAX_VALUE : Math.abs(1D / uy);
        final double gapZ = stepZ == 0 ? Double.MAX_VALUE : Math.abs(1D / uz);

        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        double travelled = 0D;
        while (travelled <= reach) {
            pos.setPos(x, y, z);
            final AxisAlignedBB shape = shapeOf(blocks, pos);
            if (shape != null) {
                final AxisAlignedBB box = shape.offset(x, y, z);
                if (box.contains(from))
                    return null;
                final RayTraceResult hit = box.calculateIntercept(from, to);
                if (hit != null)
                    return new RayTraceResult(hit.hitVec, hit.sideHit, pos.toImmutable());
            }
            if (nextX <= nextY && nextX <= nextZ) {
                travelled = nextX;
                nextX += gapX;
                x += stepX;
            } else if (nextY <= nextZ) {
                travelled = nextY;
                nextY += gapY;
                y += stepY;
            } else {
                travelled = nextZ;
                nextZ += gapZ;
                z += stepZ;
            }
        }
        return null;
    }

    private static double boundary(final double start, final int block, final double way) {
        if (way > 0)
            return (block + 1 - start) / way;
        if (way < 0)
            return (block - start) / way;
        return Double.MAX_VALUE;
    }

    /**
     * What of a block stops the line, within its block: a fluid up to its surface, otherwise its collision box
     */
    @Nullable
    static AxisAlignedBB shapeOf(@Nonnull final IBlockAccess blocks, @Nonnull final BlockPos pos) {
        final IBlockState state = blocks.getBlockState(pos);
        if (state.getMaterial().isLiquid()) {
            // Vanilla's water as it is drawn: full under more of it (a waterfall's column), as 26.x's fluid shape is
            if (state.getBlock() instanceof BlockLiquid)
                return new AxisAlignedBB(0D, 0D, 0D, 1D, BlockLiquid.getBlockLiquidHeight(state, blocks, pos), 1D);
            final int level = state.getPropertyKeys().contains(BlockLiquid.LEVEL) ? state.getValue(BlockLiquid.LEVEL)
                    : 0;
            return new AxisAlignedBB(0D, 0D, 0D, 1D, 1D - BlockLiquid.getLiquidHeightPercent(level), 1D);
        }
        return state.getCollisionBoundingBox(blocks, pos);
    }
}
