// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/particles/WaterSurface.java @ 9c8a959433

package org.orecruncher.dsurround.effects.particles;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fluids.BlockFluidBase;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.lib.mc.Quaternionf;
import org.orecruncher.dsurround.lib.mc.Quaternionfc;
import org.orecruncher.dsurround.lib.Lifetime;

import java.lang.ref.WeakReference;

/**
 * The surface and current of water, for what floats on it (foam, wind blown debris): worked out a block at a time
 * when first asked and shared for {@link #SURFACE_TICKS}. Out of {@link WaterFoam}, as the 26.x line moved it, so
 * the debris rides the water as the foam does.
 */
public final class WaterSurface {

    private WaterSurface() {
    }

    // The steepest surface followed, as the tangent of the angle (60 degrees): foam never stands on edge
    static final double MAX_SLOPE = Math.tan(Math.toRadians(60D));

    /**
     * What something floating needs to know of a block of water: the current, and the surface as it is drawn, as of the tick they
     * were worked out. 1.12.2 draws the top of water as a quad between four corner heights (each worked out from the
     * four blocks around that corner, full where any has water above it: see {@link #drawnCorner}), so the surface
     * slopes down a cascade continuously, across the steps; foam lies on that quad, at its height and tilt where the
     * foam is. 26.x's foam takes the block's own height at its middle and a slope from the blocks either side, which
     * on a cascade (stone beside every step) came out nearly level while the drawn water ran steeply down.
     */
    public static final class Surface {
        final double flowX, flowZ;
        // The corners' heights, in the world: at the block's (x, z), (x + 1, z), (x, z + 1) and (x + 1, z + 1)
        final double c00, c10, c01, c11;
        final long tick;

        Surface(double flowX, double flowZ, double c00, double c10, double c01, double c11, long tick) {
            this.flowX = flowX;
            this.flowZ = flowZ;
            this.c00 = c00;
            this.c10 = c10;
            this.c01 = c01;
            this.c11 = c11;
            this.tick = tick;
        }

        /**
         * The surface's height at {@code u}, {@code v} across the block (0 to 1, east and south)
         */
        public double heightAt(double u, double v) {
            return Mth.lerp(v, Mth.lerp(u, this.c00, this.c10), Mth.lerp(u, this.c01, this.c11));
        }

        /**
         * Its rise per block east, at {@code v} across the block south
         */
        double slopeXAt(double v) {
            return Mth.lerp(v, this.c10 - this.c00, this.c11 - this.c01);
        }

        /**
         * Its rise per block south, at {@code u} across the block east
         */
        double slopeZAt(double u) {
            return Mth.lerp(u, this.c01 - this.c00, this.c11 - this.c10);
        }
    }

    // Worked out for a block and shared: a waterfall keeps dozens of foam patches on the same few blocks, for as long as it
    // runs. Kept for SURFACE_TICKS before being worked out again, so water that starts or stops flowing is followed
    // within half a second; entries that old are swept out as often. Guarded by itself, along with surfacesLevel and
    // lastSweep (1.12.2 ticks foam on the client thread alone, but costs nothing to keep safe). The level is held
    // weakly, so a world left isn't kept in memory.
    static final int SURFACE_TICKS = 10;
    @Lifetime(value = Lifetime.Scope.WORLD, note = "emptied when another world asks; stale ones swept")
    private static final Long2ObjectOpenHashMap<Surface> SURFACES = new Long2ObjectOpenHashMap<>();
    private static WeakReference<World> surfacesLevel = new WeakReference<>(null);
    private static long lastSweep = Long.MIN_VALUE;

    /**
     * Whether the water at {@code pos} has more liquid over it, so no surface of its own
     */
    public static boolean underWater(IBlockAccess level, BlockPos pos) {
        return level.getBlockState(pos.up()).getMaterial().isLiquid();
    }

    /**
     * The current and the surface of the water at {@code pos}: worked out when something floating first asks, then
     * shared for
     * {@link #SURFACE_TICKS}
     */
    public static Surface at(World level, BlockPos pos, IBlockState state) {
        long tick = level.getTotalWorldTime();
        long key = pos.toLong();
        synchronized (SURFACES) {
            if (surfacesLevel.get() != level) {
                SURFACES.clear();
                surfacesLevel = new WeakReference<>(level);
                lastSweep = tick;
            } else if (isStale(lastSweep, tick)) {
                SURFACES.values().removeIf(s -> isStale(s.tick, tick));
                lastSweep = tick;
            }
            var surface = SURFACES.get(key);
            if (surface != null && !isStale(surface.tick, tick))
                return surface;
        }
        // Worked out outside the lock, as it reads the world: at worst two threads work out the same answer
        var surface = surface(level, pos, state, tick);
        synchronized (SURFACES) {
            SURFACES.put(key, surface);
        }
        return surface;
    }

