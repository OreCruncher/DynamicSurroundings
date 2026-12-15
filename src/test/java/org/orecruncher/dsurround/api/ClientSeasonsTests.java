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
package org.orecruncher.dsurround.api;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Modifier;

import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.capabilities.season.SeasonType;

import net.minecraft.world.World;

public class ClientSeasonsTests {

	@Test
	public void subSeasonsRunThroughTheYear() {
		assertEquals(0, ClientSeasons.subSeasonOf(SeasonType.SPRING, SeasonType.SubType.EARLY));
		assertEquals(1, ClientSeasons.subSeasonOf(SeasonType.SPRING, SeasonType.SubType.MID));
		assertEquals(5, ClientSeasons.subSeasonOf(SeasonType.SUMMER, SeasonType.SubType.LATE));
		assertEquals(7, ClientSeasons.subSeasonOf(SeasonType.AUTUMN, SeasonType.SubType.MID));
		assertEquals(11, ClientSeasons.subSeasonOf(SeasonType.WINTER, SeasonType.SubType.LATE));
	}

	@Test
	public void noSeasonIsMinusOne() {
		assertEquals(-1, ClientSeasons.subSeasonOf(SeasonType.NONE, SeasonType.SubType.NONE));
		assertEquals(-1, ClientSeasons.subSeason(null));
	}

	@Test
	public void aSeasonWithoutAPartIsItsMiddle() {
		assertEquals(10, ClientSeasons.subSeasonOf(SeasonType.WINTER, SeasonType.SubType.NONE));
	}

	@Test
	public void theMethodOtherModsFindStaysAsItIs() throws ReflectiveOperationException {
		// Dynamic Surroundings: HUDs looks it up by these names
		final var method = Class.forName("org.orecruncher.dsurround.api.ClientSeasons").getMethod("subSeason", World.class);
		assertEquals(int.class, method.getReturnType());
		assertEquals(Modifier.PUBLIC | Modifier.STATIC, method.getModifiers() & (Modifier.PUBLIC | Modifier.STATIC));
	}
}
