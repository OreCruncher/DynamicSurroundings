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
package org.orecruncher.dsurround.expression;

import org.orecruncher.dsurround.capabilities.CapabilitySeasonInfo;
import org.orecruncher.dsurround.capabilities.season.ISeasonInfo;
import org.orecruncher.dsurround.capabilities.season.SeasonType;
import org.orecruncher.dsurround.client.handlers.EnvironStateHandler.EnvironState;

import net.minecraft.world.World;

public class SeasonVariables extends Variables {

	public SeasonVariables() {
		super("season");
		string("season.season", () -> {
			final World world = EnvironState.getWorld();
			return CapabilitySeasonInfo.getCapability(world).getSeasonString();
		});
		string("season.type", () -> {
			final World world = EnvironState.getWorld();
			return CapabilitySeasonInfo.getCapability(world).getSeasonType().getValue();
		});
		string("season.subtype", () -> {
			final World world = EnvironState.getWorld();
			return CapabilitySeasonInfo.getCapability(world).getSeasonSubType().getValue();
		});

		// The 26.x line's: which season and which part of it. With no seasons, as 26.x's vanilla seasons, it is spring
		// and every part of it, so music for spring plays
		bool("season.isSpring", () -> isSeason(SeasonType.SPRING));
		bool("season.isSummer", () -> isSeason(SeasonType.SUMMER));
		bool("season.isAutumn", () -> isSeason(SeasonType.AUTUMN));
		bool("season.isWinter", () -> isSeason(SeasonType.WINTER));
		bool("season.isEarly", () -> isPart(SeasonType.SubType.EARLY));
		bool("season.isMiddle", () -> isPart(SeasonType.SubType.MID));
		bool("season.isLate", () -> isPart(SeasonType.SubType.LATE));
	}

	private static SeasonType season() {
		return CapabilitySeasonInfo.getCapability(EnvironState.getWorld()).getSeasonType();
	}

	static boolean isSeason(final SeasonType season, final SeasonType now) {
		return now == season || now == SeasonType.NONE && season == SeasonType.SPRING;
	}

	static boolean isPart(final SeasonType.SubType part, final SeasonType now, final SeasonType.SubType nowPart) {
		return now == SeasonType.NONE || nowPart == part;
	}

	private static boolean isSeason(final SeasonType season) {
		return isSeason(season, season());
	}

	private static boolean isPart(final SeasonType.SubType part) {
		final ISeasonInfo info = CapabilitySeasonInfo.getCapability(EnvironState.getWorld());
		return isPart(part, info.getSeasonType(), info.getSeasonSubType());
	}

}