    /**
     * Whether something worked out at tick {@code then} is too old to use at {@code now}: {@link #SURFACE_TICKS} or
     * more ago, or from a later tick (the clock went back, as on joining another world)
     */
    static boolean isStale(long then, long now) {
        return now - then >= SURFACE_TICKS || now < then;
    }

    /**
     * How far across its block a coordinate is, 0 to 1
     */
    static double across(double coordinate, int block) {
        return Mth.clamp(coordinate - block, 0D, 1D);
    }

    static Surface surface(IBlockAccess level, BlockPos pos, IBlockState state, long tick) {
        var flow = flow(level, pos, state);
        if (state.getBlock() instanceof BlockLiquid) {
            // Vanilla's water: as it is drawn
            int y = pos.getY();
            return new Surface(flow.x, flow.z,
                    y + drawnCorner(level, pos), y + drawnCorner(level, pos.east()),
                    y + drawnCorner(level, pos.south()), y + drawnCorner(level, pos.south().east()), tick);
        }

        // A mod's fluid, drawn its own way: the slope of the surface here, from the surface heights either side,
        // east-west and north-south, made into corners
        double center = pos.getY() + fluidHeight(level, pos, state);
        double slopeX = slope(surfaceHeight(level, pos, -1, 0), center, surfaceHeight(level, pos, 1, 0));
        double slopeZ = slope(surfaceHeight(level, pos, 0, -1), center, surfaceHeight(level, pos, 0, 1));
        double steepness = Math.sqrt(slopeX * slopeX + slopeZ * slopeZ);
        if (steepness > MAX_SLOPE) {
            slopeX *= MAX_SLOPE / steepness;
            slopeZ *= MAX_SLOPE / steepness;
        }
        double halfX = slopeX / 2D;
        double halfZ = slopeZ / 2D;
        return new Surface(flow.x, flow.z, center - halfX - halfZ, center + halfX - halfZ, center - halfX + halfZ,
                center + halfX + halfZ, tick);
    }

    /**
     * The height in its block of the corner of drawn water at {@code pos}'s (x, z), as 1.12.2's water renderer
     * (BlockFluidRenderer.getFluidHeight, not public) works it out from the four blocks around the corner: full where
     * any has water above it; otherwise the average of their water's surfaces, a source or falling water's counting
     * ten times over, and of air at the bottom, a solid block not counting.
     */
    static float drawnCorner(IBlockAccess level, BlockPos pos) {
        int weight = 0;
        float sum = 0F;
        for (int j = 0; j < 4; j++) {
            BlockPos around = pos.add(-(j & 1), 0, -(j >> 1 & 1));
            if (level.getBlockState(around.up()).getMaterial() == Material.WATER)
                return 1F;
            IBlockState state = level.getBlockState(around);
            Material material = state.getMaterial();
            if (material != Material.WATER) {
                if (!material.isSolid()) {
                    sum += 1F;
                    weight++;
                }
            } else {
                int fluidLevel = state.getBlock() instanceof BlockLiquid ? state.getValue(BlockLiquid.LEVEL) : 0;
                if (fluidLevel >= 8 || fluidLevel == 0) {
                    sum += BlockLiquid.getLiquidHeightPercent(fluidLevel) * 10F;
                    weight += 10;
                }
                sum += BlockLiquid.getLiquidHeightPercent(fluidLevel);
                weight++;
            }
        }
        return 1F - sum / weight;
    }

    /**
     * The height of the water's surface in the block {@code dx}, {@code dz} from {@code pos}, or NaN if there is no
     * water there to follow. Where that block is air with water below it, as past the edge of a step, it is the
     * surface below: so the slope dips over the edge as the water does.
     */
    private static double surfaceHeight(IBlockAccess level, BlockPos pos, int dx, int dz) {
        var probe = new BlockPos.MutableBlockPos(pos.getX() + dx, pos.getY(), pos.getZ() + dz);
        var height = fluidHeight(level, probe, level.getBlockState(probe));
        if (Double.isNaN(height) && level.isAirBlock(probe)) {
            probe.move(EnumFacing.DOWN);
            height = fluidHeight(level, probe, level.getBlockState(probe));
        }
        return Double.isNaN(height) ? Double.NaN : probe.getY() + height;
    }

