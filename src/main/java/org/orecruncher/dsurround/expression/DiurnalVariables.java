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

import org.orecruncher.dsurround.lib.Sun;
import org.orecruncher.dsurround.client.handlers.EnvironStateHandler.EnvironState;
import org.orecruncher.lib.DiurnalUtils;
import org.orecruncher.lib.DiurnalUtils.DayCycle;

public class DiurnalVariables extends Variables {

	public DiurnalVariables() {
		super("diurnal");
		bool("diurnal.isDay", () -> EnvironState.getDayCycle() == DayCycle.DAYTIME);
		bool("diurnal.isNight", () -> EnvironState.getDayCycle() == DayCycle.NIGHTTIME);
		bool("diurnal.isSunrise", () -> EnvironState.getDayCycle() == DayCycle.SUNRISE);
		bool("diurnal.isSunset", () -> EnvironState.getDayCycle() == DayCycle.SUNSET);
		// Auroras show from sunset to sunrise (DiurnalUtils.isAuroraVisible)
		bool("diurnal.isAuroraVisible", () -> EnvironState.getDayCycle() != DayCycle.SUNRISE
				&& EnvironState.getDayCycle() != DayCycle.DAYTIME);
		number("diurnal.moonPhaseFactor",
				() -> DiurnalUtils.getMoonPhaseFactor(EnvironState.getWorld()));
		number("diurnal.celestialAngle", () -> Sun.celestialAngle(EnvironState.getWorld(), 0));
	}
}
