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
import java.util.Map.Entry;

import javax.annotation.Nonnull;

import org.apache.commons.lang3.StringUtils;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.client.sound.SoundEngine;
import org.orecruncher.dsurround.registry.RegistryManager;
import org.orecruncher.dsurround.registry.sound.SoundRegistry;
import org.orecruncher.lib.ConfigProcessor;
import org.orecruncher.lib.gui.GuiConfigBase;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.config.ConfigCategory;
import net.minecraftforge.common.config.ConfigElement;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class DynSurroundConfigGui extends GuiConfigBase {

	private final Configuration config = ModBase.config();

	private final ConfigCategory soundCategory;

	public DynSurroundConfigGui(final GuiScreen parentScreen) {
		super(parentScreen, new ArrayList<>(), ModInfo.MOD_ID, false, false, ModInfo.MOD_NAME);
		this.titleLine2 = this.config.getConfigFile().getAbsolutePath();

		// Synthetic options for handling sound blocking and volume
		this.soundCategory = new ConfigCategory("Individual Sound Configuration")
				.setLanguageKey("dsurround.cfg.individual");
		ConfigElement soundElement = new ConfigElement(this.soundCategory);
		generateSoundList(this.soundCategory);
		this.configElements.add(soundElement);

		// The categories as sections that fold open, as the 26.x line's screen has (TreeConfigEntries): its groups
		// in its order, this line's own (speech bubbles, profiles, commands) before diagnostics. The individual sound
		// settings, hundreds of rows, stay a screen of their own.
		addConfigCategory(ModOptions.CATEGORY_GENERAL);
		addConfigCategory(ModOptions.CATEGORY_SOUND_SYSTEM);
		addConfigCategory(ModOptions.CATEGORY_SOUND);
		addConfigCategory(ModOptions.CATEGORY_BLOCK_EFFECTS);
		addConfigCategory(ModOptions.CATEGORY_WATERFALLS);
		addConfigCategory(ModOptions.CATEGORY_FIREFLIES);
		addConfigCategory(ModOptions.CATEGORY_ENTITY_EFFECTS);
		addConfigCategory(ModOptions.CATEGORY_FOOTSTEPS);
		addConfigCategory(ModOptions.CATEGORY_PARTICLES);
		addConfigCategory(ModOptions.CATEGORY_WEATHER);
		addConfigCategory(ModOptions.CATEGORY_FOG);
		addConfigCategory(ModOptions.CATEGORY_AURORA);
		addConfigCategory(ModOptions.CATEGORY_SPEECH_BUBBLES);
		addConfigCategory(ModOptions.CATEGORY_PROFILES);
		addConfigCategory(ModOptions.CATEGORY_COMMANDS);
		addConfigCategory(ModOptions.CATEGORY_DIAGNOSTICS);
	}

	private void addConfigCategory(@Nonnull final String category) {
		TreeConfigEntries.addCategory(this.configElements, this.config.getCategory(category));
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
		saveSoundList();
		this.config.save();
		ConfigProcessor.process(this.config, ModOptions.class);
	}

	protected void saveSoundList() {
		final List<String> soundVolumes = new ArrayList<>();

		for (final Entry<String, Property> entry : this.soundCategory.entrySet()) {
			final String parms = entry.getValue().getString();
			if (StringUtils.isEmpty(parms))
				continue;
			soundVolumes.add(entry.getKey() + " " + parms);
		}

		final String[] results = soundVolumes.toArray(new String[0]);
		this.config.getCategory(ModOptions.CATEGORY_SOUND).get(ModOptions.CONFIG_SOUND_SETTINGS).set(results);
	}

	protected void generateSoundList(final ConfigCategory cat) {
		cat.setRequiresMcRestart(false);
		cat.setRequiresWorldRestart(false);

		final List<String> sounds = new ArrayList<>();
		for (final Object resource : SoundEngine.instance().getSoundRegistry().getKeys())
			sounds.add(resource.toString());
		Collections.sort(sounds);

		final SoundRegistry registry = RegistryManager.SOUND;
		for (final String sound : sounds) {
			final Property prop = new Property(sound, "", Property.Type.STRING);
			prop.setDefaultValue("");
			prop.setRequiresMcRestart(false);
			prop.setRequiresWorldRestart(false);
			prop.setConfigEntryClass(SoundConfigEntry.class);
			final StringBuilder builder = new StringBuilder();
			final ResourceLocation res = new ResourceLocation(sound);
			if (registry.isSoundBlocked(res))
				builder.append(GuiConstants.TOKEN_BLOCK).append(' ');
			if (registry.isSoundCulled(res))
				builder.append(GuiConstants.TOKEN_CULL).append(' ');
			final float v = registry.getVolumeScale(res);
			if (v != 1.0F)
				builder.append((int) (v * 100F));
			prop.setValue(builder.toString());
			cat.put(sound, prop);
		}
	}

}
