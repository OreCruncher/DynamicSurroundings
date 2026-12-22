/* This file is part of Dynamic Surroundings, licensed under the MIT License (MIT).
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

package org.orecruncher.dsurround.lib.scanner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import javax.annotation.Nonnull;

import org.junit.jupiter.api.Test;

import it.unimi.dsi.fastutil.objects.Reference2IntMap;

public class ColumnSurveyTests {

	private static final String[] BIOMES = { "plains", "forest", "desert", "swamp", "ocean" };

	/**
	 * A world of patches of biomes, with chunks that can be unloaded; counts the columns read
	 */
	private static final class World implements ColumnSurvey.Columns<String> {
		int reads;
		// Chunks (x >> 4, z >> 4) not loaded: they read as plains, as the chunk cache's empty chunk does
		final java.util.Set<Long> unloaded = new java.util.HashSet<>();

		String biome(final int x, final int z) {
			// Patches of about 7 blocks, hashed, so any square holds a few biomes
			final int px = Math.floorDiv(x, 7), pz = Math.floorDiv(z, 7);
			final int h = (px * 73856093) ^ (pz * 19349663);
			return BIOMES[Math.floorMod(h, BIOMES.length)];
		}

		@Override
		@Nonnull
		public String at(final int x, final int z) {
			this.reads++;
			return ready(x, z) ? biome(x, z) : "plains";
		}

		@Override
		public boolean ready(final int x, final int z) {
			return !this.unloaded.contains(chunk(x, z));
		}

		static long chunk(final int x, final int z) {
			return ((long) (x >> 4) << 32) ^ ((z >> 4) & 0xFFFFFFFFL);
		}

		Map<String, Integer> square(final int x, final int z, final int radius) {
			final Map<String, Integer> counts = new HashMap<>();
			for (int cx = x - radius; cx <= x + radius; cx++)
				for (int cz = z - radius; cz <= z + radius; cz++)
					counts.merge(ready(cx, cz) ? biome(cx, cz) : "plains", 1, Integer::sum);
			return counts;
		}
	}

	private static Map<String, Integer> asMap(final Reference2IntMap<String> counts) {
		final Map<String, Integer> map = new HashMap<>();
		for (final Reference2IntMap.Entry<String> e : counts.reference2IntEntrySet()) {
			assertTrue(e.getIntValue() > 0, "a count of " + e.getIntValue() + " kept for " + e.getKey());
			map.put(e.getKey(), e.getIntValue());
		}
		return map;
	}

	@Test
	public void countsMatchReadingTheWholeSquareAsTheCenterWanders() {
		final World world = new World();
		final Random random = new Random(20261206);
		for (final int radius : new int[] { 0, 1, 6, 20 }) {
			final ColumnSurvey<String> survey = new ColumnSurvey<>(radius);
			int x = -37, z = 12;
			for (int step = 0; step < 2000; step++) {
				final int kind = random.nextInt(10);
				if (kind < 7) {
					// A step, as walking and flying move
					x += random.nextInt(3) - 1;
					z += random.nextInt(3) - 1;
				} else if (kind < 9) {
					// A few blocks, as a fast flight between updates
					x += random.nextInt(2 * radius + 3) - radius - 1;
					z += random.nextInt(2 * radius + 3) - radius - 1;
				} else {
					// A teleport
					x += random.nextInt(2000) - 1000;
					z += random.nextInt(2000) - 1000;
				}
				survey.update(world, x, z);
				assertEquals(world.square(x, z, radius), asMap(survey.counts()), "radius " + radius + " step " + step);
			}
		}
	}

	@Test
	public void aStepReadsOnlyTheColumnsComingIn() {
		final World world = new World();
		final ColumnSurvey<String> survey = new ColumnSurvey<>(20);
		assertEquals(41 * 41, survey.update(world, 0, 0));
		assertEquals(0, survey.update(world, 0, 0));
		assertEquals(41, survey.update(world, 1, 0));
		assertEquals(41, survey.update(world, 1, -1));
		assertEquals(41 + 40, survey.update(world, 2, 0));
		assertEquals(41 * 41, survey.update(world, 100, 0));
		assertEquals(41 * 41, world.reads - 41 * 41 - 41 - 41 - 81);
	}

	@Test
	public void theVersionChangesOnlyWhenColumnsAreRead() {
		final World world = new World();
		final ColumnSurvey<String> survey = new ColumnSurvey<>(4);
		survey.update(world, 0, 0);
		final int version = survey.version();
		survey.update(world, 0, 0);
		assertEquals(version, survey.version());
		survey.update(world, 1, 0);
		assertNotEquals(version, survey.version());
	}

	@Test
	public void columnsOfUnloadedChunksAreReadAgainOnceLoaded() {
		final World world = new World();
		world.unloaded.add(World.chunk(16, 0));
		final ColumnSurvey<String> survey = new ColumnSurvey<>(20);
		survey.update(world, 0, 0);
		assertTrue(survey.hasStale());
		assertEquals(world.square(0, 0, 20), asMap(survey.counts()));

		// Still unloaded: the 5 by 16 columns of it in the square are read again each update
		assertEquals(5 * 16, survey.update(world, 0, 0));
		assertTrue(survey.hasStale());

		world.unloaded.clear();
		final int version = survey.version();
		assertEquals(5 * 16, survey.update(world, 0, 0));
		assertFalse(survey.hasStale());
		assertNotEquals(version, survey.version());
		assertEquals(world.square(0, 0, 20), asMap(survey.counts()));
		assertEquals(0, survey.update(world, 0, 0));
	}

	@Test
	public void columnsComingInUnloadedAreReadOnceAnUpdate() {
		final World world = new World();
		world.unloaded.add(World.chunk(0, 0));
		final ColumnSurvey<String> survey = new ColumnSurvey<>(20);
		// The 16 by 16 unloaded columns were read twice in the update they came in
		assertEquals(41 * 41, survey.update(world, 0, 0));
		assertEquals(41 * 41, world.reads);
		// Stepping east: the 41 columns coming in, then the 16 by 16 again
		assertEquals(41 + 16 * 16, survey.update(world, 1, 0));
		assertEquals(world.square(1, 0, 20), asMap(survey.counts()));
	}

	@Test
	public void staleColumnsLeavingTheSquareAreForgotten() {
		final World world = new World();
		world.unloaded.add(World.chunk(-20, 0));
		final ColumnSurvey<String> survey = new ColumnSurvey<>(20);
		survey.update(world, 0, 0);
		assertTrue(survey.hasStale());
		// Move east until the unloaded chunk (x -32 to -17) is out of the square (x from -16)
		survey.update(world, 4, 0);
		assertFalse(survey.hasStale());
		assertEquals(world.square(4, 0, 20), asMap(survey.counts()));
	}

	@Test
	public void invalidatingReadsTheWholeSquareAgain() {
		final World world = new World();
		final ColumnSurvey<String> survey = new ColumnSurvey<>(3);
		survey.update(world, 5, 5);
		survey.invalidate();
		assertEquals(49, survey.update(world, 5, 5));
		assertEquals(49, survey.area());
	}
}
