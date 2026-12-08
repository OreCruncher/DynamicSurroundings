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

import org.orecruncher.dsurround.client.handlers.EnvironStateHandler.EnvironState;
import org.orecruncher.dsurround.client.handlers.scanners.BiomeSurvey;
import org.orecruncher.dsurround.client.weather.Weather;
import org.orecruncher.dsurround.registry.biome.BiomeInfo;
import org.orecruncher.lib.math.MathStuff;

import it.unimi.dsi.fastutil.objects.Reference2IntMap;
import net.minecraft.entity.EntityLivingBase;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Fog from the biomes around the player: their fog densities averaged over the 41 by 41 columns of the shared biome
 * survey, and a dust storm's in dusty biomes. The survey moves a block at a time, a row of columns coming in and one
 * going out, so its averages are eased ({@link EasedValue}) toward where it says, rather than taken as they come: taken
 * at once, each block walked near a biome's edge moved the fog's end by a few blocks in one frame.
 */
@SideOnly(Side.CLIENT)
public class BiomeFogRangeCalculator extends VanillaFogRangeCalculator {

	protected static final float DUST_FOG_IMPACT = 0.9F;

	// The share of the way it goes each tick: a step of the survey (a block walked, every 4 or 5 ticks at a walk) is
	// spread over a second or so, so a walk glides; a whole biome's change settles in about 3 seconds
	static final float EASE_PER_TICK = 0.05F;
	// A move of more than this in a tick (a teleport) takes the new place as it is
	static final int SNAP_DISTANCE = 32;

	// The survey's average part (1 where a biome has no fog of its own) without rain, and in rain: the parts of the
	// biomes without dust, and the share of the columns with it, whose part follows the storm as it is drawn
	private final EasedValue dry = new EasedValue(EASE_PER_TICK);
	private final EasedValue wetBase = new EasedValue(EASE_PER_TICK);
	private final EasedValue dustShare = new EasedValue(EASE_PER_TICK);
	private int lastX;
	private int lastZ;

	protected final FogResult cached = new FogResult();
	protected final WeatherExposure exposure;

	public BiomeFogRangeCalculator(@Nonnull final WeatherExposure exposure) {
		this.exposure = exposure;
	}

	@Override
	@Nonnull
	public String getName() {
		return "BiomeFogRangeCalculator";
	}

	@Override
	@Nonnull
	public FogResult calculate(@Nonnull final EntityViewRenderEvent.RenderFogEvent event) {
		this.cached.set(event);
		if (!this.dry.started())
			return this.cached;

		final float partialTicks = (float) event.getRenderPartialTicks();
		final float average;
		if (Weather.isRaining()) {
			// The dust storm's part as far as the player is out in it: caves and buildings keep the dust out
			final float rainStr = Weather.getIntensityLevel() * this.exposure.get(partialTicks);
			average = this.wetBase.get(partialTicks)
					+ this.dustShare.get(partialTicks) * (1F - DUST_FOG_IMPACT * rainStr);
		} else {
			average = this.dry.get(partialTicks);
		}

		final float rangeConst = Math.max(240, event.getFarPlaneDistance() - 16);
		final float farPlaneDistance = Math.min(average * rangeConst, event.getFarPlaneDistance());
		final float farPlaneDistanceScale = 0.1F * (1F - average) + 0.75F * average;
		this.cached.set(event.getFogMode(), farPlaneDistance, farPlaneDistanceScale);
		return this.cached;
	}

	@Override
	public void tick() {
		final EntityLivingBase player = EnvironState.getPlayer();
		final int playerX = MathStuff.floor(player.posX);
		final int playerZ = MathStuff.floor(player.posZ);

		// The biomes of the 41 by 41 columns around the player, counted (shared with the biome scanner, kept as the
		// player moves)
		final BiomeSurvey survey = BiomeSurvey.near();
		survey.update(EnvironState.getWorld(), playerX, playerZ);

		float dryParts = 0F;
		float wetParts = 0F;
		int dusty = 0;
		for (final Reference2IntMap.Entry<BiomeInfo> e : survey.counts().reference2IntEntrySet()) {
			final BiomeInfo biome = e.getKey();
			final int count = e.getIntValue();
			final float part = biome.getHasFog() ? biome.getFogDensity() : 1F;
			dryParts += part * count;
			if (biome.getHasDust())
				dusty += count;
			else
				wetParts += part * count;
		}

		// Every column has a part
		final float area = survey.area();
		final boolean teleported = Math.abs(playerX - this.lastX) > SNAP_DISTANCE
				|| Math.abs(playerZ - this.lastZ) > SNAP_DISTANCE;
		this.lastX = playerX;
		this.lastZ = playerZ;
		if (teleported) {
			this.dry.snap(dryParts / area);
			this.wetBase.snap(wetParts / area);
			this.dustShare.snap(dusty / area);
		} else {
			this.dry.step(dryParts / area);
			this.wetBase.step(wetParts / area);
			this.dustShare.step(dusty / area);
		}
	}
}
