// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.api;

import javax.annotation.Nullable;

import org.orecruncher.dsurround.lib.Sun;

import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Where the sun is held in the client's dimension, for other mods: Dynamic Surroundings: HUDs' clock asks it by
 * reflection, so it needs no build dependency on this mod. Keep the class's name and the method's signature: a mod
 * asking an older Dynamic Surroundings finds no such method and goes without.
 * <p>
 * A dimension whose sun never moves can have one held for this mod's effects (its {@code sunAngle} in the dimension
 * configs: the Twilight Forest's is midnight, under its starry sky), so the time of day, the biome sounds and the sky
 * effects follow it; a clock showing the time follows it too.
 */
@SideOnly(Side.CLIENT)
public final class ClientSky {

	private ClientSky() {
	}

	/**
	 * The sun's angle held in a client world's dimension, in degrees: 0 noon, 90 sunset, 180 midnight, 270 sunrise;
	 * NaN where the game's own sun is used. Client thread only.
	 */
	public static float heldSunAngle(@Nullable final World world) {
		if (world == null)
			return Float.NaN;
		final Float held = Sun.fixedDegrees(world);
		return held != null ? held : Float.NaN;
	}
}
