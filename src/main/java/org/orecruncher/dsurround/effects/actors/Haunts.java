// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/actors/Haunts.java @ 592a40e649

package org.orecruncher.dsurround.effects.actors;

import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.lib.random.IRandomizer;

/**
 * The few places an actor keeps to near where it started (wisps, apparitions), and when it is at each: the first where
 * it started, the others spread around it a quarter turn or so apart, so the next is never beside the last. It stays a
 * while at each, in turn. Worked out from the actor's seed, so every player has the same haunts at the same times; an
 * actor that keeps away from a player goes on a few haunts from these ({@link #farthestFirst}).
 */
final class Haunts {

    /**
     * How many there are
     */
    static final int COUNT = 4;

    private final double[] x = new double[COUNT];
    private final double[] z = new double[COUNT];
    private final int ticks;

    /**
     * Draws them from the actor's random, in the order its path always has: how long it stays at each, then where
     * each is
     *
     * @param minDistance how far the others are from the first, in blocks, at the least
     * @param maxDistance and at the most
     * @param minTicks    how long it stays at each, in ticks, at the least
     * @param maxTicks    and at the most
     */
    Haunts(IRandomizer random, double x, double z, float minDistance, float maxDistance, int minTicks, int maxTicks) {
        this.ticks = minTicks + random.nextInt(maxTicks - minTicks + 1);
        this.x[0] = x;
        this.z[0] = z;
        var turn = random.nextFloat() * Mth.TWO_PI;
        for (int i = 1; i < COUNT; i++) {
            turn += Mth.HALF_PI + (random.nextFloat() - 0.5F);
            var distance = Mth.lerp(random.nextFloat(), minDistance, maxDistance);
            this.x[i] = x + Mth.cos(turn) * distance;
            this.z[i] = z + Mth.sin(turn) * distance;
        }
    }

    /**
     * How long it stays at each, in ticks
     */
    int ticks() {
        return this.ticks;
    }

    /**
     * The one it is at, at an age
     */
    int at(float age) {
        return Math.floorMod((int) (age / this.ticks), COUNT);
    }

    /**
     * The one it is at, at an age, gone on {@code shift} haunts
     */
    int at(float age, int shift) {
        return Math.floorMod(this.at(age) + shift, COUNT);
    }

    double x(int haunt) {
        return this.x[haunt];
    }

    double z(int haunt) {
        return this.z[haunt];
    }

    /**
     * The shifts from the haunt it is at, at an age, farthest from a place first: what one keeping away from a player
     * at that place looks through for where to show again. Equally far ones keep their order from the haunt it is at.
     */
    int[] farthestFirst(float age, double px, double pz) {
        int now = this.at(age);
        var shifts = new int[COUNT];
        var distances = new double[COUNT];
        for (int shift = 0; shift < COUNT; shift++) {
            int haunt = Math.floorMod(now + shift, COUNT);
            double distance = Mth.lengthSquared(this.x[haunt] - px, this.z[haunt] - pz);
            // Insertion sort, farthest first, a later one only ahead of strictly nearer ones
            int i = shift;
            while (i > 0 && distances[i - 1] < distance) {
                shifts[i] = shifts[i - 1];
                distances[i] = distances[i - 1];
                i--;
            }
            shifts[i] = shift;
            distances[i] = distance;
        }
        return shifts;
    }
}
