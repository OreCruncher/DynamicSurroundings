// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/systems/WaterfallSpray.java @ d3c3c35165

package org.orecruncher.dsurround.effects.systems;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.orecruncher.dsurround.effects.particles.WaterFoam;
import org.orecruncher.dsurround.effects.particles.WaterfallMist;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.lib.random.IRandomizer;

import java.util.function.Consumer;

/**
 * The mist and foam where a waterfall lands (26.x's rings aren't here yet). With decreased particles, or far from the
 * camera, there is half as much (but always some).
 */
public final class WaterfallSpray {

    // Mist puffs added each time particles are made, whatever the waterfall's strength
    static final int MIST_PUFFS = 4;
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

            // Starts on the surface. 26.x's starts a little under it and rises out, the soft shader hiding the part
            // under the water; 1.12.2's water leaves no depth to fade into, so that part would show, as 26.x's vanilla
            // style, which has no soft edge, would: it starts on the surface, as that does.
            double depth = -random.nextDouble() * 0.1D;

            var puff = WaterfallMist.create(level,
                    x + dirX * radius, surfaceY - depth, z + dirZ * radius,
                    dirX * outward, upward, dirZ * outward,
                    x, surfaceY, z,
                    strength, random);
            particles.accept(puff);
        }
    }
}
