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
// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/systems/WaterStepEffectSystem.java @ d3c3c35165

package org.orecruncher.dsurround.client.fx.particle.system;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToDoubleFunction;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.client.sound.PositionedEmitter;
import org.orecruncher.dsurround.client.sound.Sounds;
import org.orecruncher.dsurround.lib.random.Randomizer;

import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The gentle burble of the steps nearest the player (see {@link ParticleWaterStep}), from the 26.x line's
 * WaterStepEffectSystem: the quietest waterfall sound (waterfall.1), looping at the {@link #SOUND_CAP} steps nearest
 * the player within {@link #SOUND_RANGE_SQ}, at a pitch of 0.8 to 1.2 each. Waterfall Cutoff turns them off as it does
 * a waterfall one block high. Ticked by the particle system handler, as the waterfalls' are. Client thread only.
 */
@SideOnly(Side.CLIENT)
public final class WaterStepSounds {

	// The steps nearest the player, within SOUND_RANGE, play a sound; how often, in ticks, which ones is worked out
	static final int SOUND_CAP = 6;
	static final double SOUND_RANGE_SQ = 16 * 16;
	static final int SOUND_CHECK_INTERVAL = 10;

	private static final Set<ParticleWaterStep> STEPS = new ReferenceOpenHashSet<>();
	private static final Map<ParticleWaterStep, PositionedEmitter> SOUNDS = new Reference2ObjectOpenHashMap<>();
	private static int ticks;

	private WaterStepSounds() {
	}

	/**
	 * The steps to hear: up to {@code cap} of those within {@code rangeSq}, the nearest
	 */
	@Nonnull
	static <T> List<T> chooseNearest(@Nonnull final Collection<T> steps, @Nonnull final ToDoubleFunction<T> distanceSq,
			final int cap, final double rangeSq) {
		final List<T> near = new ArrayList<>();
		for (final T step : steps)
			if (distanceSq.applyAsDouble(step) <= rangeSq)
				near.add(step);
		if (near.size() > cap) {
			near.sort((a, b) -> Double.compare(distanceSq.applyAsDouble(a), distanceSq.applyAsDouble(b)));
			near.subList(cap, near.size()).clear();
		}
		return near;
	}

	/**
	 * Whether steps are heard at the Waterfall Cutoff option: a step is a drop of one block, a waterfall of strength 1
	 */
	static boolean heard(final int cutoff) {
		return WaterfallSounds.cutoffScale(1) >= cutoff;
	}

	static void track(@Nonnull final ParticleWaterStep step) {
		STEPS.add(step);
	}

	static void untrack(@Nonnull final ParticleWaterStep step) {
		STEPS.remove(step);
		final PositionedEmitter emitter = SOUNDS.remove(step);
		if (emitter != null)
			emitter.stop();
	}

	/**
	 * Stops every step sound and forgets the steps (disconnecting)
	 */
	public static void clear() {
		SOUNDS.values().forEach(PositionedEmitter::stop);
		SOUNDS.clear();
		STEPS.clear();
	}

	/**
	 * Keeps the sounds playing, and every {@link #SOUND_CHECK_INTERVAL} ticks works out which steps are heard,
	 * starting and stopping sounds to match
	 */
	public static void update(@Nonnull final EntityPlayer player) {
		if (STEPS.isEmpty() && SOUNDS.isEmpty())
			return;
		if (++ticks % SOUND_CHECK_INTERVAL == 0)
			choose(player.getPositionEyes(1F));
		SOUNDS.values().forEach(PositionedEmitter::update);
	}

	private static void choose(@Nonnull final Vec3d listener) {
		final List<ParticleWaterStep> heard = heard(ModOptions.waterfallOptions.waterfallCutoff)
				? chooseNearest(STEPS, s -> s.distanceSq(listener), SOUND_CAP, SOUND_RANGE_SQ)
				: new ArrayList<>();
		final Set<ParticleWaterStep> keep = new ReferenceOpenHashSet<>(heard);
		SOUNDS.entrySet().removeIf(e -> {
			if (keep.contains(e.getKey()))
				return false;
			e.getValue().stop();
			return true;
		});
		for (final ParticleWaterStep step : heard) {
			if (!SOUNDS.containsKey(step)) {
				final PositionedEmitter emitter = new PositionedEmitter(Sounds.WATERFALL1, step.getLocation());
				emitter.setPitch(Randomizer.current().nextFloat(0.8F, 1.2F));
				SOUNDS.put(step, emitter);
			}
		}
	}

	/**
	 * Whether the step's loop is one of those playing, for the diagnostics overlay's EFFECTS page
	 */
	public static boolean isPlaying(@Nonnull final ParticleWaterStep step) {
		return SOUNDS.containsKey(step);
	}

	/**
	 * For the diagnostics overlay: steps with froth, and how many are heard
	 */
	@Nonnull
	public static String diagnostic() {
		return String.format("Water steps: %d, sounds %d", STEPS.size(), SOUNDS.size());
	}
}
