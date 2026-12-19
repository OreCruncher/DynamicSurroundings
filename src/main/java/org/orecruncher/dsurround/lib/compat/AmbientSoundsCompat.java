// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.lib.compat;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.lib.FailSafes;

import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Whether AmbientSounds (CreativeMD's, mod id {@code ambientsounds}) plays its sounds in a world's dimension, so the
 * biome tracks stand aside there only ({@link FeatureConflict#BIOME_TRACKS}). Asked of its engine as its own tick does
 * ({@code AmbientSounds.tickHandler.engine.getDimension(world)}) by reflection, so nothing is compiled against it. It
 * is silent in a dimension it has no entry for and in those its config lists as silent (both its fallback dimension,
 * named {@code silent}), in one marked {@code disable-all} (Galacticraft's moon, space and asteroids) and in one whose
 * volume its config sets to 0; and everywhere while its engine isn't loaded (it failed to read its {@code engine.json}).
 * Asked each time (its config screen changes a dimension's volume, its reload command makes another engine), as
 * seldom as the biome sounds scan. Anything amiss there leaves it taken as silent, so ours play, logged once.
 */
@SideOnly(Side.CLIENT)
public final class AmbientSoundsCompat {

	/**
	 * The name of AmbientSounds' fallback dimension, where it plays nothing
	 */
	static final String SILENT = "silent";

	private static boolean resolved;
	private static boolean failed;
	@Nullable
	private static Field tickHandler;
	@Nullable
	private static Field engineField;
	@Nullable
	private static Method getDimension;
	@Nullable
	private static Field nameField;
	@Nullable
	private static Field disableAllField;
	@Nullable
	private static Field volumeField;

	private AmbientSoundsCompat() {
	}

	/**
	 * Whether AmbientSounds plays its sounds in the world's dimension: always false without it
	 */
	public static boolean playsIn(@Nonnull final World world) {
		if (!ModEnvironment.AmbientSounds.isLoaded() || failed)
			return false;
		if (!resolved)
			resolve();
		if (failed)
			return false;
		try {
			final Object handler = tickHandler.get(null);
			final Object engine = handler == null ? null : engineField.get(handler);
			if (engine == null)
				return false;
			final Object dim = getDimension.invoke(engine, world);
			return dim != null && plays((String) nameField.get(dim), disableAllField.getBoolean(dim),
					volumeField.getDouble(dim));
		} catch (final ReflectiveOperationException | RuntimeException | LinkageError e) {
			failed = true;
			turnOff("Unable to ask AmbientSounds where it plays; the biome tracks will play: %s", e);
			return false;
		}
	}

	/**
	 * Whether AmbientSounds plays in a dimension of its: not its silent fallback, not all of it disabled, not turned
	 * down to nothing
	 */
	static boolean plays(@Nullable final String name, final boolean disableAll, final double volume) {
		return !SILENT.equals(name) && !disableAll && volume > 0D;
	}

	/**
	 * Logs why, once (it stays off), and lists it in {@code /dsconflicts}
	 */
	private static void turnOff(@Nonnull final String format, @Nonnull final Object... args) {
		final String message = String.format(format, args);
		ModBase.log().warn("%s", message);
		FailSafes.turnedOff(message);
	}

	private static void resolve() {
		resolved = true;
		try {
			final Class<?> mod = Class.forName("com.creativemd.ambientsounds.AmbientSounds");
			tickHandler = mod.getField("tickHandler");
			engineField = Class.forName("com.creativemd.ambientsounds.AmbientTickHandler").getField("engine");
			getDimension = Class.forName("com.creativemd.ambientsounds.AmbientEngine").getMethod("getDimension",
					World.class);
			final Class<?> dimension = Class.forName("com.creativemd.ambientsounds.AmbientDimension");
			nameField = dimension.getField("name");
			disableAllField = dimension.getField("disableAll");
			volumeField = dimension.getField("volumeSetting");
		} catch (final ReflectiveOperationException | RuntimeException | LinkageError e) {
			failed = true;
			turnOff("Unable to reach AmbientSounds' engine; the biome tracks will play: %s", e);
		}
	}
}
