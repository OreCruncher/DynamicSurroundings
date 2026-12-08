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

import net.minecraft.potion.PotionEffect;
import org.orecruncher.dsurround.client.handlers.EnvironStateHandler.EnvironState;
import org.orecruncher.dsurround.client.handlers.scanners.BiomeSurvey;
import org.orecruncher.dsurround.client.weather.Weather;
import org.orecruncher.dsurround.registry.biome.BiomeInfo;
import org.orecruncher.lib.Color;
import org.orecruncher.lib.math.MathStuff;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;
import it.unimi.dsi.fastutil.objects.Reference2IntMap;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.MobEffects;
import net.minecraft.world.World;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.common.ForgeModContainer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The fog's color from the biomes around the player: the fog and dust colors of the biomes in Forge's sky blend square,
 * mixed with the game's color by the share of the columns that have one. The square moves a block at a time, so the
 * mix is eased ({@link EasedValue}) toward where it says, as the biome fog's range is: taken at once, each block walked
 * near a biome's edge shifted the color in one frame.
 */
@SideOnly(Side.CLIENT)
public class BiomeFogColorCalculator extends VanillaFogColorCalculator {

	// The share of the columns with a color of their own, and their colors summed over the whole square (each column's
	// color times its share): eased apart, the color read back as their ratio stays the biomes' average while the share
	// fades
	private final EasedValue share = new EasedValue(BiomeFogRangeCalculator.EASE_PER_TICK);
	private final EasedValue red = new EasedValue(BiomeFogRangeCalculator.EASE_PER_TICK);
	private final EasedValue green = new EasedValue(BiomeFogRangeCalculator.EASE_PER_TICK);
	private final EasedValue blue = new EasedValue(BiomeFogRangeCalculator.EASE_PER_TICK);
	private int lastX;
	private int lastZ;

	// Below this share the biomes' color is left out
	private static final float NO_SHARE = 1.0E-4F;

	@Override
	public void tick() {
		final EntityLivingBase player = EnvironState.getPlayer();
		final int playerX = MathStuff.floor(player.posX);
		final int playerZ = MathStuff.floor(player.posZ);

		// ForgeHooksClient.getSkyBlendColour()
		final GameSettings settings = Minecraft.getMinecraft().gameSettings;
		final int[] ranges = ForgeModContainer.blendRanges;
		int distance = 6;
		if (settings.fancyGraphics && ranges.length > 0) {
			distance = ranges[MathStuff.clamp(settings.renderDistanceChunks, 0, ranges.length - 1)];
		}

		float weight = 0F;
		float r = 0F;
		float g = 0F;
		float b = 0F;
		if (distance > 0) {
			// The biomes of the blend range's square around the player, counted, kept as the player moves
			final BiomeSurvey survey = BiomeSurvey.ofRadius(distance);
			survey.update(EnvironState.getWorld(), playerX, playerZ);

			for (final Reference2IntMap.Entry<BiomeInfo> e : survey.counts().reference2IntEntrySet()) {
				final BiomeInfo biome = e.getKey();
				final Color color;

				// Fetch the color we are dealing with.
				if (biome.getHasDust()) {
					color = biome.getDustColor();
				} else if (biome.getHasFog()) {
					color = biome.getFogColor();
				} else {
					color = null;
				}

				if (color != null) {
					final int count = e.getIntValue();
					r += color.red * count;
					g += color.green * count;
					b += color.blue * count;
					weight += count;
				}
			}

			final float area = survey.area();
			weight /= area;
			r /= area;
			g /= area;
			b /= area;
		}

		final boolean teleported = Math.abs(playerX - this.lastX) > BiomeFogRangeCalculator.SNAP_DISTANCE
				|| Math.abs(playerZ - this.lastZ) > BiomeFogRangeCalculator.SNAP_DISTANCE;
		this.lastX = playerX;
		this.lastZ = playerZ;
		if (teleported) {
			this.share.snap(weight);
			this.red.snap(r);
			this.green.snap(g);
			this.blue.snap(b);
		} else {
			this.share.step(weight);
			this.red.step(r);
			this.green.step(g);
			this.blue.step(b);
		}
	}

