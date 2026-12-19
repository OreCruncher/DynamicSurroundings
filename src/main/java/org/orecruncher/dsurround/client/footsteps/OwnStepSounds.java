// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.client.footsteps;

import javax.annotation.Nonnull;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Whether a mob plays a step sound of its own: its class, or one between it and {@link Entity}, overrides
 * {@code Entity.playStepSound}, as skeletons (bone clinks) and zombies (a shuffle) do, playing their own sound in
 * place of the block's. The mod's footsteps leave the game's steps on for those, and play under them; for the rest
 * the game's step is only the block's, which the mod's replace (DynamicSurroundings2 #70). Mods' mobs built on those
 * classes, or overriding it themselves, are found the same way.
 */
@SideOnly(Side.CLIENT)
public final class OwnStepSounds {

	// Entity.playStepSound(BlockPos, Block): its readable name in development, its SRG name in a released game
	private static final String[] NAMES = { "playStepSound", "func_180429_a" };

	private static final ClassValue<Boolean> OWN = new ClassValue<Boolean>() {
		@Override
		protected Boolean computeValue(@Nonnull final Class<?> type) {
			return overrides(type);
		}
	};

	private OwnStepSounds() {
	}

	/**
	 * Whether this kind of mob plays a step sound of its own (worked out once a class)
	 */
	public static boolean of(@Nonnull final Class<? extends Entity> type) {
		return OWN.get(type);
	}

	static boolean overrides(@Nonnull final Class<?> type) {
		for (Class<?> c = type; c != null && c != Entity.class; c = c.getSuperclass())
			for (final String name : NAMES) {
				try {
					c.getDeclaredMethod(name, BlockPos.class, Block.class);
					return true;
				} catch (final NoSuchMethodException ignored) {
					// not declared here
				} catch (final LinkageError | SecurityException e) {
					// A mod's class that can't be looked into: treat it as playing the block's step
					return false;
				}
			}
		return false;
	}
}
