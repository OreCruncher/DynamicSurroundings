// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/lib/time/DayCycle.java (fixedSunAngle)
// 26.x not taken: one method there (DayCycle.getCelestialAngle) every reader goes through; here the game's own
// World.getCelestialAngle is read in several places, so each goes through this class instead

package org.orecruncher.dsurround.lib;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.capabilities.CapabilityDimensionInfo;
import org.orecruncher.dsurround.capabilities.dimension.IDimensionInfo;
import org.orecruncher.lib.DiurnalUtils;
import org.orecruncher.lib.DiurnalUtils.DayCycle;
import org.orecruncher.lib.math.MathStuff;

import net.minecraft.world.World;

/**
 * Where the sun is for the mod's effects: the game's, unless the dimension holds it (sunAngle in dimensions.json, for
 * a dimension whose sun never moves: the Twilight Forest's is held at 81 degrees, which read as sunset forever, under
 * a dark starry sky). Only the mod's effects and scripts read it; nothing of the game's.
 */
public final class Sun {

	private Sun() {
	}

	/**
	 * The sun's angle as World.getCelestialAngle gives it, 0 to 1 from noon (0.5 midnight), or the dimension's
	 */
	public static float celestialAngle(@Nonnull final World world, final float partialTicks) {
		final Float fixed = fixedDegrees(world);
		return fixed != null ? fixed / 360F : world.getCelestialAngle(partialTicks);
	}

	/**
	 * The time of day, as DiurnalUtils.getCycle works it out, from the dimension's sun where it holds one
	 */
	@Nonnull
	public static DayCycle cycle(@Nonnull final World world) {
		final Float fixed = fixedDegrees(world);
		if (fixed == null)
			return DiurnalUtils.getCycle(world);
		if (world.provider == null || world.provider.isNether() || !world.provider.hasSkyLight())
			return DayCycle.NO_SKY;
		return cycleAt(fixed / 360F);
	}

	/**
	 * The time of day at a celestial angle (0 to 1 from noon) in clear weather: the sun's brightness as
	 * World.getSunBrightnessFactor works it out, read as DiurnalUtils.getCycle reads it
	 */
	@Nonnull
	public static DayCycle cycleAt(final float celestialAngle) {
		final float radians = celestialAngle * MathStuff.PI_F * 2F;
		float dark = 1F - (MathStuff.cos(radians) * 2F + 0.2F);
		dark = MathStuff.clamp(dark, 0F, 1F);
		final float brightness = 1F - dark;
		if (brightness > 0.6F)
			return DayCycle.DAYTIME;
		if (brightness < 0.1F)
			return DayCycle.NIGHTTIME;
		return MathStuff.sin(radians) > 0F ? DayCycle.SUNSET : DayCycle.SUNRISE;
	}

	/**
	 * Where the dimension holds the sun, in degrees from noon (its sunAngle in the dimension configs), or null for the
	 * game's own sun
	 */
	@Nullable
	public static Float fixedDegrees(@Nonnull final World world) {
		final IDimensionInfo info = CapabilityDimensionInfo.getCapability(world);
		return info != null ? info.sunAngle() : null;
	}
}
