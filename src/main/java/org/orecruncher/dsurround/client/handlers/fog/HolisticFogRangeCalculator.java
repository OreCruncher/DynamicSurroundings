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
package org.orecruncher.dsurround.client.handlers.fog;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.ModBase;
import org.orecruncher.lib.collections.ObjectArray;

import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Consults various different fog calculators and aggregates the results into a
 * single set.
 */
@SideOnly(Side.CLIENT)
public class HolisticFogRangeCalculator implements IFogRangeCalculator {

	protected final ObjectArray<IFogRangeCalculator> calculators = new ObjectArray<>(8);
	protected final FogResult cached = new FogResult();

	public void add(@Nonnull final IFogRangeCalculator calc) {
		this.calculators.add(calc);
	}
	
	@Override
	@Nonnull
	public String getName() {
		return "HolisticFogRangeCalculator";
	}

	@Override
	@Nonnull
	public FogResult calculate(@Nonnull final EntityViewRenderEvent.RenderFogEvent event) {
		
		if (event.getFarPlaneDistance() < 0) {
			ModBase.log().warn("Far plane distance in RenderFogEvent is negative: %f", event.getFarPlaneDistance());
		}
		
		// The thickest fog wins, its start and end kept together, as the 26.x line's: one calculator's start paired
		// with another's end brought the fog's start nearly to the player in any rain inside other fog (the rain's
		// start is a tenth of vanilla's)
		this.cached.set(event);
		float start = this.cached.getStart();
		float end = this.cached.getEnd();

		for (int i = 0; i < this.calculators.size(); i++) {
			final IFogRangeCalculator calc = this.calculators.get(i);
			final FogResult result = calc.calculate(event);
			if (!isValid(result.getStart(), result.getEnd())) {
				ModBase.log().debug("Fog calculator '%s' has invalid results (start %f, end %f); ignoring", calc.getName(), result.getStart(), result.getEnd());
			} else if (result.getEnd() < end) {
				start = result.getStart();
				end = result.getEnd();
			}
		}

		this.cached.set(start, end);
		return this.cached;
	}

	/**
	 * Whether a calculator's range can be used: numbers (not NaN, nor infinite), not negative, starting before it ends
	 */
	static boolean isValid(final float start, final float end) {
		return Float.isFinite(start) && Float.isFinite(end) && start >= 0F && start < end;
	}

	@Override
	public void tick() {
		this.calculators.forEach(IFogRangeCalculator::tick);
	}

	@Override
	@Nonnull
	public String toString() {
		return this.cached.toString();
	}
}
