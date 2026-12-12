// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/lib/config/ConfigElement.java (StringListValue.with) @ 9b47be85

package org.orecruncher.dsurround.client.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModOptions;

import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Writes {@code compatibility.useOursAnyway}, the features that use their own setting though a mod doing the same is
 * installed: for /dsconflicts and the config screen's Compatibility page.
 */
@SideOnly(Side.CLIENT)
public final class ConflictOverrides {

	private ConflictOverrides() {
	}

	/**
	 * Puts a feature's id in the list or takes it out, and saves the configuration
	 */
	public static void set(@Nonnull final String id, final boolean on) {
		final Configuration config = ModBase.config();
		final Property property = property(config);
		property.set(with(property.getStringList(), id, on));
		ConfigSaver.saveAndNotify(config);
	}

	@Nonnull
	static Property property(@Nonnull final Configuration config) {
		return config.getCategory(ModOptions.CATEGORY_COMPATIBILITY).get(ModOptions.CONFIG_USE_OURS_ANYWAY);
	}

	/**
	 * The list with {@code id} in it or not, as {@code on} says, everything else as it was (but blanks and other
	 * spellings of {@code id})
	 */
	@Nonnull
	public static String[] with(@Nonnull final String[] names, @Nonnull final String id, final boolean on) {
		final List<String> result = new ArrayList<>();
		for (final String name : names)
			if (name != null && !name.trim().isEmpty() && !name.trim().toLowerCase(Locale.ROOT).equals(id))
				result.add(name);
		if (on)
			result.add(id);
		return result.toArray(new String[0]);
	}
}
