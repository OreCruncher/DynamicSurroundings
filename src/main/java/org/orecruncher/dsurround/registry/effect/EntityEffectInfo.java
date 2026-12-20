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
package org.orecruncher.dsurround.registry.effect;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

import javax.annotation.Nonnull;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * An entity class's effects (from the entity tags, {@link EffectRegistry}) and its footstep variator (entities.json)
 */
@SideOnly(Side.CLIENT)
public class EntityEffectInfo {

	public static final String DEFAULT_VARIATOR = "default";

	private final Set<EntityEffectType> effects;
	public final String variator;

	public EntityEffectInfo() {
		this(EnumSet.noneOf(EntityEffectType.class), DEFAULT_VARIATOR);
	}

	public EntityEffectInfo(@Nonnull final Set<EntityEffectType> effects, @Nonnull final String variator) {
		this.effects = effects.isEmpty() ? Collections.emptySet()
				: Collections.unmodifiableSet(EnumSet.copyOf(effects));
		this.variator = variator;
	}

	/**
	 * Whether the entity has the effect
	 */
	public boolean has(@Nonnull final EntityEffectType effect) {
		return this.effects.contains(effect);
	}

	@Nonnull
	public Set<EntityEffectType> effects() {
		return this.effects;
	}

	@Override
	public String toString() {
		if (this.effects.isEmpty())
			return "<NONE>";
		return this.effects.stream().map(EntityEffectType::getName).collect(Collectors.joining(","))
				+ "; variator=" + this.variator;
	}
}
