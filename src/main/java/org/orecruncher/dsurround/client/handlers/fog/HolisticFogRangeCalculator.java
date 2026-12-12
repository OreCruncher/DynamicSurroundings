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

import java.util.Arrays;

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
		// start is a tenth of vanilla's). But where two ends cross the start would jump from one's to the other's in a
		// frame (26.x's calculators share one curve, so a given end has the same start in each; ours don't), so the
		// starts of those ending within START_BLEND of the thickest are blended in, by how near they are (see startOf)
		this.cached.set(event);
		final float gameStart = this.cached.getStart();
		final float gameEnd = this.cached.getEnd();
		this.count = 0;
		add(gameStart, gameEnd);

		for (int i = 0; i < this.calculators.size(); i++) {
			final IFogRangeCalculator calc = this.calculators.get(i);
			final FogResult result = calc.calculate(event);
			if (!isValid(result.getStart(), result.getEnd())) {
				ModBase.log().debug("Fog calculator '%s' has invalid results (start %f, end %f); ignoring", calc.getName(), result.getStart(), result.getEnd());
			} else if (result.getStart() != gameStart || result.getEnd() != gameEnd) {
				// One handing back the game's range has nothing to add (counted again, it would pull the start
				// toward the game's harder)
				add(result.getStart(), result.getEnd());
			}
		}

		float end = this.ends[0];
		for (int i = 1; i < this.count; i++)
			end = Math.min(end, this.ends[i]);
		this.cached.set(startOf(this.starts, this.ends, this.count, end), end);
		return this.cached;
	}

	// How far past the thickest fog's end, as a share of it, another range's start still counts
	static final float START_BLEND = 0.1F;

	// The ranges of this frame's calculation: the game's, then each calculator's that can be used
	private float[] starts = new float[8];
	private float[] ends = new float[8];
	private int count;

	private void add(final float start, final float end) {
		if (this.count == this.starts.length) {
			this.starts = Arrays.copyOf(this.starts, this.count * 2);
			this.ends = Arrays.copyOf(this.ends, this.count * 2);
		}
		this.starts[this.count] = start;
		this.ends[this.count] = end;
		this.count++;
	}

	/**
	 * The fog's start for the thickest range ending at {@code end}: its own start where no other range ends near it,
	 * and where others end within {@link #START_BLEND} of it, their starts blended in, each fully at the same end and
	 * not at all at the edge of the band (a smoothstep). Each range's weight follows its end and the thickest end, so
	 * the start moves smoothly as ranges trade places, rather than jumping from one's start to the other's. Never past
	 * {@code end}.
	 */
	static float startOf(final float[] starts, final float[] ends, final int count, final float end) {
		final float band = START_BLEND * end;
		float sum = 0F;
		float weights = 0F;
		for (int i = 0; i < count; i++) {
			final float past = ends[i] - end;
			final float weight;
			if (past <= 0F) {
				weight = 1F;
			} else if (band <= 0F || past >= band) {
				continue;
			} else {
				final float t = past / band;
				weight = 1F - t * t * (3F - 2F * t);
			}
			sum += starts[i] * weight;
			weights += weight;
		}
		return weights > 0F ? Math.min(sum / weights, end) : 0F;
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
