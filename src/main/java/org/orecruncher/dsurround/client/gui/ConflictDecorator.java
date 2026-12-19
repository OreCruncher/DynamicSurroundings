// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.client.gui;

import java.util.List;
import java.util.stream.Collectors;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.lib.compat.FeatureConflict;
import org.orecruncher.dsurround.lib.compat.ModEnvironment;
import org.orecruncher.lib.gui.config.ConfigTooltip;

import net.minecraft.client.resources.I18n;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.client.config.IConfigElement;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * What the config screen (OreLib's {@code TreeConfigEntries} and {@code ConfigTooltip}) adds to a setting another
 * mod turns off ({@link FeatureConflict#settings()}, matched by language key): {@code [Off: livinghorizons]} in red
 * after its name, and a line in its tooltip saying why, or that it is used anyway.
 */
@SideOnly(Side.CLIENT)
public final class ConflictDecorator implements ConfigTooltip.Decorator {

	public static final ConflictDecorator INSTANCE = new ConflictDecorator();

	private ConflictDecorator() {
	}

	@Override
	@Nonnull
	public String labelSuffix(@Nonnull final IConfigElement element) {
		final StringBuilder marker = new StringBuilder();
		for (final FeatureConflict conflict : FeatureConflict.forSetting(element.getLanguageKey()))
			if (conflict.isBlocked())
				marker.append(' ').append(TextFormatting.RED)
						.append(I18n.format("dsurround.cfg.conflict.marker", modsOf(conflict)));
		return marker.toString();
	}

	@Override
	public void addLines(@Nonnull final IConfigElement element, @Nonnull final List<ConfigTooltip.Line> lines) {
		for (final FeatureConflict conflict : FeatureConflict.forSetting(element.getLanguageKey())) {
			lines.add(new ConfigTooltip.Line(" ", ConfigTooltip.DESCRIPTION_COLOR));
			final String mods = modsOf(conflict);
			if (!conflict.isBlocked())
				lines.add(new ConfigTooltip.Line(I18n.format("dsurround.cfg.tooltip.conflict.overridden", mods),
						ConfigTooltip.DESCRIPTION_COLOR));
			else if (conflict.overriding() == FeatureConflict.Overriding.NEVER)
				lines.add(new ConfigTooltip.Line(I18n.format("dsurround.cfg.tooltip.conflict.never", mods),
						ConfigTooltip.RESTART_COLOR));
			else
				lines.add(new ConfigTooltip.Line(I18n.format("dsurround.cfg.tooltip.conflict", mods),
						ConfigTooltip.RESTART_COLOR));
		}
	}

	@Nonnull
	private static String modsOf(@Nonnull final FeatureConflict conflict) {
		return conflict.blockingMods().stream().map(ModEnvironment::getModId).collect(Collectors.joining(", "));
	}
}
