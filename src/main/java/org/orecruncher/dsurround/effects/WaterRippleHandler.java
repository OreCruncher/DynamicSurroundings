// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/WaterRippleHandler.java @ d3c3c35165
// 26.x not taken: f510ca6e56 Particle Rain is newer Minecraft's
// 26.x not taken: 47af0a0588 the spray's ripples are MoteWaterSpray's here, this line's own spray

package org.orecruncher.dsurround.effects;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import org.orecruncher.dsurround.client.fx.WaterfallColumn;
import org.orecruncher.dsurround.client.fx.particle.mote.RippleStyle;
import org.orecruncher.dsurround.effects.particles.WaterSurface;
import org.orecruncher.dsurround.effects.particles.WaterRippleParticle;
import org.orecruncher.dsurround.lib.compat.FeatureConflict;

import java.util.Optional;
import java.util.OptionalDouble;

/**
 * Rings on the water, where something strikes it or moves through it: a waterfall, a body falling in, a swimmer, a
 * boat (see {@link WaterRippleParticle}), drawn after the water by
 * {@link org.orecruncher.dsurround.client.fx.particle.WaterRings}. In the rain ripples' style. The rain's ripples are
 * rings too, as 26.x's are (made through ParticleCollections.addWaterRipple, with drips' and spray's).
 */
public class WaterRippleHandler {

    // How much lighter rings from something floating or wading are, 0 to 1: see createRing
    // A raindrop's ring spreads at its own pace: the size the others are measured against
    public static final float RAIN_RING_SIZE = 1F;
    public static final float FLOATING_RING_LIGHTEN = 0.35F;
    // How far up from a point to look for the surface of the water it is in
    private static final int SURFACE_SEARCH = 3;

    /**
     * Whether rings are drawn where something strikes or moves through the water. 26.x's turn off with its ripple
     * style's "none", which 1.12.2's rain ripple style hasn't: here each kind of ring has its own option.
     */
    public static boolean doRings() {
        return true;
    }

    /**
     * A ring on the water where something strikes it, if rings are on
     *
     * @param surfaceY the height of the surface as it is drawn
     * @param size     how many times as fast as a raindrop's it spreads
     */
    public static Optional<WaterRippleParticle> createRing(World world, double x, double surfaceY, double z, float size) {
        return createRing(world, x, surfaceY, z, size, 0F);
    }

    /**
     * A ring on the water, as {@link #createRing(World, double, double, double, float)}, lighter: a small ring from
     * something floating needs it to show
     *
     * @param lighten how far its color is taken from the water's toward white, 0 to 1
     */
    public static Optional<WaterRippleParticle> createRing(World world, double x, double surfaceY, double z, float size, float lighten) {
        if (!doRings())
            return Optional.empty();
        return Optional.of(WaterRippleParticle.createRing(RippleStyle.get(), world, x, surfaceY, z, size, lighten));
    }

    /**
     * The height of the surface of still water at a point in it or just above it; empty if there is none, or it is
     * flowing
     */
    public static OptionalDouble stillSurface(IBlockAccess world, double x, double y, double z) {
        return stillSurface(world, x, y, z, SURFACE_SEARCH);
    }

    /**
     * As {@link #stillSurface(IBlockAccess, double, double, double)}, looking up to {@code search} blocks up for the surface
     */
    public static OptionalDouble stillSurface(IBlockAccess world, double x, double y, double z, int search) {
        var pos = new BlockPos.MutableBlockPos(new BlockPos(x, y, z));
        if (!isWater(world, pos))
            pos.move(EnumFacing.DOWN);
        for (int i = 0; i < search && isWater(world, pos.up()); i++)
            pos.move(EnumFacing.UP);
        IBlockState state = world.getBlockState(pos);
        double height = WaterSurface.fluidHeight(world, pos, state);
        if (Double.isNaN(height) || !WaterfallColumn.isSource(state) || isWater(world, pos.up()))
            return OptionalDouble.empty();
        return OptionalDouble.of(pos.getY() + height);
    }

    private static boolean isWater(IBlockAccess world, BlockPos pos) {
        return !Double.isNaN(WaterSurface.fluidHeight(world, pos, world.getBlockState(pos)));
    }

    /**
     * A ring of something's wake, if rings are on: see {@link WaterRippleParticle#createWakeRing}
     */
    public static Optional<WaterRippleParticle> createWakeRing(World world, double x, double surfaceY, double z, float size,
                                                               double driftX, double driftZ, float startSize) {
        if (!doRings() || FeatureConflict.WAKE_RINGS.isBlocked())
            return Optional.empty();
        return Optional.of(WaterRippleParticle.createWakeRing(RippleStyle.get(), world, x, surfaceY, z, size,
                FLOATING_RING_LIGHTEN, driftX, driftZ, startSize));
    }
}
