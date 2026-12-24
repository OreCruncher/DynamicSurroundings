// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/mixinutils/OptionalHook.java @ be9c70993e
// 26.x not taken: 1b54bacf31 a hook of 26.x's own (newer Minecraft's renderers); this list is 1.12.2's optional injections
// 26.x not taken: c8d78b59ec a hook of 26.x's own (newer Minecraft's renderers); this list is 1.12.2's optional injections
// 26.x not taken: bc471c30c7 a hook of 26.x's own (newer Minecraft's renderers); this list is 1.12.2's optional injections
// 26.x not taken: 47af0a0588 a hook of 26.x's own (newer Minecraft's renderers); this list is 1.12.2's optional injections
// 26.x not taken: af058cb2d9 a hook of 26.x's own (newer Minecraft's renderers); this list is 1.12.2's optional injections
// 26.x not taken: de723b88da a hook of 26.x's own (newer Minecraft's renderers); this list is 1.12.2's optional injections
// 26.x not taken: 24018247b0 a hook of 26.x's own (newer Minecraft's renderers); this list is 1.12.2's optional injections
// 26.x not taken: d4a4db3073 a hook of 26.x's own (newer Minecraft's renderers); this list is 1.12.2's optional injections
// 26.x not taken: 14607c60 1.12.2's leaves are this line's own motes (MoteFallingLeaf hands over to WindDebris): no settling hook on the game's particles
// 26.x not taken: be9c7099 Sodium's own chunk builds: this line's counterpart, Celeritas, has no official builds and isn't tested here

package org.orecruncher.dsurround.mixinutils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.orecruncher.dsurround.lib.Lifetime;

/**
 * The mod's hooks into game code other mods often change too, made optional ({@code require = 0}) so a clash leaves
 * the feature off instead of stopping the game, as the 26.x line's. Whether each applied is found from the classes its
 * mixins were applied to ({@link MixinPlugin} keeps them): it applied if the class's code calls its handler. Another
 * mod's change to the code it hooks (a mixin that replaces the call, a coremod rewriting the method) leaves the handler
 * never called. Worked out as asked, once the class is loaded and transformed whole, and kept: /dsconflicts and the
 * log at the main menu ask. A hook whose class isn't loaded yet (the biome colors, until a world is drawn) is unknown
 * until it is.
 * <p>
 * A new optional hook goes in this list, with its text in {@code en_us} ({@code dsurround.hook.<name>}; a test checks
 * that and that each handler is in its mixin).
 */
public enum OptionalHook {
	//@formatter:off
	SEASONAL_COLORS("Seasonal leaf and grass colors",
			site("MixinBlockColors", "dsurround$colorBegins"),
			site("MixinBlockColors", "dsurround$colorEnds")),
	SEASONAL_COLOR_KINDS("Seasonal colors of mods' grass and leaves (only leaves are known by their material)",
			site("MixinBiomeColorHelper", "dsurround$grassAsked"),
			site("MixinBiomeColorHelper", "dsurround$foliageAsked")),
	THINNED_LEAF_TEXTURES("Thinned leaf textures for seasonal leaf thinning",
			site("MixinTextureMap", "dsurround$thinnedLeaves")),
	THINNED_LEAF_MODELS("Seasonal leaf thinning",
			site("MixinBlockRendererDispatcher", "dsurround$thinnedLeaves"),
			site("MixinBlockRendererDispatcher", "dsurround$meshing"),
			site("MixinBlockRendererDispatcher", "dsurround$meshed")),
	LEAF_SHADE("Lighter shading under thinning leaves",
			site("MixinBlock", "dsurround$leafShade")),
	WIND_DRIFT("Particles drifting with the wind",
			site("MixinParticle", "dsurround$driftX"),
			site("MixinParticle", "dsurround$driftZ")),
	WIND_BLOWN_PARTICLES("The game's smoke, clouds and poofs drifting with the wind",
			site("MixinParticleManager", "dsurround$markWindBlown")),
	PARTICLE_PROFILING("Particle counts and times in /dsprofile recordings",
			site("MixinParticleManager", "dsurround$countAdded"),
			site("MixinParticleManager", "dsurround$countTick"),
			site("MixinParticleManager", "dsurround$countFrame"),
			site("MixinParticleManager", "dsurround$tickBegins"),
			site("MixinParticleManager", "dsurround$tickEnds"),
			site("MixinParticleManager", "dsurround$timeRender")),
	BURNING_FLAMES("Flames on burning mobs (the game's own fire is drawn)",
			site("MixinRender", "dsurround$vanillaFire")),
	DEATH_MIST("Death mist (the game's white poof is shown)",
			site("MixinEntityLivingBase", "dsurround$deathPoof")),
	SOUND_PRUNING("Sound pruning",
			site("MixinSoundManager", "dsurround$pruneOutOfRange")),
	DISPLAY_TICK_SAMPLES("Random block effects reusing the game's own samples (the mod samples its own)",
			site("MixinWorldClient", "dsurround$displayTick")),
	ENHANCED_SOUNDS("Enhanced sound processing (reverb, occlusion, sound under water)",
			site("MixinLibraryLWJGLOpenAL", "dsurround$initialized"),
			site("MixinSourceLWJGLOpenAL", "dsurround$beforePlay"),
			site("MixinPaulscodeSource", "dsurround$cleanup"),
			site("MixinSoundManager", "dsurround$soundPlaying"),
			site("MixinSoundManager", "dsurround$soundPlayed"),
			site("MixinSoundManager", "dsurround$playQueued")),
	EARLY_WEATHER_DUST("Particle weather's dust built ahead on a thread of its own (it is built as it is drawn)",
			site("MixinEntityRenderer", "dsurround$beforeWorldPass"));
	//@formatter:on

