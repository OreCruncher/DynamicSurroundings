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
// 26.x source: common/src/main/java/org/orecruncher/dsurround/tags/EntityEffectTags.java @ 1dcc8b13d5

package org.orecruncher.dsurround.registry.tags;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.orecruncher.dsurround.lib.Lifetime;

/**
 * The mod's entity tags, defined by {@code assets/<namespace>/dsconfigs/tags/entity_type/<name>.json} files (see
 * {@link TagRegistry}). The effects' are named as the 26.x line's {@code EntityEffectTags}
 * ({@code dsurround:effects/<name>}). 1.12.2 has none of the game's entity tags, so the groups 26.x takes from the
 * game ({@code #minecraft:zombies}, {@code #minecraft:skeletons}, {@code #minecraft:raiders}) are the mod's own here.
 */
public final class EntityTags {

	@Lifetime(Lifetime.Scope.GAME)
	private static final List<String> TAGS = new ArrayList<>();

	// Groups, for the effect tags and entity_chat.json to name: the zombie and skeleton families, the illagers (26.x
	// has the game's raiders, which 1.12.2 lacks: no raids, no pillagers), and the villagers (26.x's own)
	public static final String ZOMBIES = named("zombies");
	public static final String SKELETONS = named("skeletons");
	public static final String ILLAGERS = named("illagers");
	public static final String VILLAGERS = named("villagers");

	// The effects: an entity in the tag has the effect
	public static final String BOW_PULL = effects("bow_pull");
	public static final String FROST_BREATH = effects("frost_breath");
	public static final String ITEM_SWING = effects("item_swing");
	public static final String TOOLBAR = effects("toolbar");
	// The footsteps and their prints. 26.x sorts its prints by style; here a mob's footstep variator gives the style,
	// so any of them is the one effect (a file written for 26.x's layout still works)
	public static final String FOOTPRINTS_SQUARE = effects("footprints/square");
	public static final String FOOTPRINTS_PAW = effects("footprints/paw");
	public static final String FOOTPRINTS_HOOF = effects("footprints/hoof");
	public static final String FOOTPRINTS_BIRD = effects("footprints/bird");

	/**
	 * Every tag the mod uses, whose files are read
	 */
	@Lifetime(Lifetime.Scope.GAME)
	public static final List<String> ALL = Collections.unmodifiableList(TAGS);

	private static String effects(final String name) {
		return named("effects/" + name);
	}

	private static String named(final String name) {
		final String tag = TagResolver.normalize(name);
		TAGS.add(tag);
		return tag;
	}

	private EntityTags() {
	}
}
