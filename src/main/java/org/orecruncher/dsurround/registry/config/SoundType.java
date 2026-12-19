/* This file is part of Dynamic Surroundings, licensed under the MIT License (MIT).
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

package org.orecruncher.dsurround.registry.config;

import java.util.Locale;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.ModBase;

public enum SoundType {
	BACKGROUND("BACKGROUND"), SPOT("SPOT"), PERIODIC("PERIODIC"),
	// The 26.x line's music: chosen by the music manager when a song starts, not played by the biome sounds
	MUSIC("MUSIC");

	protected final String name;

	SoundType(@Nonnull final String name) {
		this.name = name;
	}

	@Nonnull
	public String getName() {
		return this.name;
	}

	@Nonnull
	public static SoundType getType(@Nullable final String soundType) {
		if (soundType == null)
			return BACKGROUND;

		// The root locale: in Turkish "periodic" upper-cased is "PERİODİC", which no type is
		try {
			return SoundType.valueOf(soundType.trim().toUpperCase(Locale.ROOT));
		} catch (final IllegalArgumentException ex) {
			ModBase.log().warn("Unknown sound type '%s'; played as a background sound", soundType);
		}
		return BACKGROUND;
	}
}