	@Override
	@Nonnull
	public Color calculate(@Nonnull final EntityViewRenderEvent.FogColors event) {

		final float partialTicks = (float) event.getRenderPartialTicks();
		final float biomeShare = this.share.started() ? this.share.get(partialTicks) : 0F;

		// If we have nothing then just return whatever Vanilla wanted
		if (biomeShare < NO_SHARE)
			return super.calculate(event);

		final EntityLivingBase player = EnvironState.getPlayer();
		final World world = EnvironState.getWorld();

		// WorldProvider.getFogColor() - need to calculate the scale based
		// on sunlight and stuff. Not where there is no surface (the Nether): its sun stands still at midnight, which
		// took any fog color set for it down to almost black, and the Nether's provider doesn't scale it (#598)
		final float baseScale;
		if (world.provider.isSurfaceWorld()) {
			final float celestialAngle = world.getCelestialAngle(partialTicks);
			baseScale = MathStuff.clamp(MathStuff.cos(celestialAngle * MathStuff.PI_F * 2.0F) * 2.0F + 0.5F, 0, 1);
		} else {
			baseScale = 1F;
		}

		double rScale = baseScale * 0.94F + 0.06F;
		double gScale = baseScale * 0.94F + 0.06F;
		double bScale = baseScale * 0.91F + 0.09F;

		// EntityRenderer.updateFogColor() - adjust the scale further
		// based on rain and thunder.
		final float rainStrength = Weather.getIntensityLevel();
		if (rainStrength > 0) {
			rScale *= 1 - rainStrength * 0.5f;
			gScale *= 1 - rainStrength * 0.5f;
			bScale *= 1 - rainStrength * 0.4f;
		}

		final float thunderStrength = Weather.getThunderStrength();
		if (thunderStrength > 0) {
			rScale *= 1 - thunderStrength * 0.5f;
			gScale *= 1 - thunderStrength * 0.5f;
			bScale *= 1 - thunderStrength * 0.5f;
		}

		// The biomes' average color: their summed colors over their share of the square
		final Color fogColor = new Color(this.red.get(partialTicks), this.green.get(partialTicks),
				this.blue.get(partialTicks));
		fogColor.scale((float) (rScale / biomeShare), (float) (gScale / biomeShare), (float) (bScale / biomeShare));

		final Color processedColor = applyPlayerEffects(world, player, fogColor, partialTicks);
		final Color vanillaColor = super.calculate(event);

		processedColor.scale(biomeShare);
		vanillaColor.scale(1F - biomeShare);
		return processedColor.add(vanillaColor);
	}

	protected Color applyPlayerEffects(@Nonnull final World world, @Nonnull final EntityLivingBase player,
			@Nonnull final Color fogColor, final float renderPartialTicks) {
		float darkScale = (float) ((player.lastTickPosY + (player.posY - player.lastTickPosY) * renderPartialTicks)
				* world.provider.getVoidFogYFactor());

		// EntityRenderer.updateFogColor() - If the player is blind need to
		// darken it further
		PotionEffect potionEffect = player.getActivePotionEffect(MobEffects.BLINDNESS);
		if (potionEffect != null) {
			final int duration = potionEffect.getDuration();
			darkScale *= (duration < 20) ? (1 - duration / 20f) : 0;
		}

		if (darkScale < 1) {
			darkScale = (darkScale < 0) ? 0 : darkScale * darkScale;
			fogColor.scale(darkScale);
		}

		// EntityRenderer.updateFogColor() - If the player has night vision going
		// need to lighten it a bit
		potionEffect = player.getActivePotionEffect(MobEffects.NIGHT_VISION);
		if (potionEffect != null) {
			final int duration = potionEffect.getDuration();
			final float brightness = (duration > 200) ? 1
					: 0.7f + MathStuff.sin((duration - renderPartialTicks) * MathStuff.PI_F * 0.2f) * 0.3f;

			float scale = 1 / fogColor.red;
			scale = Math.min(scale, 1F / fogColor.green);
			scale = Math.min(scale, 1F / fogColor.blue);

			return fogColor.scale((1F - brightness) + scale * brightness);
		}

		return fogColor;
	}
}
