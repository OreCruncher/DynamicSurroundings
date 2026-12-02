// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/systems/WaterfallSpray.java @ d3c3c35165

package org.orecruncher.dsurround.effects.systems;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.orecruncher.dsurround.effects.particles.WaterFoam;
import org.orecruncher.dsurround.lib.random.IRandomizer;

import java.util.function.Consumer;

/**
 * The foam where a waterfall lands (26.x's mist and rings aren't here yet). With decreased particles, or far from the
 * camera, there is half as much (but always some).
 */
public final class WaterfallSpray {

    // 1.12.2's Particles option: 0 All, 1 Decreased, 2 Minimal
    static final int PARTICLES_ALL = 0;

    private WaterfallSpray() {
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
}
