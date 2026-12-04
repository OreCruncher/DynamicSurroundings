/*
 * This file is part of Dynamic Surroundings, licensed under the MIT License (MIT).
 *
 * Copyright (c) OreCruncher
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */

package org.orecruncher.dsurround.effects.actors;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.lib.random.Mixers;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * The number the world actors' spawns are drawn from ({@link ActorSpawns}), the same for every player in a world and
 * different between worlds. The 26.x line uses the hashed world seed vanilla sends every client; 1.12.2 sends none, so
 * this is a hash of what it does send each client on joining and on changing dimension: the world's spawn point (the
 * Nether and End report the overworld's), with the dimension's id so each dimension has its own pattern. Nothing from
 * the server, so a server without the mod works.
 * <p>
 * Moving the spawn ({@code /setworldspawn}) reshuffles where actors start, for everyone at once; those already running
 * carry on.
 */
public final class WorldSeed {

	private static final long X_SALT = 0x9E3779B97F4A7C15L;
	private static final long Y_SALT = 0xC2B2AE3D27D4EB4FL;
	private static final long Z_SALT = 0x165667B19E3779F9L;
	private static final long DIMENSION_SALT = 0x27D4EB2F165667C5L;

	private WorldSeed() {
	}

	/**
	 * The seed for a world, as its client knows it
	 */
	public static long of(@Nonnull final World world) {
		return of(world.getSpawnPoint(), world.provider.getDimension());
	}

	/**
	 * The seed for a spawn point in a dimension
	 */
	public static long of(@Nonnull final BlockPos spawn, final int dimension) {
		long h = Mixers.splitMix64(spawn.getX() * X_SALT);
		h = Mixers.splitMix64(h ^ spawn.getY() * Y_SALT);
		h = Mixers.splitMix64(h ^ spawn.getZ() * Z_SALT);
		return Mixers.splitMix64(h ^ dimension * DIMENSION_SALT);
	}
}
