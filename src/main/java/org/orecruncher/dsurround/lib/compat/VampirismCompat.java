// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/lib/compat/VampirismCompat.java
// 26.x not taken: its Faction API (a separate mod there) and holders; 1.12.2's Vampirism has the faction registry in
// its own API, and the faction is an object compared with VReference.VAMPIRE_FACTION

package org.orecruncher.dsurround.lib.compat;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.lib.FailSafes;

import net.minecraft.entity.Entity;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Whether an entity is one of Vampirism's vampires, a player who has joined the vampires and its converted creatures
 * included. Vampires don't breathe: Vampirism tops their air up under water, and their breath shouldn't show in the
 * cold (DynamicSurroundings2 #46). Asked of its API ({@code VampirismAPI.factionRegistry().getFaction(entity)} against
 * {@code VReference.VAMPIRE_FACTION}, as its own {@code Helper.isVampire} does) by reflection, so nothing is compiled
 * against it. Anything amiss there leaves every entity a non-vampire, logged once.
 */
@SideOnly(Side.CLIENT)
public final class VampirismCompat {

	private static boolean resolved;
	@Nullable
	private static Object registry;
	@Nullable
	private static Method getFaction;
	@Nullable
	private static Field vampireFaction;

	private VampirismCompat() {
	}

	/**
	 * Whether the entity is a vampire: always false without Vampirism
	 */
	public static boolean isVampire(@Nonnull final Entity entity) {
		if (!ModEnvironment.Vampirism.isLoaded())
			return false;
		if (!resolved)
			resolve();
		final Method method = getFaction;
		final Field vampires = vampireFaction;
		if (method == null || vampires == null)
			return false;
		try {
			return isVampireFaction(method.invoke(registry, entity), vampires.get(null));
		} catch (final ReflectiveOperationException | RuntimeException | LinkageError e) {
			getFaction = null;
			turnOff("Unable to ask Vampirism whether an entity is a vampire; vampires will breathe: %s", e);
			return false;
		}
	}

	/**
	 * Whether an entity's faction is the vampires' (either null: no)
	 */
	static boolean isVampireFaction(@Nullable final Object faction, @Nullable final Object vampires) {
		return faction != null && faction.equals(vampires);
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
			final Class<?> api = Class.forName("de.teamlapen.vampirism.api.VampirismAPI");
			registry = api.getMethod("factionRegistry").invoke(null);
			getFaction = Class.forName("de.teamlapen.vampirism.api.entity.factions.IFactionRegistry")
					.getMethod("getFaction", Entity.class);
			vampireFaction = Class.forName("de.teamlapen.vampirism.api.VReference").getField("VAMPIRE_FACTION");
		} catch (final ReflectiveOperationException | RuntimeException | LinkageError e) {
			registry = null;
			getFaction = null;
			vampireFaction = null;
			turnOff("Unable to reach Vampirism's API; vampires will breathe: %s", e);
		}
	}
}
