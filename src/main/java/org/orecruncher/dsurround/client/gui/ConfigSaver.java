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

package org.orecruncher.dsurround.client.gui;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.lib.ConfigProcessor;

import net.minecraft.client.Minecraft;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.fml.client.event.ConfigChangedEvent;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Saving the mod's configuration from a screen or command of the mod's own, as Forge's config screen's Done does:
 * written out, the options read back into ModOptions, and the mod told it changed (the registries load again on it).
 */
@SideOnly(Side.CLIENT)
public final class ConfigSaver {

	private ConfigSaver() {
	}

	/**
	 * Writes the configuration out and reads the options back into ModOptions: Forge's config screen posts the
	 * changed events itself after this
	 */
	public static void save(@Nonnull final Configuration config) {
		config.save();
		ConfigProcessor.process(config, ModOptions.class);
	}

	/**
	 * Saves, then posts Forge's config changed events, as its config screen does
	 */
	public static void saveAndNotify(@Nonnull final Configuration config) {
		save(config);
		notifyChanged();
	}

	/**
	 * Posts Forge's config changed events, as its config screen does after saving: the registries load again
	 */
	public static void notifyChanged() {
		final boolean worldRunning = Minecraft.getMinecraft().world != null;
		final ConfigChangedEvent event = new ConfigChangedEvent.OnConfigChangedEvent(ModInfo.MOD_ID, null, worldRunning,
				false);
		MinecraftForge.EVENT_BUS.post(event);
		if (event.getResult() != Event.Result.DENY)
			MinecraftForge.EVENT_BUS
					.post(new ConfigChangedEvent.PostConfigChangedEvent(ModInfo.MOD_ID, null, worldRunning, false));
	}
}
