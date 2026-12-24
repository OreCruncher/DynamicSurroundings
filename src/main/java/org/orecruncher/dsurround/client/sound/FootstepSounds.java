/*
 * This file is part of Dynamic Surroundings, licensed under the MIT License (MIT).
 *
 * Copyright (c) OreCruncher, Abastro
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
// 26.x source: common/src/main/java/org/orecruncher/dsurround/sound/FootstepSounds.java @ c5c3773e2e
// 26.x not taken: c5c3773e its accents' weak set: an accent here is marked on its own instance (SoundInstance.setVolumeCategory), nothing kept
package org.orecruncher.dsurround.client.sound;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

import javax.annotation.Nonnull;

import com.google.common.collect.ImmutableSet;

import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.orecruncher.dsurround.lib.Lifetime;

/**
 * Which sounds are footsteps, for the Footsteps volume: every block's step sound, a mob's own ({@code entity.zombie.step}),
 * and those the sound metadata puts among the footsteps. The mod's own footsteps (its acoustics and accents) are marked
 * as they are played ({@link SoundInstance#setVolumeCategory}).
 */
@SideOnly(Side.CLIENT)
public final class FootstepSounds {

	// A mob's own step sound: entity.zombie.step, entity.horse.step_wood
	private static final Pattern ENTITY_STEP = Pattern.compile("entity\\..+\\.step(_[a-z0-9_]+)?");

	// The block step sounds and those the metadata puts among the footsteps, as of the last load
	@Lifetime(value = Lifetime.Scope.GAME, note = "replaced as the configs load")
	private static volatile Set<ResourceLocation> steps = ImmutableSet.of();

	private FootstepSounds() {
	}

	/**
	 * Gathers every block's step sound, from every state (a block's sound type can depend on its state), with the
	 * sounds the metadata puts among the footsteps. Called as the sound registry completes, once every mod's blocks are
	 * registered.
	 *
	 * @param tagged the sounds given {@code "ds_volume_category": "footsteps"}
	 */
	public static void rebuild(@Nonnull final Collection<ResourceLocation> tagged) {
		final Set<ResourceLocation> found = new HashSet<>(tagged);
		for (final Block block : Block.REGISTRY) {
			for (final IBlockState state : block.getBlockState().getValidStates()) {
				try {
					final SoundType type = block.getSoundType(state, null, null, null);
					if (type != null)
						found.add(type.getStepSound().getSoundName());
				} catch (final VirtualMachineError e) {
					throw e;
				} catch (final Throwable t) {
					// A mod's block that needs a world to answer: its plain sound type
					try {
						@SuppressWarnings("deprecation")
						final SoundType type = block.getSoundType();
						if (type != null)
							found.add(type.getStepSound().getSoundName());
					} catch (final VirtualMachineError e) {
						throw e;
					} catch (final Throwable ignored) {
						// None to be had: its step sound counts only if tagged
					}
				}
			}
		}
		steps = ImmutableSet.copyOf(found);
	}

	/**
	 * Whether a sound, by its id, is a footstep: a block's, a mob's or a tagged one
	 */
	public static boolean isStep(@Nonnull final ResourceLocation id) {
		return isStep(id, steps);
	}

	/**
	 * Whether a sound, by its id, is a footstep, given the block step sounds and the tagged ones
	 */
	static boolean isStep(@Nonnull final ResourceLocation id, @Nonnull final Set<ResourceLocation> steps) {
		return steps.contains(id) || isEntityStep(id.getResourcePath());
	}

	/**
	 * A mob's own step sound. Asked for each sound playing while a category's volume is turned down: the pattern runs
	 * only for a path that could match it, which most don't
	 */
	private static boolean isEntityStep(@Nonnull final String path) {
		return path.startsWith("entity.") && path.contains(".step") && ENTITY_STEP.matcher(path).matches();
	}

	/**
	 * The block step sounds and the tagged ones as of the last load, for tests
	 */
	static Set<ResourceLocation> steps() {
		return steps;
	}
}