	/**
	 * Whether a hook applied
	 */
	public enum Status {
		APPLIED,
		/** Its handler isn't called: another mod changed the code it hooks */
		MISSING,
		/** The class it hooks wasn't seen (not loaded yet, or the plugin's record isn't visible here) */
		UNKNOWN
	}

	/**
	 * A handler in one of the mod's mixins
	 */
	static final class Site {
		final String mixin;
		final String handler;

		Site(@Nonnull final String mixin, @Nonnull final String handler) {
			this.mixin = mixin;
			this.handler = handler;
		}

		String mixinClassName() {
			return MIXIN_PACKAGE + this.mixin;
		}
	}

	static final String MIXIN_PACKAGE = "org.orecruncher.dsurround.mixins.";

	// The classes the hooks' mixins were applied to, by mixin, until looked at; then what was found, by site
	@Lifetime(value = Lifetime.Scope.GAME, note = "the hooks' target classes, a handful, until looked at")
	private static final Map<String, ClassNode> TARGETS = new HashMap<>();
	@Lifetime(Lifetime.Scope.GAME)
	private static final Map<Site, Boolean> CALLED = new HashMap<>();

	private final String feature;
	private final List<Site> sites;

	OptionalHook(@Nonnull final String feature, @Nonnull final Site... sites) {
		this.feature = feature;
		this.sites = Collections.unmodifiableList(Arrays.asList(sites));
	}

	private static Site site(@Nonnull final String mixin, @Nonnull final String handler) {
		return new Site(mixin, handler);
	}

	/**
	 * What is lost when it doesn't apply, for the log
	 */
	@Nonnull
	public String feature() {
		return this.feature;
	}

	/**
	 * Its text for chat
	 */
	@Nonnull
	public String translationKey() {
		return "dsurround.hook." + name().toLowerCase(Locale.ROOT);
	}

	@Nonnull
	List<Site> sites() {
		return this.sites;
	}

	/**
	 * Whether it applied, as far as the classes loaded so far tell
	 */
	@Nonnull
	public Status status() {
		synchronized (TARGETS) {
			return statusOf(this, OptionalHook::called);
		}
	}

	/**
	 * The hooks that didn't apply
	 */
	@Nonnull
	public static List<OptionalHook> missing() {
		final List<OptionalHook> missing = new ArrayList<>();
		for (final OptionalHook hook : values())
			if (hook.status() == Status.MISSING)
				missing.add(hook);
		return missing;
	}

	/**
	 * Called by the mixin plugin once one of the mod's mixins is applied to a class: the class is kept, if one of the
	 * hooks is in that mixin, until it is looked at (more may be applied to it after this)
	 * <p>
	 * Threads: this runs on whichever thread loads the target (a chunk builder for the biome colors' class), and the
	 * class node is read later on the client thread. TARGETS' lock covers the map, not the node, which Mixin could still
	 * be changing for another mod's config at that moment; accepted (threading review, 2026-12-21): the node is read only
	 * once asked, at the main menu or some 10 seconds into a world, long after the class finished loading.
	 */
	static void record(@Nonnull final String mixinClassName, @Nonnull final ClassNode target) {
		for (final OptionalHook hook : values())
			for (final Site site : hook.sites)
				if (site.mixinClassName().equals(mixinClassName)) {
					synchronized (TARGETS) {
						TARGETS.put(mixinClassName, target);
					}
					return;
				}
	}

	// Whether a site's handler is called, looked at once its class is there and kept; null if it isn't there yet
	@Nullable
	private static Boolean called(@Nonnull final Site site) {
		Boolean called = CALLED.get(site);
		if (called == null) {
			final ClassNode target = TARGETS.get(site.mixinClassName());
			if (target == null)
				return null;
			called = calls(target, site.handler);
			CALLED.put(site, called);
			// Let go of the class once each of its sites has been looked at
			boolean done = true;
			for (final OptionalHook hook : values())
				for (final Site other : hook.sites)
					if (other.mixinClassName().equals(site.mixinClassName()) && !CALLED.containsKey(other))
						done = false;
			if (done)
				TARGETS.remove(site.mixinClassName());
		}
		return called;
	}

	/**
	 * Whether a hook applied: MISSING if any of its handlers isn't called, else UNKNOWN if any of its classes wasn't
	 * seen
	 */
	@Nonnull
	static Status statusOf(@Nonnull final OptionalHook hook, @Nonnull final Function<Site, Boolean> called) {
		Status status = Status.APPLIED;
		for (final Site site : hook.sites) {
			final Boolean is = called.apply(site);
			if (is == null)
				status = Status.UNKNOWN;
			else if (!is)
				return Status.MISSING;
		}
		return status;
	}

	/**
	 * Whether the class's code calls the handler: by its name, or as Mixin renamed it (a prefix, then {@code $} and
	 * the name)
	 */
	static boolean calls(@Nonnull final ClassNode target, @Nonnull final String handler) {
		final String renamed = "$" + handler;
		for (final MethodNode method : target.methods) {
			for (final AbstractInsnNode insn : method.instructions.toArray()) {
				if (insn instanceof MethodInsnNode) {
					final MethodInsnNode call = (MethodInsnNode) insn;
					if (call.owner.equals(target.name) && (call.name.equals(handler) || call.name.endsWith(renamed)))
						return true;
				}
			}
		}
		return false;
	}
}
