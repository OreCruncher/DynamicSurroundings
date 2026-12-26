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

package org.orecruncher.dsurround.client.fx;

import java.util.Map;
import java.util.function.IntFunction;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.lib.Lifetime;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;

/**
 * Describes the various types of block effects that can be generated.
 */
public enum BlockEffectType {

	/**
	 * Generic UNKNOWN effect
	 */
	UNKNOWN("UNKNOWN", null) {
		@Override
		public boolean isEnabled() {
			return false;
		}
	},

	/**
	 * Firefly mote effect
	 */
	LEAFFALL("leaffall", LeafFallEffect::new) {
		@Override
		public boolean isEnabled() {
			return ModOptions.seasonOptions.seasonalFallingLeaves;
		}
	},
	FIREFLY("firefly", FireFlyEffect::new) {
		@Override
		public boolean isEnabled() {
			return ModOptions.fireflyOptions.enableFireflies;
		}
	},

	/**
	 * Various jet like particle effects
	 */
	STEAM_JET("steam", SteamJetEffect::new) {
		@Override
		public boolean isEnabled() {
			return ModOptions.blockEffects.steamColumnEnabled;
		}
	},
	FIRE_JET("fire", FireJetEffect::new) {
		@Override
		public boolean isEnabled() {
			return ModOptions.flameJetOptions.enableFlameJets;
		}
	},
	BUBBLE_JET("bubble", BubbleJetEffect::new) {
		@Override
		public boolean isEnabled() {
			return ModOptions.blockEffects.bubbleColumnEnabled;
		}
	},
	DUST_JET("dust", DustJetEffect::new) {
		@Override
		public boolean isEnabled() {
			return ModOptions.blockEffects.enableDustJets;
		}
	},
	FOUNTAIN_JET("fountain", FountainJetEffect::new) {
		@Override
		public boolean isEnabled() {
			return ModOptions.blockEffects.enableFountainJets;
		}
	},
	SPLASH_JET("splash", WaterSplashJetEffect::new) {
		@Override
		public boolean isEnabled() {
			return ModOptions.waterfallOptions.enableWaterfalls;
		}
	};

	@Lifetime(Lifetime.Scope.GAME)
	private static final Map<String, BlockEffectType> typeMap = new Object2ObjectOpenHashMap<>();
	static {
		for (final BlockEffectType effect : BlockEffectType.values())
			typeMap.put(effect.getName(), effect);
	}

	@Nonnull
	public static BlockEffectType get(@Nonnull final String name) {
		final BlockEffectType result = typeMap.get(name);
		return result == null ? BlockEffectType.UNKNOWN : result;
	}

	protected final String name;
	// Makes the effect for its chance (one in so many); none for UNKNOWN
	@Nullable
	protected final IntFunction<BlockEffect> factory;

	BlockEffectType(@Nonnull final String name, @Nullable final IntFunction<BlockEffect> factory) {
		this.name = name;
		this.factory = factory;
	}

	@Nonnull
	public String getName() {
		return this.name;
	}

	public abstract boolean isEnabled();

	@Nullable
	public BlockEffect getInstance(final int chance) {
		return this.factory != null ? this.factory.apply(chance) : null;
	}
}
