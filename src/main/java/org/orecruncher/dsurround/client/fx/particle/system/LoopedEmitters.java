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

package org.orecruncher.dsurround.client.fx.particle.system;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.client.sound.PositionedEmitter;

import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Looping sounds for some of many sources (the waterfalls, the water steps): the sources alive are tracked, and every
 * few ticks those to hear are chosen, their loops started and the rest stopped. Client thread only.
 *
 * @param <T> a source, by identity
 */
@SideOnly(Side.CLIENT)
final class LoopedEmitters<T> {

	private final Set<T> sources = new ReferenceOpenHashSet<>();
	private final Map<T, PositionedEmitter> playing = new Reference2ObjectOpenHashMap<>();
	private final int checkInterval;
	private int ticks;

	/**
	 * @param checkInterval how often, in ticks, which sources are heard is worked out
	 */
	LoopedEmitters(final int checkInterval) {
		this.checkInterval = checkInterval;
	}

	/**
	 * A source that is alive (idempotent)
	 */
	void track(@Nonnull final T source) {
		this.sources.add(source);
	}

	/**
	 * A source that has gone: its sound stops
	 */
	void untrack(@Nonnull final T source) {
		this.sources.remove(source);
		stop(source);
	}

	/**
	 * Stops a source's sound, if it has one; the next check may start it again
	 */
	void stop(@Nonnull final T source) {
		final PositionedEmitter emitter = this.playing.remove(source);
		if (emitter != null)
			emitter.stop();
	}

	/**
	 * Stops every sound and forgets the sources (disconnecting)
	 */
	void clear() {
		this.playing.values().forEach(PositionedEmitter::stop);
		this.playing.clear();
		this.sources.clear();
	}

	/**
	 * Keeps the sounds playing, and every few ticks has {@code choose} work out which sources are heard from the
	 * player's eyes, then {@link #play} them
	 */
	void update(@Nonnull final EntityPlayer player, @Nonnull final Consumer<Vec3d> choose) {
		if (this.sources.isEmpty() && this.playing.isEmpty())
			return;
		if (++this.ticks % this.checkInterval == 0)
			choose.accept(player.getPositionEyes(1F));
		this.playing.values().forEach(PositionedEmitter::update);
	}

	/**
	 * The sources tracked, to choose from
	 */
	@Nonnull
	Set<T> sources() {
		return this.sources;
	}

	/**
	 * Plays these sources' loops and no others: a sound is started for each that hasn't one, and stopped for each
	 * that isn't among them
	 */
	void play(@Nonnull final List<T> heard, @Nonnull final Function<T, PositionedEmitter> start) {
		final Set<T> keep = new ReferenceOpenHashSet<>(heard);
		this.playing.entrySet().removeIf(e -> {
			if (keep.contains(e.getKey()))
				return false;
			e.getValue().stop();
			return true;
		});
		for (final T source : heard)
			if (!this.playing.containsKey(source))
				this.playing.put(source, start.apply(source));
	}

	boolean isPlaying(@Nonnull final T source) {
		return this.playing.containsKey(source);
	}

	int tracked() {
		return this.sources.size();
	}

	int playingCount() {
		return this.playing.size();
	}
}
