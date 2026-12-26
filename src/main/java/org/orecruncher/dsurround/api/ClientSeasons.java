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

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.capabilities.CapabilitySeasonInfo;
import org.orecruncher.dsurround.capabilities.season.SeasonType;

import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The season where the client is, for other mods: Dynamic Surroundings: HUDs' clock asks it by reflection, so it
 * needs no build dependency on this mod. Keep the class's name and the method's signature: a mod asking an older
 * Dynamic Surroundings finds no such method and goes without.
 * <p>
 * It is whatever the world's season capability says, so Serene Seasons where it gives the dimension seasons, the
 * simulated seasons where they are on, and none elsewhere.
 */
@SideOnly(Side.CLIENT)
public final class ClientSeasons {

	private ClientSeasons() {
	}

	/**
	 * The sub-season in a client world: 0 early spring, 1 mid spring, 2 late spring, 3 early summer and so on to 11
	 * late winter; -1 where there are no seasons. Client thread only.
	 */
	public static int subSeason(@Nullable final World world) {
		if (world == null)
			return -1;
		final var info = CapabilitySeasonInfo.getCapability(world);
		return subSeasonOf(info.getSeasonType(), info.getSeasonSubType());
	}

	/**
	 * A season and its part as a sub-season of the year (see {@link #subSeason}); a season without a part is its
	 * middle
	 */
	static int subSeasonOf(@Nonnull final SeasonType season, @Nonnull final SeasonType.SubType part) {
		if (season == SeasonType.NONE)
			return -1;
		final int offset = part == SeasonType.SubType.EARLY ? 0 : part == SeasonType.SubType.LATE ? 2 : 1;
		return (season.ordinal() - 1) * 3 + offset;
	}
}
