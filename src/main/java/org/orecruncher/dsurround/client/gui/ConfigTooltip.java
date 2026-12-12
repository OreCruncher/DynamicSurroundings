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
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import javax.annotation.Nonnull;

import org.apache.commons.lang3.StringUtils;
import org.orecruncher.dsurround.lib.compat.FeatureConflict;
import org.orecruncher.dsurround.lib.compat.ModEnvironment;
import org.orecruncher.dsurround.lib.gui.ColorPalette;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.client.config.ConfigGuiType;
import net.minecraftforge.fml.client.config.GuiUtils;
import net.minecraftforge.fml.client.config.IConfigElement;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * A config option's tooltip as the 26.x line's config screen has it (its ClothAPIFactory and ConfigElement): the
 * description, then the default value, the range and whether a restart is needed, each in its color, in a box drawn
 * as Forge draws its tooltips. Forge's own can only color a line with the chat colors. The individual sound screen
 * draws its tooltips with it too.
 */
@SideOnly(Side.CLIENT)
public final class ConfigTooltip {

	// The 26.x line's ColorPalette: SEASHELL, TAN, CORN_FLOWER_BLUE, RED
	static final int DESCRIPTION_COLOR = ColorPalette.SEASHELL;
	// The names, as the config screen colors them (TreeConfigEntries)
	static final int GROUP_COLOR = ColorPalette.GOLDENROD;
	static final int OPTION_COLOR = ColorPalette.WHEAT;
	static final int DEFAULT_COLOR = ColorPalette.TAN;
	static final int RANGE_COLOR = ColorPalette.CORN_FLOWER_BLUE;
	static final int RESTART_COLOR = ColorPalette.RED;

	private static final int WIDTH = 300;
	private static final String KEY = "dsurround.cfg.tooltip.";

	// Forge adds "[range: 16 ~ 64, default: 40]" to an option's comment; the tooltip says those on lines of their own
	private static final Pattern FORGE_TAGS = Pattern.compile("\\s*\\[(range|default):[^\\]]*\\]");

	public static final class Line {
		final String text;
		final int color;

		public Line(@Nonnull final String text, final int color) {
			this.text = text;
			this.color = color;
		}
	}

	private ConfigTooltip() {
	}

	/**
	 * A section header's tooltip: its description.
	 */
	@Nonnull
	static List<Line> ofGroup(@Nonnull final IConfigElement element) {
		final List<Line> lines = new ArrayList<>();
		lines.add(new Line(nameOf(element), GROUP_COLOR));
		description(element, lines);
		return lines;
	}

	/**
	 * An option's tooltip: its description, a blank line, its default and range, and a blank line and the restart it
	 * needs, if any.
	 */
	@Nonnull
	static List<Line> ofOption(@Nonnull final IConfigElement element) {
		final List<Line> lines = new ArrayList<>();
		lines.add(new Line(nameOf(element), OPTION_COLOR));
		description(element, lines);
		// A toggle standing for part of a list (NoDefault) has no default of its own to show, as the 26.x line's
		if (element instanceof NoDefault)
			return lines;
		lines.add(new Line(" ", DESCRIPTION_COLOR));
		lines.add(new Line(I18n.format(KEY + "defaultValue", defaultText(element)), DEFAULT_COLOR));

		final String range = rangeText(element);
		if (range != null)
			lines.add(new Line(range, RANGE_COLOR));

		if (element.requiresMcRestart()) {
			lines.add(new Line(" ", DESCRIPTION_COLOR));
			lines.add(new Line(I18n.format(KEY + "clientRestartRequired"), RESTART_COLOR));
		} else if (element.requiresWorldRestart()) {
			lines.add(new Line(" ", DESCRIPTION_COLOR));
			lines.add(new Line(I18n.format(KEY + "worldRestartRequired"), RESTART_COLOR));
		}

		// A setting another mod turns off says why, or that it is used anyway
		for (final FeatureConflict conflict : FeatureConflict.forSetting(element.getLanguageKey())) {
			lines.add(new Line(" ", DESCRIPTION_COLOR));
			final String mods = modsOf(conflict);
			if (!conflict.isBlocked())
				lines.add(new Line(I18n.format("dsurround.cfg.tooltip.conflict.overridden", mods), DESCRIPTION_COLOR));
			else if (conflict.overriding() == FeatureConflict.Overriding.NEVER)
				lines.add(new Line(I18n.format("dsurround.cfg.tooltip.conflict.never", mods), RESTART_COLOR));
			else
				lines.add(new Line(I18n.format("dsurround.cfg.tooltip.conflict", mods), RESTART_COLOR));
		}
		return lines;
	}

	/**
	 * What follows an option's name while another mod turns it off: {@code [Off: livinghorizons]} in red, else nothing
	 */
	@Nonnull
	static String conflictMarker(@Nonnull final IConfigElement element) {
		final StringBuilder marker = new StringBuilder();
		for (final FeatureConflict conflict : FeatureConflict.forSetting(element.getLanguageKey()))
			if (conflict.isBlocked())
				marker.append(' ').append(TextFormatting.RED)
						.append(I18n.format("dsurround.cfg.conflict.marker", modsOf(conflict)));
		return marker.toString();
	}

	@Nonnull
	private static String modsOf(@Nonnull final FeatureConflict conflict) {
		return conflict.blockingMods().stream().map(ModEnvironment::getModId).collect(Collectors.joining(", "));
	}

	/**
	 * Marks an option whose tooltip leaves out its default and range: a toggle standing for a name in a list
	 */
	public interface NoDefault {
	}

