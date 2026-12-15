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

import java.util.Collections;
import java.util.List;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.gui.credits.CreditsScreen;
import org.orecruncher.dsurround.lib.gui.ColorPalette;
import org.orecruncher.dsurround.lib.gui.TooltipDelay;
import org.orecruncher.lib.gui.config.ConfigTooltip;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraftforge.fml.client.config.GuiButtonExt;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * "Attributions" on the game's Music & Sounds screen, as the 26.x line's (its MixinSoundOptionsScreen footer): a gold
 * button right of Done, which opens the credits screen. Added after {@link SoundConfigButton}: the three take the
 * same width, the widest text's, and Done stays in the middle.
 */
@SideOnly(Side.CLIENT)
public class CreditsButton extends GuiButtonExt {

	public static final int ID = 3201;
	private static final int DONE_ID = 200; // GuiScreenOptionsSounds' Done
	private static final int SPACING = 2;
	private static final int PADDING = 10;
	private static final int TOOLTIP_COLOR = ConfigTooltip.DESCRIPTION_COLOR;

	private final List<ConfigTooltip.Line> tooltip;
	// The tooltip shows once the mouse rests on it, as the sound screen's
	private final TooltipDelay tooltipDelay = new TooltipDelay();

	private CreditsButton(final int x, final int y, final int width, final int height, @Nonnull final String text) {
		super(ID, x, y, width, height, text);
		this.packedFGColour = ColorPalette.GOLD;
		this.tooltip = Collections.singletonList(
				new ConfigTooltip.Line(I18n.format("dsurround.text.config.credits.tooltip"), TOOLTIP_COLOR));
	}

	/**
	 * Widens Done and Configure Sounds if this button's text needs it, keeps Done in the middle, and adds this button
	 * right of it
	 */
	public static void addTo(@Nonnull final List<GuiButton> buttons, final int width) {
		final FontRenderer font = Minecraft.getMinecraft().fontRenderer;
		final String text = I18n.format("dsurround.text.config.credits");
		GuiButton done = null;
		GuiButton configure = null;
		for (final GuiButton button : buttons)
			if (button.id == DONE_ID)
				done = button;
			else if (button.id == SoundConfigButton.ID)
				configure = button;
		if (done == null)
			return;
		final int buttonWidth = Math.max(done.width, font.getStringWidth(text) + PADDING);
		done.width = buttonWidth;
		done.x = width / 2 - buttonWidth / 2;
		if (configure != null) {
			configure.width = buttonWidth;
			configure.x = done.x - SPACING - buttonWidth;
		}
		buttons.add(new CreditsButton(done.x + buttonWidth + SPACING, done.y, buttonWidth, done.height, text));
	}

	/**
	 * Opens the credits screen when the button is this one, returning to the screen after
	 *
	 * @return whether it was this button
	 */
	public static boolean pressed(@Nonnull final GuiButton button, @Nonnull final GuiScreen screen) {
		if (button.id != ID)
			return false;
		CreditsScreen.open(screen);
		return true;
	}

	/**
	 * Draws the button's tooltip once the mouse rests on it
	 */
	public static void drawTooltip(@Nonnull final List<GuiButton> buttons, final int mouseX, final int mouseY,
			final int width, final int height) {
		for (final GuiButton button : buttons)
			if (button instanceof CreditsButton) {
				final CreditsButton b = (CreditsButton) button;
				if (b.visible && b.isMouseOver() && b.tooltipDelay.ready())
					ConfigTooltip.draw(b.tooltip, mouseX, mouseY, width, height, Minecraft.getMinecraft().fontRenderer);
			}
	}
}
