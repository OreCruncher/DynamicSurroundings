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
import javax.annotation.Nullable;

import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.client.sound.RecordDucking;
import org.orecruncher.dsurround.client.sound.VolumeCategory;
import org.orecruncher.dsurround.config.OptionPaths;
import org.orecruncher.dsurround.lib.gui.ColorPalette;
import org.orecruncher.dsurround.lib.gui.TooltipDelay;
import org.orecruncher.dsurround.processing.RecordDuckingHandler;
import org.orecruncher.lib.gui.config.ConfigTooltip;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.SoundCategory;
import net.minecraftforge.common.config.ConfigElement;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;
import net.minecraftforge.fml.client.config.GuiSlider;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * A category volume's slider on the game's Music & Sounds screen, as the 26.x line's (its MixinSoundOptionsScreen):
 * 0 (off) to 400 percent, in gold to set it apart from the game's sliders, heard as it moves and saved in the mod's
 * configuration when let go. Its tooltip is the option's, as the config screen shows it. After them the volume under
 * records (see {@link RecordDucking}), 0 to 100 percent, the same way.
 */
@SideOnly(Side.CLIENT)
public class CategoryVolumeSlider extends GuiSlider {

	private static final int ID_BASE = 3100;
	private static final int DUCKING_ID = ID_BASE + 50;
	private static final int SUBTITLES_ID = 201; // GuiScreenOptionsSounds' subtitles button
	private static final int DONE_ID = 200; // and its Done button
	private static final int WIDTH = 150;
	private static final int HEIGHT = 20;
	private static final int ROW = 22; // MixinGuiScreenOptionsSounds' row spacing

	private final Setting setting;
	private final List<ConfigTooltip.Line> tooltip;
	// The tooltip shows once the mouse rests on it, as the sound screen's
	private final TooltipDelay tooltipDelay = new TooltipDelay();
	private int saved;

	private CategoryVolumeSlider(final int id, final int x, final int y, @Nonnull final Setting setting) {
		super(id, x, y, WIDTH, HEIGHT, setting.label() + ": ", "%", 0, setting.max(), setting.percent(), false, true);
		this.setting = setting;
		this.saved = setting.percent();
		this.packedFGColour = ColorPalette.GOLD;
		final Property property = setting.property();
		this.tooltip = property == null ? Collections.emptyList()
				: ConfigTooltip.ofOption(new ConfigElement(property), ConflictDecorator.INSTANCE);
		updateSlider();
	}

	@Override
	public void updateSlider() {
		super.updateSlider();
		final int percent = getValueInt();
		// Constructed before the setting is set: the first call only draws the text
		if (this.setting == null)
			return;
		if (this.setting.offAtZero() && percent == 0)
			this.displayString = this.dispString + I18n.format("options.off");
		if (percent != this.setting.percent())
			this.setting.setPercent(percent);
	}

	@Override
	public void mouseReleased(final int mouseX, final int mouseY) {
		super.mouseReleased(mouseX, mouseY);
		if (this.setting.percent() != this.saved) {
			this.saved = this.setting.percent();
			this.setting.save();
		}
	}

	/**
	 * What a slider sets: a category volume, or the volume under records
	 */
	private interface Setting {
		String label();

		int max();

		int percent();

		void setPercent(int value);

		void save();

		@Nullable
		Property property();

		boolean offAtZero();
	}

	private static Setting of(@Nonnull final VolumeCategory category) {
		return new Setting() {
			@Override
			public String label() {
				return I18n.format(category.translationKey());
			}

			@Override
			public int max() {
				return 400;
			}

			@Override
			public int percent() {
				return category.percent();
			}

			@Override
			public void setPercent(final int value) {
				category.setPercent(value);
			}

			@Override
			public void save() {
				category.save();
			}

			@Override
			public Property property() {
				return category.property();
			}

			@Override
			public boolean offAtZero() {
				return true;
			}
		};
	}

	private static final Setting RECORD_DUCKING = new Setting() {
		@Override
		public String label() {
			return I18n.format(ModInfo.MOD_ID + ".cfg.sound.RecordDucking.short");
		}

		@Override
		public int max() {
			return 100;
		}

		@Override
		public int percent() {
			return ModOptions.soundOptions.recordDucking;
		}

		@Override
		public void setPercent(final int value) {
			ModOptions.soundOptions.recordDucking = value;
			// The handler sets the volumes again only while the ducking moves (and doesn't run while single player
			// is paused here), so a record playing now lowers them to this
			if (RecordDucking.amount() > 0F)
				RecordDuckingHandler.refreshVolumes();
		}

		@Override
		public void save() {
			final Property property = property();
			if (property != null) {
				property.set(percent());
				ModBase.config().save();
			}
		}

		@Override
		public Property property() {
			final Configuration config = ModBase.config();
			final OptionPaths.Resolved option = config == null ? null : OptionPaths.find(config, "soundOptions.recordDucking");
			return option == null ? null : option.property;
		}

		@Override
		public boolean offAtZero() {
			return false;
		}
	};

	/**
	 * Adds a slider for each category volume and the volume under records after the game's sliders, in the same two
	 * columns, moves the subtitles button into the slot after them, and Done down a row below them
	 */
	public static void addTo(@Nonnull final List<GuiButton> buttons, final int width, final int height) {
		int slot = 2; // The master volume takes the first row
		for (final SoundCategory category : SoundCategory.values())
			if (category != SoundCategory.MASTER)
				slot++;
		for (final VolumeCategory category : VolumeCategory.values()) {
			buttons.add(new CategoryVolumeSlider(ID_BASE + category.ordinal(), x(slot, width), y(slot, height),
					of(category)));
			slot++;
		}
		buttons.add(new CategoryVolumeSlider(DUCKING_ID, x(slot, width), y(slot, height), RECORD_DUCKING));
		slot++;
		for (final GuiButton button : buttons)
			if (button.id == SUBTITLES_ID) {
				button.x = x(slot, width);
				button.y = y(slot, height);
			} else if (button.id == DONE_ID) {
				button.y += ROW;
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
				if (!slider.dragging && slider.visible && slider.isMouseOver() && slider.tooltipDelay.ready())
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
