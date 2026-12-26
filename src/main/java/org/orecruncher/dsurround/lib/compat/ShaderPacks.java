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
package org.orecruncher.dsurround.lib.compat;

import java.lang.reflect.Field;
import java.util.List;
import java.util.stream.Collectors;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import net.minecraftforge.fml.client.FMLClientHandler;

import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.lib.FailSafes;

/**
 * Whether an OptiFine shader pack is in use. A pack replaces the game's rendering, so the effects in
 * {@link ShaderPackFeature} stand aside while one is. Checked live (OptiFine loads and unloads packs while the game
 * runs), its field looked up once. Logs which effects a pack keeps off when one comes into use.
 */
public final class ShaderPacks {

	// OptiFine's shaders, looked up once: their Shaders class's shaderPackLoaded, or none
	private static Field shaderPackLoaded;
	private static boolean lookedForShaders;
	// Set if reading it failed: taken as a shader pack in use from then on
	private static boolean shadersUnknown;
	// What the last check said, to log a change once
	private static boolean wasInUse;

	private ShaderPacks() {
	}

	/**
	 * Whether an OptiFine shader pack is in use; if it can't be told, one is taken to be
	 */
	public static boolean inUse() {
		final boolean inUse = read();
		if (inUse != wasInUse) {
			wasInUse = inUse;
			logChange(inUse);
		}
		return inUse;
	}

	private static boolean read() {
		if (!lookedForShaders) {
			lookedForShaders = true;
			shaderPackLoaded = shadersField("net.optifine.shaders.Shaders");
			if (shaderPackLoaded == null)
				shaderPackLoaded = shadersField("shadersmod.client.Shaders");
			if (shaderPackLoaded == null && FMLClientHandler.instance().hasOptifine()) {
				final String message = "OptiFine is installed but its shader pack state couldn't be found; the effects "
						+ "a shader pack keeps off stay on while one is in use";
				ModBase.log().warn("%s", message);
				FailSafes.logged(message);
			}
		}
		if (shaderPackLoaded == null)
			return shadersUnknown;
		try {
			return shaderPackLoaded.getBoolean(null);
		} catch (final Exception e) {
			final String message = "Unable to tell whether a shader pack is in use; taking it that one is, so the "
					+ "effects a shader pack keeps off are off";
			ModBase.log().error(message, e);
			FailSafes.turnedOff(message + ": " + e);
			shadersUnknown = true;
			shaderPackLoaded = null;
			return true;
		}
	}

	private static void logChange(final boolean inUse) {
		if (!inUse) {
			ModBase.log().info("No shader pack is in use any more");
			return;
		}
		final List<ShaderPackFeature> off = ShaderPackFeature.switchedOn();
		if (off.isEmpty())
			ModBase.log().info("A shader pack is in use");
		else
			ModBase.log().info("A shader pack is in use; these are off while it is: %s",
					off.stream().map(ShaderPackFeature::feature).collect(Collectors.joining(", ")));
	}

	@Nullable
	private static Field shadersField(@Nonnull final String className) {
		try {
			final Field field = Class.forName(className).getDeclaredField("shaderPackLoaded");
			field.setAccessible(true);
			return field;
		} catch (final Throwable t) {
			return null;
		}
	}
}
