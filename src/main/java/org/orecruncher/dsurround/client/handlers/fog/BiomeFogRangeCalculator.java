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
 * Scans the biome area around the player to determine the fog parameters.
 */
@SideOnly(Side.CLIENT)
public class BiomeFogRangeCalculator extends VanillaFogRangeCalculator {

	protected static final float DUST_FOG_IMPACT = 0.9F;

	private static class Context {
		public int posX;
		public int posZ;
		public float rain;
		public float lastFarPlane;
		// The survey's version the result was worked out from; -1 for none
		public int surveyVersion = -1;
		public final FogResult cached = new FogResult();

		public boolean returnCached(final int pX, final int pZ, final float r, final int version,
				@Nonnull final EntityViewRenderEvent.RenderFogEvent event) {
			return version == this.surveyVersion && pX == this.posX && pZ == this.posZ && r == this.rain
					&& this.lastFarPlane == event.getFarPlaneDistance() && this.cached.isValid(event);
		}
	}

	protected final Context[] context = { new Context(), new Context() };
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

		final EntityLivingBase player = EnvironState.getPlayer();
		final int playerX = MathStuff.floor(player.posX);
		final int playerZ = MathStuff.floor(player.posZ);
		// The dust storm's part as far as the player is out in it: caves and buildings keep the dust out
		final float rainStr = Weather.getIntensityLevel() * this.exposure.get((float) event.getRenderPartialTicks());

		final Context ctx = this.context[event.getFogMode() == -1 ? 0 : 1];

		// The biomes of the 41 by 41 columns around the player, counted (shared with the biome scanner, kept as the
		// player moves): a column whose chunk isn't loaded yet changes the version once it is
		final BiomeSurvey survey = BiomeSurvey.near();
		survey.update(EnvironState.getWorld(), playerX, playerZ);

		if (ctx.returnCached(playerX, playerZ, rainStr, survey.version(), event))
			return ctx.cached;

		float fpDistanceBiomeFog = 0F;

		final boolean isRaining = Weather.isRaining();
		ctx.rain = rainStr;
		ctx.surveyVersion = survey.version();

		for (final Reference2IntMap.Entry<BiomeInfo> e : survey.counts().reference2IntEntrySet()) {
			final BiomeInfo biome = e.getKey();
			float distancePart = 1F;
			if (isRaining && biome.getHasDust()) {
				distancePart = 1F - DUST_FOG_IMPACT * rainStr;
			} else if (biome.getHasFog()) {
				distancePart = biome.getFogDensity();
			}
			fpDistanceBiomeFog += distancePart * e.getIntValue();
		}

		// Every column has a part (1 where its biome has no fog of its own)
		final float weightMixed = survey.area();
		final float weightBiomeFog = weightMixed;
		final float weightDefault = weightMixed - weightBiomeFog;

		final float fpDistanceBiomeFogAvg = (weightBiomeFog == 0) ? 0 : fpDistanceBiomeFog / weightBiomeFog;

		final float rangeConst = Math.max(240, event.getFarPlaneDistance() - 16);
		float farPlaneDistance = (fpDistanceBiomeFog * rangeConst + event.getFarPlaneDistance() * weightDefault)
				/ weightMixed;
		final float farPlaneDistanceScaleBiome = (0.1f * (1 - fpDistanceBiomeFogAvg) + 0.75f * fpDistanceBiomeFogAvg);
		final float farPlaneDistanceScale = (farPlaneDistanceScaleBiome * weightBiomeFog + 0.75f * weightDefault)
				/ weightMixed;

		ctx.posX = playerX;
		ctx.posZ = playerZ;
		ctx.lastFarPlane = event.getFarPlaneDistance();
		farPlaneDistance = Math.min(farPlaneDistance, event.getFarPlaneDistance());

		ctx.cached.set(event.getFogMode(), farPlaneDistance, farPlaneDistanceScale);

		return ctx.cached;
	}
}
