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

import org.orecruncher.dsurround.lib.Sun;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.client.handlers.EnvironStateHandler.EnvironState;
import org.orecruncher.lib.math.MathStuff;
import org.orecruncher.lib.random.XorShiftRandom;

import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class MorningFogRangeCalculator extends VanillaFogRangeCalculator {

	// Celestial angles: 0.5 is midnight, about 0.785 the sunrise (world time 0), 1 (0 again) noon. Heavy fog runs on
	// past noon a little, where the angle has wrapped to 0: see strength
	protected static final float START = 0.630F;
	protected static final float END = 0.830F;
	protected static final float RESERVE = 10F;

	public enum FogType {
		//@formatter:off
		NONE(0F, 0F, 0F),
		NORMAL(START, END, RESERVE),
		// A shorter morning than normal fog's, half as long (as 0.1 in from each end it had none, and never came)
		LIGHT(START + 0.05F, END - 0.05F, RESERVE + 5F),
		MEDIUM(START - 0.1F, END +0.1F, RESERVE),
		HEAVY(START - 0.1F, END + 0.2F, RESERVE -5F);
		//@formatter:on

		private final float start;
		private final float end;
		private final float reserve;

		FogType(final float start, final float end, final float reserve) {
			this.start = start;
			this.end = end;
			this.reserve = reserve;
		}

		public float getStart() {
			return this.start;
		}

		public float getEnd() {
			return this.end;
		}

		public float getReserve() {
			return this.reserve;
		}
	}

	protected int fogDay = -1;
	protected boolean doFog = false;
	protected FogType type = FogType.NORMAL;

	protected final FogResult cache = new FogResult();

	@Override
	@Nonnull
	public String getName() {
		return "MorningFogRangeCalculator";
	}

	@Override
	@Nonnull
	public FogResult calculate(@Nonnull final EntityViewRenderEvent.RenderFogEvent event) {
		this.cache.set(event);
		final float ca = Sun.celestialAngle(EnvironState.getWorld(), (float) event.getRenderPartialTicks());
		final float factor = strength(this.type, ca);
		if (factor > 0F) {
			final float end = this.cache.getEnd();
			// The terrain's start, vanilla's share of the end: the sky's own start is 0, and it thickens with the
			// terrain so it doesn't stay clear above the fog
			final float start = end * FogResult.DEFAULT_PLANE_SCALE;
			if (start > this.type.getReserve()) {
				final float shift = start * factor;
				final float newEnd = end - shift;
				if (event.getFogMode() < 0) {
					this.cache.set(0F, newEnd);
				} else {
					final float newStart = MathStuff.clamp(this.cache.getStart() - shift * 2, this.type.getReserve() + 1,
							newEnd);
					this.cache.set(newStart, newEnd);
				}
			}
		}
		return this.cache;
	}

	/**
	 * How strong a morning's fog of the given type is at a celestial angle, 0 to 1: strongest at the middle of its
	 * window, none outside it. Angles from noon to midnight (0 to 0.5) count as past 1, so a window reaching past noon
	 * (heavy fog's) fades out there rather than stopping when the angle wraps to 0.
	 */
	static float strength(@Nonnull final FogType type, final float celestialAngle) {
		if (type == FogType.NONE)
			return 0F;
		final float angle = celestialAngle < 0.5F ? celestialAngle + 1F : celestialAngle;
		if (angle < type.getStart() || angle > type.getEnd())
			return 0F;
		final float mid = (type.getStart() + type.getEnd()) / 2F;
		final float half = mid - type.getStart();
		if (half <= 0F)
			return 0F;
		return Math.max(1F - MathStuff.abs(angle - mid) / half, 0F);
	}

	@Override
	public void tick() {
		// Determine if fog is going to be done this Minecraft day
		final int day = EnvironState.getClock().getDay();
		if (this.fogDay != day) {
			final int dim = EnvironState.getDimensionId();
			this.fogDay = day;
			//@formatter:off
			final boolean doFog =
				(dim != -1 && dim != 1)
				&& (
					ModOptions.fogOptions.morningFogChance < 2
					|| XorShiftRandom.current().nextInt(ModOptions.fogOptions.morningFogChance) == 0
				);
			//@formatter:on
			this.type = doFog ? getFogType() : FogType.NONE;
		}
	}

	protected FogType getFogType() {
		return FogType.NORMAL;
	}

}
