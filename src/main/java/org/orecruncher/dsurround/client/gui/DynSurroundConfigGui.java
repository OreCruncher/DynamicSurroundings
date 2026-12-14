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
import java.util.Collections;
import java.util.List;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.config.ConfigPreset;
import org.orecruncher.dsurround.config.PresetLoader;
import org.orecruncher.dsurround.gui.sound.IndividualSoundControlScreen;
import org.orecruncher.lib.gui.GuiConfigBase;

import net.minecraft.client.gui.GuiScreen;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.fml.client.config.DummyConfigElement.DummyCategoryElement;
import net.minecraftforge.fml.client.config.GuiConfig;
import net.minecraftforge.fml.client.config.GuiConfigEntries;
import net.minecraftforge.fml.client.config.IConfigElement;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class DynSurroundConfigGui extends GuiConfigBase {

	private final Configuration config = ModBase.config();
	// The presets as the game has them now (dsconfigs/presets.json), read as the screen opens
	private final List<ConfigPreset> presets = PresetLoader.current();

	public DynSurroundConfigGui(final GuiScreen parentScreen) {
		super(parentScreen, new ArrayList<>(), ModInfo.MOD_ID, false, false, ModInfo.MOD_NAME);
		this.titleLine2 = this.config.getConfigFile().getAbsolutePath();

		// The presets, a row of buttons for each group, first, as the 26.x line's screen has them
		for (final String group : ConfigPreset.groups(this.presets))
			this.configElements.add(new DummyCategoryElement(group, ConfigPreset.groupLanguageKey(group),
					Collections.emptyList(), PresetButtonsEntry.class));

		// The individual sound settings, a screen of their own (the 26.x line's): a button opening it
		this.configElements.add(new DummyCategoryElement("Individual Sound Configuration", "dsurround.cfg.individual",
				Collections.emptyList(), IndividualSoundsEntry.class));

		// The categories as sections that fold open, as the 26.x line's screen has (TreeConfigEntries): its groups
		// in its order, this line's own (speech bubbles, profiles, commands) before diagnostics
		addConfigCategory(ModOptions.CATEGORY_GENERAL);
		// A page of Yes/No for the features turned off automatically for an installed mod, as the 26.x line's
		// Compatibility group has (its list option is hidden)
		this.configElements.add(new DummyCategoryElement("Compatibility", "dsurround.cfg.compatibility",
				Collections.emptyList(), CompatibilityEntry.class));
		addConfigCategory(ModOptions.CATEGORY_SOUND_SYSTEM);
		addConfigCategory(ModOptions.CATEGORY_ENHANCED_SOUNDS);
		addConfigCategory(ModOptions.CATEGORY_SOUND);
		addConfigCategory(ModOptions.CATEGORY_SCARY_CONTENT);
		addConfigCategory(ModOptions.CATEGORY_BLOCK_EFFECTS);
		addConfigCategory(ModOptions.CATEGORY_WATERFALLS);
		addConfigCategory(ModOptions.CATEGORY_FLAME_JETS);
		addConfigCategory(ModOptions.CATEGORY_FIREFLIES);
		addConfigCategory(ModOptions.CATEGORY_ENTITY_EFFECTS);
		addConfigCategory(ModOptions.CATEGORY_FOOTSTEPS);
		addConfigCategory(ModOptions.CATEGORY_PARTICLES);
		addConfigCategory(ModOptions.CATEGORY_WEATHER);
		addConfigCategory(ModOptions.CATEGORY_SEASONS);
		addConfigCategory(ModOptions.CATEGORY_FOG);
		addConfigCategory(ModOptions.CATEGORY_AURORA);
		addConfigCategory(ModOptions.CATEGORY_WORLD_ACTORS);
		addConfigCategory(ModOptions.CATEGORY_MUSIC_MANAGER);
		addConfigCategory(ModOptions.CATEGORY_SPEECH_BUBBLES);
		addConfigCategory(ModOptions.CATEGORY_PROFILES);
		addConfigCategory(ModOptions.CATEGORY_COMMANDS);
		addConfigCategory(ModOptions.CATEGORY_DIAGNOSTICS);
	}

	private void addConfigCategory(@Nonnull final String category) {
		TreeConfigEntries.addCategory(this.configElements, this.config.getCategory(category));
	}

	/**
	 * The presets offered on the screen, in order
	 */
	@Nonnull
	public List<ConfigPreset> presets() {
		return this.presets;
	}

	@Override
	public void initGui() {
		// The categories fold open in place (GuiConfig makes a plain list of its own until here)
		if (!(this.entryList instanceof TreeConfigEntries) || this.needsRefresh) {
			this.entryList = new TreeConfigEntries(this, this.mc);
			this.needsRefresh = false;
		}
		super.initGui();
	}

	@Override
	protected void doFixups() {
		ConfigSaver.save(this.config);
	}

	/**
	 * The config screen's entry for the individual sound settings: a button opening their screen, made anew each
	 * time, so what Cancel left behind isn't shown again. It edits and saves the settings itself.
	 */
	public static class IndividualSoundsEntry extends GuiConfigEntries.CategoryEntry {

		public IndividualSoundsEntry(@Nonnull final GuiConfig owningScreen, @Nonnull final GuiConfigEntries owningEntryList,
				@Nonnull final IConfigElement configElement) {
			super(owningScreen, owningEntryList, configElement);
		}

		@Override
		protected GuiScreen buildChildScreen() {
			return new IndividualSoundControlScreen(this.owningScreen, true);
		}

		@Override
		public boolean mousePressed(final int index, final int x, final int y, final int mouseEvent, final int relativeX,
				final int relativeY) {
			if (this.btnSelectCategory.mousePressed(this.mc, x, y))
				this.childScreen = buildChildScreen();
			return super.mousePressed(index, x, y, mouseEvent, relativeX, relativeY);
		}
	}

}
