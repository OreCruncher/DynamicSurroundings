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

import java.util.ArrayList;
import java.util.List;

import org.orecruncher.dsurround.launch.MixinSetup;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiErrorScreen;
import net.minecraftforge.fml.client.CustomModLoadingErrorDisplayException;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Forge's error screen for a client with no mod that provides Mixin, naming the mods that do. Forge's dependency
 * strings can't say "any one of these", so this takes the place of a required dependency. In English only: the game
 * stops here, before the language is anything but loaded.
 */
@SideOnly(Side.CLIENT)
public class MissingMixinException extends CustomModLoadingErrorDisplayException {

	private static final long serialVersionUID = 1L;

	private final List<String> lines = new ArrayList<>();

	public MissingMixinException() {
		super(message(), null);
		this.lines.add("Dynamic Surroundings needs a mod that provides Mixin.");
		this.lines.add("");
		this.lines.add("Install any one of these, then start the game again:");
		this.lines.add("");
		for (final String provider : MixinSetup.PROVIDERS)
			this.lines.add(provider);
		this.lines.add("");
		this.lines.add("A dedicated server needs none: Dynamic Surroundings' mixins are client side.");
	}

	private static String message() {
		return "Dynamic Surroundings needs a mod that provides Mixin; install one of "
				+ String.join(", ", MixinSetup.PROVIDERS);
	}

	@Override
	public void initGui(final GuiErrorScreen errorScreen, final FontRenderer fontRenderer) {
	}

	@Override
	public void drawScreen(final GuiErrorScreen errorScreen, final FontRenderer fontRenderer, final int mouseRelX,
			final int mouseRelY, final float tickTime) {
		final int lineHeight = fontRenderer.FONT_HEIGHT + 2;
		int y = errorScreen.height / 2 - this.lines.size() * lineHeight / 2;
		for (final String line : this.lines) {
			errorScreen.drawCenteredString(fontRenderer, line, errorScreen.width / 2, y, 0xFFFFFF);
			y += lineHeight;
		}
	}
}
