// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.launch;

/**
 * Whether Forge has constructed the mod. Its mixins are in from the start (a coremod), but where Forge stops at an
 * error screen before it loads the mods (a mod missing one it requires) the mod is never made, and OreLib's classes
 * can't be loaded: the first hook to reach {@code ModBase} there threw (the enhanced sounds' start, on paulscode's
 * thread, as the error screen's sound started). A hook that can run on such a screen asks this first. Names nothing
 * of OreLib's or the mod's, so it loads anywhere.
 */
public final class ModLoaded {

	private static volatile boolean loaded;

	private ModLoaded() {
	}

	public static boolean isLoaded() {
		return loaded;
	}

	/**
	 * From the mod's constructor
	 */
	public static void set() {
		loaded = true;
	}
}
