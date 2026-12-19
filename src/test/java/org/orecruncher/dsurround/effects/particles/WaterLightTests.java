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

package org.orecruncher.dsurround.effects.particles;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashMap;
import java.util.Map;
import java.util.function.ToIntFunction;

import org.junit.jupiter.api.Test;

import net.minecraft.util.math.BlockPos;

/**
 * The light for what is on or over water (WaterLight): the water's surface as vanilla lights it, the mist as the open
 * air around it
 */
public class WaterLightTests {

	// Packed as getCombinedLight's: sky and block, each 0 to 15, sixteen times over
	private static int light(final int sky, final int block) {
		return (sky * 16) << 16 | block * 16;
	}

	private static ToIntFunction<BlockPos> world(final Map<BlockPos, Integer> lights) {
		return pos -> lights.getOrDefault(pos, light(0, 0));
	}

	private static final BlockPos AT = new BlockPos(0, 62, 0);

	@Test
	void theBrighterOfEach() {
		assertEquals(light(12, 7), WaterLight.brighter(light(12, 3), light(9, 7)));
		assertEquals(light(15, 0), WaterLight.brighter(light(0, 0), light(15, 0)));
	}

	@Test
	void theSurfaceIsLitAsTheAirAboveTheWater() {
		final Map<BlockPos, Integer> lights = new HashMap<>();
		// Water dims the sky by 3 a block: the surface block 12, the air above 15
		lights.put(AT, light(12, 0));
		lights.put(AT.up(), light(15, 0));
		assertEquals(light(15, 0), WaterLight.surface(AT, world(lights)));
	}

	@Test
	void mistInAWaterfallsColumnIsLitAsTheAirBesideIt() {
		final Map<BlockPos, Integer> lights = new HashMap<>();
		// Deep in the falling water, dark; above it more water; beside it open air
		lights.put(AT, light(3, 0));
		lights.put(AT.up(), light(6, 0));
		lights.put(AT.east(), light(14, 2));
		assertEquals(light(14, 2), WaterLight.open(AT, world(lights)));
	}
}
