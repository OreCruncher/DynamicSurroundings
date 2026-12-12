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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.config.ActorKind;

import net.minecraft.util.math.BlockPos;

/**
 * The world actors' seed in 1.12.2: the same for everyone in a world, different between worlds and dimensions.
 */
public class WorldSeedTests {

	@Test
	void theSameSpawnAndDimensionGiveTheSameSeed() {
		assertEquals(WorldSeed.of(new BlockPos(100, 64, -250), 0), WorldSeed.of(new BlockPos(100, 64, -250), 0));
	}

	@Test
	void eachDimensionHasItsOwn() {
		final BlockPos spawn = new BlockPos(100, 64, -250);
		assertNotEquals(WorldSeed.of(spawn, 0), WorldSeed.of(spawn, -1));
		assertNotEquals(WorldSeed.of(spawn, -1), WorldSeed.of(spawn, 1));
	}

	@Test
	void nearbySpawnsGiveDifferentSeeds() {
		final Set<Long> seeds = new HashSet<>();
		for (int x = -8; x <= 8; x++)
			for (int z = -8; z <= 8; z++)
				for (int y = 62; y <= 66; y++)
					seeds.add(WorldSeed.of(new BlockPos(x, y, z), 0));
		assertEquals(17 * 17 * 5, seeds.size());
		// Swapping x and z isn't the same world
		assertNotEquals(WorldSeed.of(new BlockPos(3, 64, 7), 0), WorldSeed.of(new BlockPos(7, 64, 3), 0));
	}

	@Test
	void differentWorldsGetDifferentPlans() {
		final ActorSpawns.Plan a = ActorSpawns.plan(WorldSeed.of(new BlockPos(0, 64, 0), 0), 0, 0, 10, ActorKind.DUST_DEVIL);
		final ActorSpawns.Plan b = ActorSpawns.plan(WorldSeed.of(new BlockPos(1, 64, 0), 0), 0, 0, 10, ActorKind.DUST_DEVIL);
		assertTrue(a.roll() != b.roll() || a.x() != b.x());
	}
}
