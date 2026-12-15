// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/systems/WaterfallSpray.java @ d3c3c35165
// 26.x not taken: e901bb1066 the Vanilla mist style isn't here (WaterfallMist)

package org.orecruncher.dsurround.effects.systems;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.orecruncher.dsurround.client.fx.WaterfallColumn;
import org.orecruncher.dsurround.effects.WaterRippleHandler;
import org.orecruncher.dsurround.effects.particles.WaterFoam;
import org.orecruncher.dsurround.effects.particles.WaterSurface;
import org.orecruncher.dsurround.effects.particles.WaterRippleParticle;
import org.orecruncher.dsurround.effects.particles.WaterfallMist;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.lib.random.IRandomizer;

import java.util.function.Consumer;

/**
 * The mist, foam and rings where a waterfall lands. With decreased particles, or far from the camera, there is half as
 * much (but always some).
 */
public final class WaterfallSpray {

    // Mist puffs added each time particles are made, whatever the waterfall's strength
    static final int MIST_PUFFS = 4;
    // Rings spreading from the impact each time particles are made
    static final int RINGS = 2;
    private static final float RING_SIZE = 3F;
    private static final float MAX_RING_SIZE = 6F;
    // 1.12.2's Particles option: 0 All, 1 Decreased, 2 Minimal
    static final int PARTICLES_ALL = 0;

    private WaterfallSpray() {
    }

    /**
     * How many mist puffs to add: the same for every waterfall, as there is mist wherever one lands; a bigger
     * waterfall makes bigger puffs and churns them harder, rather than making more.
     */
    static int mistCount(int particleSetting, boolean far) {
        return reduced(MIST_PUFFS, particleSetting, far);
    }

    /**
     * How many foam patches to add: more for a bigger waterfall.
     */
    static int foamCount(int strength, int particleSetting, boolean far) {
        return reduced(2 + strength / 3, particleSetting, far);
    }

    /**
     * How fast foam is thrown out, at the least: faster for a bigger waterfall. The most is 0.06 more.
     */
    static double foamMinSpeed(int strength) {
        return 0.06D + strength * 0.01D;
    }

    /**
     * How fast a ring spreads, next to a raindrop's: faster from a bigger waterfall
     */
    static float ringSize(int strength) {
        return Math.min(MAX_RING_SIZE, RING_SIZE + strength * 0.3F);
    }

    /**
     * Adds rings spreading on the water from around where the waterfall lands, each on the surface where it starts: the
     * water spreading from the impact lies lower than where it lands. Only on still water, open to the sky above it.
     *
     * Only on the camera's side of the falling water: 1.12.2's water leaves no depth, so the falling water can't hide a
     * ring behind it, as 26.x's does; drawn after the water, one there showed through the fall, hovering in front of it.
     *
     * @param position where the waterfall lands
     * @param far      whether the waterfall is far from the camera
     * @param cameraX  where the camera is, across (x and z)
     */
    public static void addRings(World level, BlockPos position, int strength, int particleSetting, boolean far,
                                double cameraX, double cameraZ, IRandomizer random, Consumer<WaterRippleParticle> particles) {
        int count = reduced(RINGS, particleSetting, far);
        var at = new BlockPos.MutableBlockPos();
        for (int i = 0; i < count; i++) {
            double angle = random.nextDouble() * Mth.TWO_PI;
            double radius = 0.7D + random.nextDouble() * 0.7D;
            double x = position.getX() + 0.5D + Math.cos(angle) * radius;
            double z = position.getZ() + 0.5D + Math.sin(angle) * radius;
            if (!onCameraSide(Math.cos(angle), Math.sin(angle), cameraX - (position.getX() + 0.5D), cameraZ - (position.getZ() + 0.5D)))
                continue;

            at.setPos(x, position.getY(), z);
            IBlockState state = level.getBlockState(at);
            double height = WaterSurface.fluidHeight(level, at, state);
            if (Double.isNaN(height)) {
                at.move(EnumFacing.DOWN);
                state = level.getBlockState(at);
                height = WaterSurface.fluidHeight(level, at, state);
                if (Double.isNaN(height))
                    continue;
            }
            // Still water only, as rain's ripples are: not the flowing steps down a cascade, each a landing of its own,
            // nor under the falling water, where the height is the block's, above the surface that is drawn
            BlockPos above = at.up();
            if (!WaterfallColumn.isSource(state) || !Double.isNaN(WaterSurface.fluidHeight(level, above, level.getBlockState(above))))
                continue;

            float size = ringSize(strength) * (0.8F + random.nextFloat() * 0.4F);
            WaterRippleHandler.createRing(level, x, at.getY() + height, z, size).ifPresent(particles);
        }
    }

