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

package org.orecruncher.dsurround.launch;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.spongepowered.asm.mixin.Mixins;

import net.minecraftforge.fml.relauncher.FMLLaunchHandler;

/**
 * Hands the mod's mixin config to Mixin, from whichever mod brought Mixin to the game. DS bundles no Mixin and depends
 * on no one mod for it: its mixins only target vanilla and Forge classes, so any mod that starts Mixin early does.
 * Mixin is only touched once it is known to be there (from {@link Adder}), so a game without it gets as far as the
 * client's error screen ({@code ProxyClient.preInit}). Every DS mixin is client side: a dedicated server needs none.
 */
public final class MixinSetup {

	public static final String CONFIG = "mixins.dsurround.json";

	/**
	 * Mods that bring Mixin to 1.12.2 and that DS has been checked with, alphabetically; any one does. For the error
	 * screen and the log.
	 */
	public static final String[] PROVIDERS = { "FermiumBooter", "MixinBooter", "MixinBootstrap" };

	private static final Logger LOGGER = LogManager.getLogger("dsurround");
	private static final String MIXINS_CLASS = "org.spongepowered.asm.mixin.Mixins";

	private static volatile boolean configAdded;

	private MixinSetup() {
	}

	/** Called from the coremod's {@code injectData}, once every coremod, a Mixin provider's included, is set up. */
	static void addConfiguration() {
		if (!isMixinPresent()) {
			// A dedicated server was told to install one it has no use for
			if (FMLLaunchHandler.side().isServer()) {
				LOGGER.info("No mod provides Mixin; a dedicated server needs none (Dynamic Surroundings' mixins are all client side)");
				return;
			}
			LOGGER.warn("No mod provides Mixin, so Dynamic Surroundings' mixins can't be applied; install one of {}",
					String.join(", ", PROVIDERS));
			return;
		}
		Adder.add();
		configAdded = true;
		LOGGER.info("Added mixin config {}", CONFIG);
	}

	/** Whether the mixin config went to Mixin as the game started. */
	public static boolean isConfigAdded() {
		return configAdded;
	}

	public static boolean isMixinPresent() {
		try {
			Class.forName(MIXINS_CLASS, false, MixinSetup.class.getClassLoader());
			return true;
		} catch (final ClassNotFoundException | LinkageError e) {
			return false;
		}
	}

	// The one place that names Mixin's classes: loaded only once Mixin is known to be there
	private static final class Adder {
		static void add() {
			Mixins.addConfiguration(CONFIG);
		}
	}
}
