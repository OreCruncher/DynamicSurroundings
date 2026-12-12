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
package org.orecruncher.dsurround.registry.sound;

import java.util.Locale;

import javax.annotation.Nullable;

import net.minecraft.util.SoundCategory;

/**
 * A sound category by name, as sounds.json, a config's sound metadata, a factory or an acoustic writes it: 1.12.2's
 * ("music", "block") or the 26.x line's, as its configs and resource packs write them (its enum's names, in capitals,
 * plural where 1.12.2's are not: "BLOCKS"), in any case. Read in one place: the metadata and factories took 1.12.2's
 * names only, so a factory's "BLOCKS" or "HOSTILE" from a 26.x pack played as if it gave none.
 */
public final class SoundCategories {

	private SoundCategories() {
	}

	/**
	 * The category of that name, or null if there is none (or no name)
	 */
	@Nullable
	public static SoundCategory byName(@Nullable final String name) {
		if (name == null)
			return null;
		final String lower = name.trim().toLowerCase(Locale.ROOT);
		final SoundCategory category = SoundCategory.getByName(lower);
		if (category != null)
			return category;
		switch (lower) {
			case "blocks":
				return SoundCategory.BLOCKS;
			case "players":
				return SoundCategory.PLAYERS;
			case "records":
				return SoundCategory.RECORDS;
			default:
				return null;
		}
	}
}