    /**
     * Whether a ring out from the impact in the direction ({@code dirX}, {@code dirZ}) is on the camera's side of it, the
     * camera being ({@code toCameraX}, {@code toCameraZ}) from the impact: not behind the falling water
     */
    static boolean onCameraSide(double dirX, double dirZ, double toCameraX, double toCameraZ) {
        return dirX * toCameraX + dirZ * toCameraZ >= 0D;
    }

    private static int reduced(int count, int particleSetting, boolean far) {
        return particleSetting != PARTICLES_ALL || far ? Math.max(1, count / 2) : count;
    }

    /**
     * Adds foam patches on the water around where the waterfall lands (see {@link WaterFoam#spawnAround}), thrown out
     * from it: carried off by the water spreading from the impact, or coasting out across a pool.
     *
     * @param particleSetting the Particles option, All or Decreased (Minimal has none)
     * @param far whether the waterfall is far from the camera
     */
    public static void addFoam(World level, BlockPos position, int strength, int particleSetting, boolean far,
                               IRandomizer random, Consumer<WaterFoam> particles) {
        double minSpeed = foamMinSpeed(strength);
        WaterFoam.spawnAround(level, position, foamCount(strength, particleSetting, far), minSpeed, minSpeed + 0.06D, random, particles);
    }

    /**
     * Adds a few mist puffs (see {@link WaterfallMist}): scattered around where the water lands, thrown up and out
     * from it. Puffs live 1 to 3 seconds, and this runs every few ticks, so a waterfall has about 40 at a time.
     *
     * @param x               the middle of where the waterfall lands
     * @param surfaceY        the visible surface of the water there
     * @param particleSetting the Particles option, All or Decreased (Minimal has none)
     * @param far             whether the waterfall is far from the camera
     */
    public static void addMist(World level, double x, double surfaceY, double z, int strength, int particleSetting,
                               boolean far, IRandomizer random, Consumer<WaterfallMist> particles) {
        int count = mistCount(particleSetting, far);

        // Thrown harder by a bigger waterfall
        final double outwardScale = 1D + strength * 0.1D;
        final double upwardScale = 1D + strength * 0.08D;

        for (int i = 0; i < count; i++) {
            // A direction out from the impact, and how far from its center the puff starts
            double angle = random.nextDouble() * Mth.TWO_PI;
            double dirX = Math.cos(angle);
            double dirZ = Math.sin(angle);
            double radius = random.nextDouble() * 0.6D;

            double outward = (0.025D + random.nextDouble() * 0.05D) * outwardScale;
            double upward = (0.02D + random.nextDouble() * 0.03D) * upwardScale;

            // Starts at the surface, up to a tenth of a block above it. 26.x's Mist style starts a little under it and
            // rises out, the soft shader hiding the part under the water; 1.12.2's water leaves no depth to fade into, so
            // that part would show, cut off in a line, as 26.x's Vanilla style, with no soft edge, would: it starts as
            // that does.
            double lift = random.nextDouble() * 0.1D;

            var puff = WaterfallMist.create(level,
                    x + dirX * radius, surfaceY + lift, z + dirZ * radius,
                    dirX * outward, upward, dirZ * outward,
                    x, surfaceY, z,
                    strength, random);
            particles.accept(puff);
        }
    }
}