	/**
	 * An option's or group's name, as Forge's ListEntryBase names it: its language key's text, else its name
	 */
	@Nonnull
	static String nameOf(@Nonnull final IConfigElement element) {
		final String text = I18n.format(element.getLanguageKey());
		return text.equals(element.getLanguageKey()) ? element.getName() : text;
	}

	// The language key's ".tooltip", else the comment, as Forge picks it
	private static void description(@Nonnull final IConfigElement element, @Nonnull final List<Line> lines) {
		final String key = element.getLanguageKey() + ".tooltip";
		String text = I18n.format(key);
		if (text.equals(key))
			text = element.getComment();
		if (StringUtils.isBlank(text))
			return;
		text = FORGE_TAGS.matcher(text.replace("\\n", "\n")).replaceAll("");
		for (final String line : text.split("\n"))
			lines.add(new Line(line, DESCRIPTION_COLOR));
	}

	@Nonnull
	private static String defaultText(@Nonnull final IConfigElement element) {
		if (element.isList()) {
			final Object[] defaults = element.getDefaults();
			return defaults == null ? "" : StringUtils.join(defaults, ", ");
		}
		final Object value = element.getDefault();
		if (element.getType() == ConfigGuiType.BOOLEAN) {
			// As the option's button shows it, then back to the line's color
			final boolean on = Boolean.parseBoolean(String.valueOf(value));
			return (on ? TextFormatting.GREEN : TextFormatting.RED) + String.valueOf(on);
		}
		if (element.getType() == ConfigGuiType.DOUBLE)
			return number(String.valueOf(value));
		return String.valueOf(value);
	}

	private static String rangeText(@Nonnull final IConfigElement element) {
		if (element.getType() == ConfigGuiType.INTEGER) {
			final int min = Integer.parseInt(String.valueOf(element.getMinValue()));
			final int max = Integer.parseInt(String.valueOf(element.getMaxValue()));
			if (max != Integer.MAX_VALUE)
				return I18n.format(KEY + "range", min, max);
			return min != Integer.MIN_VALUE ? I18n.format(KEY + "minimum", min) : null;
		}
		if (element.getType() == ConfigGuiType.DOUBLE) {
			final double min = Double.parseDouble(String.valueOf(element.getMinValue()));
			final double max = Double.parseDouble(String.valueOf(element.getMaxValue()));
			if (max != Double.MAX_VALUE)
				return I18n.format(KEY + "range", number(Double.toString(min)), number(Double.toString(max)));
			return min != -Double.MAX_VALUE ? I18n.format(KEY + "minimum", number(Double.toString(min))) : null;
		}
		return null;
	}

	// 16.0 as 16, as the 26.x line writes a number
	@Nonnull
	private static String number(@Nonnull final String text) {
		return text.endsWith(".0") ? text.substring(0, text.length() - 2) : text;
	}

	/**
	 * Draws the lines in a tooltip box beside the mouse, placed, wrapped and framed as Forge draws its tooltips.
	 */
	public static void draw(@Nonnull final List<Line> lines, final int mouseX, final int mouseY, final int screenWidth,
			final int screenHeight, @Nonnull final FontRenderer font) {
		if (lines.isEmpty())
			return;

		final List<Line> wrapped = new ArrayList<>();
		int width = 0;
		for (final Line line : lines)
			for (final String part : font.listFormattedStringToWidth(line.text, WIDTH)) {
				wrapped.add(new Line(part, line.color));
				width = Math.max(width, font.getStringWidth(part));
			}

		int x = mouseX + 12;
		if (x + width + 4 > screenWidth)
			x = Math.max(4, mouseX - 16 - width);
		final int height = 8 + (wrapped.size() - 1) * 10;
		int y = mouseY - 12;
		if (y < 4)
			y = 4;
		else if (y + height + 4 > screenHeight)
			y = screenHeight - height - 4;

		GlStateManager.disableRescaleNormal();
		RenderHelper.disableStandardItemLighting();
		GlStateManager.disableLighting();
		GlStateManager.disableDepth();

		final int z = 300;
		final int background = 0xF0100010;
		final int borderStart = 0x505000FF;
		final int borderEnd = (borderStart & 0xFEFEFE) >> 1 | borderStart & 0xFF000000;
		GuiUtils.drawGradientRect(z, x - 3, y - 4, x + width + 3, y - 3, background, background);
		GuiUtils.drawGradientRect(z, x - 3, y + height + 3, x + width + 3, y + height + 4, background, background);
		GuiUtils.drawGradientRect(z, x - 3, y - 3, x + width + 3, y + height + 3, background, background);
		GuiUtils.drawGradientRect(z, x - 4, y - 3, x - 3, y + height + 3, background, background);
		GuiUtils.drawGradientRect(z, x + width + 3, y - 3, x + width + 4, y + height + 3, background, background);
		GuiUtils.drawGradientRect(z, x - 3, y - 2, x - 2, y + height + 2, borderStart, borderEnd);
		GuiUtils.drawGradientRect(z, x + width + 2, y - 2, x + width + 3, y + height + 2, borderStart, borderEnd);
		GuiUtils.drawGradientRect(z, x - 3, y - 3, x + width + 3, y - 2, borderStart, borderStart);
		GuiUtils.drawGradientRect(z, x - 3, y + height + 2, x + width + 3, y + height + 3, borderEnd, borderEnd);

		for (final Line line : wrapped) {
			font.drawStringWithShadow(line.text, x, y, line.color);
			y += 10;
		}

		GlStateManager.enableLighting();
		GlStateManager.enableDepth();
		RenderHelper.enableStandardItemLighting();
		GlStateManager.enableRescaleNormal();
	}
}
