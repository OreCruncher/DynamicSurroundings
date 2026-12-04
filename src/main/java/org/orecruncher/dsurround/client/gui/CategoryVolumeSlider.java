/*
 * This file is part of Dynamic Surroundings, licensed under the MIT License (MIT).
 *
 * Copyright (c) OreCruncher, Abastro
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

import org.orecruncher.dsurround.client.sound.VolumeCategory;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.SoundCategory;
import net.minecraftforge.common.config.ConfigElement;
import net.minecraftforge.common.config.Property;
import net.minecraftforge.fml.client.config.GuiSlider;
import net.minecraftforge.fml.client.config.HoverChecker;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * A category volume's slider on the game's Music & Sounds screen, as the 26.x line's (its MixinSoundOptionsScreen):
 * 0 (off) to 400 percent, in gold to set it apart from the game's sliders, heard as it moves and saved in the mod's
 * configuration when let go. Its tooltip is the option's, as the config screen shows it.
 */
@SideOnly(Side.CLIENT)
public class CategoryVolumeSlider extends GuiSlider {

	private static final int ID_BASE = 3100;
	private static final int SUBTITLES_ID = 201; // GuiScreenOptionsSounds' subtitles button
	private static final int WIDTH = 150;
	private static final int HEIGHT = 20;
	private static final int ROW = 22; // MixinGuiScreenOptionsSounds' row spacing
	private static final int GOLD = 0xFFD700; // The 26.x line's ColorPalette.GOLD

	private final VolumeCategory category;
	private final List<ConfigTooltip.Line> tooltip;
	private final HoverChecker hover;
	private int saved;

	private CategoryVolumeSlider(final int id, final int x, final int y, @Nonnull final VolumeCategory category) {
		super(id, x, y, WIDTH, HEIGHT, I18n.format(category.translationKey()) + ": ", "%", 0, 400,
				category.percent(), false, true);
		this.category = category;
		this.saved = category.percent();
		this.packedFGColour = GOLD;
		this.hover = new HoverChecker(this, 800);
		final Property property = category.property();
		this.tooltip = property == null ? Collections.emptyList()
				: ConfigTooltip.ofOption(new ConfigElement(property));
		updateSlider();
	}

	@Override
	public void updateSlider() {
		super.updateSlider();
		final int percent = getValueInt();
		if (percent == 0)
			this.displayString = this.dispString + I18n.format("options.off");
		// Constructed before the category is set: the first call only draws the text
		if (this.category != null)
			this.category.setPercent(percent);
	}

	@Override
	public void mouseReleased(final int mouseX, final int mouseY) {
		super.mouseReleased(mouseX, mouseY);
		if (this.category.percent() != this.saved) {
			this.saved = this.category.percent();
			this.category.save();
		}
	}

	/**
	 * Adds a slider for each category volume after the game's sliders, in the same two columns, and moves the
	 * subtitles button into the slot after them, so the screen still ends above Done
	 */
	public static void addTo(@Nonnull final List<GuiButton> buttons, final int width, final int height) {
		int slot = 2; // The master volume takes the first row
		for (final SoundCategory category : SoundCategory.values())
			if (category != SoundCategory.MASTER)
				slot++;
		for (final VolumeCategory category : VolumeCategory.values()) {
			buttons.add(new CategoryVolumeSlider(ID_BASE + category.ordinal(), x(slot, width), y(slot, height),
					category));
			slot++;
		}
		for (final GuiButton button : buttons)
			if (button.id == SUBTITLES_ID) {
				button.x = x(slot, width);
				button.y = y(slot, height);
			}
	}

	/**
	 * Draws the tooltip of the slider the mouse rests on
	 */
	public static void drawTooltip(@Nonnull final List<GuiButton> buttons, final int mouseX, final int mouseY,
			final int width, final int height) {
		for (final GuiButton button : buttons)
			if (button instanceof CategoryVolumeSlider) {
				final CategoryVolumeSlider slider = (CategoryVolumeSlider) button;
				if (!slider.dragging && slider.hover.checkHover(mouseX, mouseY))
					ConfigTooltip.draw(slider.tooltip, mouseX, mouseY, width, height,
							Minecraft.getMinecraft().fontRenderer);
			}
	}

	// GuiScreenOptionsSounds' grid: two columns, a slot a half row
	private static int x(final int slot, final int width) {
		return width / 2 - 155 + slot % 2 * 160;
	}

	private static int y(final int slot, final int height) {
		return height / 6 - 12 + ROW * (slot >> 1);
	}
}
