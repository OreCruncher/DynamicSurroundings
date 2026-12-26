// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/lib/config/compat/ClothAPIFactory.java (toggles) @ 9b47be85
// 26.x source: common/src/main/java/org/orecruncher/dsurround/lib/platform/ConflictOverrideChoices.java @ 9b47be85

package org.orecruncher.dsurround.client.gui;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.lib.compat.FeatureConflict;
import org.orecruncher.dsurround.lib.compat.ModEnvironment;
import org.orecruncher.lib.gui.config.ConfigTooltip;
import org.orecruncher.lib.gui.config.TreeConfigEntries;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;
import net.minecraftforge.fml.client.config.ConfigGuiType;
import net.minecraftforge.fml.client.config.DummyConfigElement;
import net.minecraftforge.fml.client.config.GuiConfig;
import net.minecraftforge.fml.client.config.GuiConfigEntries;
import net.minecraftforge.fml.client.config.IConfigElement;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The config screen's Compatibility entry: a button opening a page with a Yes/No for each feature turned off
 * automatically for a mod installed now (but those that can't use their own setting), writing
 * {@code compatibility.useOursAnyway} on Done. The list itself isn't shown for editing: names of mods not installed
 * now stay in it.
 */
@SideOnly(Side.CLIENT)
public class CompatibilityEntry extends GuiConfigEntries.CategoryEntry {

	// GuiConfig's Done button
	private static final int DONE = 2000;

	public CompatibilityEntry(@Nonnull final GuiConfig owningScreen, @Nonnull final GuiConfigEntries owningEntryList,
			@Nonnull final IConfigElement configElement) {
		super(owningScreen, owningEntryList, configElement);
	}

	@Override
	protected GuiScreen buildChildScreen() {
		return new Page(this.owningScreen);
	}

	@Override
	public boolean mousePressed(final int index, final int x, final int y, final int mouseEvent, final int relativeX,
			final int relativeY) {
		// Made anew each time, so what Cancel left behind isn't shown again
		if (this.btnSelectCategory.mousePressed(this.mc, x, y))
			this.childScreen = buildChildScreen();
		return super.mousePressed(index, x, y, mouseEvent, relativeX, relativeY);
	}

	/**
	 * A feature's Yes/No: Yes while it is in the list. Its tooltip names the mod.
	 */
	static final class Toggle extends DummyConfigElement implements ConfigTooltip.NoDefault {

		final FeatureConflict conflict;

		Toggle(@Nonnull final FeatureConflict conflict, final boolean listed) {
			super(conflict.id(), false, ConfigGuiType.BOOLEAN, conflict.translationKey());
			this.conflict = conflict;
			set(listed);
		}

		@Override
		public String getComment() {
			final String mods = this.conflict.blockingMods().stream().map(ModEnvironment::getModId)
					.collect(Collectors.joining(", "));
			return I18n.format("dsurround.conflict.override.tooltip", mods);
		}

		/**
		 * Its value. DummyConfigElement's set changes the default instead, leaving get() what it was made with, so the
		 * page read every toggle as off on Done.
		 */
		@Override
		public void set(final Object value) {
			this.value = value;
		}
	}

	/**
	 * The page of toggles
	 */
	static final class Page extends GuiConfig {

		Page(@Nonnull final GuiScreen parent) {
			// No configID: with one, Forge's onGuiClosed has the parent build its rows again from the saved config as
			// this page closes (Done or Escape), and the edits made there and not yet saved were lost. Done here saves
			// and notifies itself (actionPerformed). The parent's [Off: mod] marks follow the change the next time the
			// config screen opens
			super(parent, toggles(), ModInfo.MOD_ID, false, false,
					I18n.format("dsurround.cfg.compatibility.UseOursAnyway"));
			if (this.configElements.isEmpty())
				this.titleLine2 = I18n.format("dsurround.conflict.override.none");
		}

		@Nonnull
		private static List<IConfigElement> toggles() {
			final List<String> listed = Arrays.asList(ConflictOverrides.property(ModBase.config()).getStringList());
			final List<IConfigElement> toggles = new ArrayList<>();
			for (final FeatureConflict conflict : FeatureConflict.values())
				if (conflict.overriding() != FeatureConflict.Overriding.NEVER && !conflict.blockingMods().isEmpty())
					toggles.add(new Toggle(conflict, conflict.isListed(listed.toArray(new String[0]))));
			return toggles;
		}

		@Override
		public void initGui() {
			// The main screen's rows and tooltips (ConfigTooltip), not Forge's
			if (!(this.entryList instanceof TreeConfigEntries) || this.needsRefresh) {
				this.entryList = new TreeConfigEntries(this, this.mc);
				this.needsRefresh = false;
			}
			super.initGui();
		}

		@Override
		protected void actionPerformed(@Nonnull final GuiButton button) {
			if (button.id != DONE) {
				super.actionPerformed(button);
				return;
			}
			// The toggles take their values, then each puts its name in the list or takes it out
			this.entryList.saveConfigElements();
			final Configuration config = ModBase.config();
			final Property property = ConflictOverrides.property(config);
			String[] names = property.getStringList();
			for (final IConfigElement element : this.configElements)
				if (element instanceof Toggle)
					names = ConflictOverrides.with(names, ((Toggle) element).conflict.id(), (Boolean) element.get());
			property.set(names);
			ConfigSaver.saveAndNotify(config);
			this.mc.displayGuiScreen(this.parentScreen);
		}
	}
}
