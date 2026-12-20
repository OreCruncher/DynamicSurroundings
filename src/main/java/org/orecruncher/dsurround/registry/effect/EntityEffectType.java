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
// 26.x source: common/src/main/java/org/orecruncher/dsurround/config/EntityEffectType.java @ 1dcc8b13d5
// 26.x not taken: 6b279e0c91 water bob rings go to every entity here through their own filter, not by type
// 26.x not taken: 47af0a0588 water splash rings the same

package org.orecruncher.dsurround.registry.effect;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.registry.tags.EntityTags;

/**
 * The entity effects a tag gives, named as the 26.x line's: each with the entity tags that give it, and the word an
 * entities.json "effects" list used for it before the tags. 26.x's own types make their effects; here the effect
 * factories ask {@link EntityEffectInfo#has}. Only those 1.12.2 has: no animal breath, brush steps or jump sound; the
 * burning, health popoffs and water rings go to every entity that can have them, as before.
 */
public enum EntityEffectType {

	BOW_PULL("bow_pull", "bow", EntityTags.BOW_PULL),
	FROST_BREATH("frost_breath", "breath", EntityTags.FROST_BREATH),
	ITEM_SWING("item_swing", "swing", EntityTags.ITEM_SWING),
	PLAYER_TOOLBAR("player_toolbar", "toolbar", EntityTags.TOOLBAR),
	// The footsteps as well as their prints: one effect here, whatever the style
	FOOTPRINTS("footprints", "footprint", EntityTags.FOOTPRINTS_SQUARE, EntityTags.FOOTPRINTS_PAW,
			EntityTags.FOOTPRINTS_HOOF, EntityTags.FOOTPRINTS_BIRD);

	/**
	 * The word entities.json used for the chat effect, which lines in entity_chat.json now stand for: passed over
	 */
	public static final String OLD_CHAT = "chat";

	private final String name;
	private final String oldName;
	private final List<String> tags;

	EntityEffectType(@Nonnull final String name, @Nonnull final String oldName, @Nonnull final String... tags) {
		this.name = name;
		this.oldName = oldName;
		this.tags = Collections.unmodifiableList(Arrays.asList(tags));
	}

	@Nonnull
	public String getName() {
		return this.name;
	}

	/**
	 * The word an entities.json "effects" list has for it
	 */
	@Nonnull
	public String getOldName() {
		return this.oldName;
	}

	/**
	 * The entity tags any of which gives it
	 */
	@Nonnull
	public List<String> getTags() {
		return this.tags;
	}

	/**
	 * The effect an entities.json "effects" word names, or null for one that names none
	 */
	@Nullable
	public static EntityEffectType byOldName(@Nonnull final String word) {
		final String w = word.trim().toLowerCase(Locale.ROOT);
		for (final EntityEffectType type : values())
			if (type.oldName.equals(w))
				return type;
		return null;
	}
}