    /**
     * The rise per block across a block, from the surface heights before it, at it and after it: across both sides
     * where there is water on both, or toward the one side that has some; level if neither does (a bank both sides).
     */
    static double slope(double before, double center, double after) {
        boolean hasBefore = !Double.isNaN(before);
        boolean hasAfter = !Double.isNaN(after);
        if (hasBefore && hasAfter)
            return (after - before) / 2D;
        if (hasAfter)
            return after - center;
        if (hasBefore)
            return center - before;
        return 0D;
    }

    /**
     * How high the water's surface is in its block, 0 to 1, or NaN where there is no water: vanilla's, or a mod's
     * (a Forge fluid block of water), which waterfalls form in too. 26.x's FluidState.getHeight, in 1.12.2's blocks.
     */
    public static double fluidHeight(IBlockAccess level, BlockPos pos, IBlockState state) {
        if (state.getMaterial() != Material.WATER)
            return Double.NaN;
        Block block = state.getBlock();
        // In the block: getLiquidHeight is the same added to the block's y
        if (block instanceof BlockLiquid)
            return BlockLiquid.getBlockLiquidHeight(state, level, pos);
        if (block instanceof BlockFluidBase)
            return ((BlockFluidBase) block).getFluidHeightForRender(level, pos, level.getBlockState(pos.up()));
        return Double.NaN;
    }

    /**
     * Which way the water flows, a unit vector across (x and z; y 0), or zero where it doesn't (still water): 26.x's
     * FluidState.getFlow, in 1.12.2's blocks
     */
    static Vec3d flow(IBlockAccess level, BlockPos pos, IBlockState state) {
        Block block = state.getBlock();
        if (block instanceof BlockLiquid) {
            float angle = BlockLiquid.getSlopeAngle(level, pos, Material.WATER, state);
            return angle == NO_SLOPE ? Vec3d.ZERO : fromSlopeAngle(angle);
        }
        if (block instanceof BlockFluidBase) {
            var vector = ((BlockFluidBase) block).getFlowVector(level, pos);
            var across = new Vec3d(vector.x, 0D, vector.z);
            return across.lengthSquared() < 1.0E-6D ? Vec3d.ZERO : across.normalize();
        }
        return Vec3d.ZERO;
    }

    // What vanilla's getSlopeAngle gives where the water doesn't flow
    static final float NO_SLOPE = -1000F;

    /**
     * The flow, a unit vector across, from vanilla's {@code BlockLiquid.getSlopeAngle}: the flow's angle, atan2(z, x),
     * less a quarter turn (which turns its texture to run with it). Vanilla's own getFlow, which it is made from, isn't
     * public.
     */
    static Vec3d fromSlopeAngle(float angle) {
        return new Vec3d(-Mth.sin(angle), 0D, Mth.cos(angle));
    }

    /**
     * The rotation that lays the quad on a surface with the given slope (rise per block east and south), turned by
     * {@code spin} about the surface's normal. Read right to left: the quad faces +Z, so tip it back onto its face
     * (facing up), turn it about the vertical, then tilt it from facing straight up to facing out of the surface.
     */
    static Quaternionf orientation(float slopeX, float slopeZ, float spin) {
        return orientation(slopeX, slopeZ, spin, new Quaternionf());
    }

    /**
     * Between two orientations a tick apart, {@code partialTick} of the way, set in {@code into} and returned: a
     * normalized blend, which for the degree or two foam turns in a tick is as good as working the orientation out
     * from the blended slope and spin
     */
    static Quaternionf blend(Quaternionfc from, Quaternionfc to, float partialTick, Quaternionf into) {
        return into.set(from).nlerp(to, partialTick);
    }

    /**
     * As {@link #orientation(float, float, float)}, set in {@code into} and returned
     */
    static Quaternionf orientation(float slopeX, float slopeZ, float spin, Quaternionf into) {
        float scale = (float) (1D / Math.sqrt(slopeX * slopeX + 1F + slopeZ * slopeZ));
        return into.identity()
                .rotateTo(0F, 1F, 0F, -slopeX * scale, scale, -slopeZ * scale)
                .rotateY(spin)
                .rotateX(-Mth.HALF_PI);
    }
}
