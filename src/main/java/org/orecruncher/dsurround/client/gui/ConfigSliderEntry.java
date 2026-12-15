// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.client.gui;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.config.Slider;
import org.orecruncher.lib.ConfigProcessor.LangKey;

import net.minecraftforge.common.config.Property;
import net.minecraftforge.fml.client.config.ConfigGuiType;
import net.minecraftforge.fml.client.config.GuiConfig;
import net.minecraftforge.fml.client.config.GuiConfigEntries;
import net.minecraftforge.fml.client.config.GuiSlider;
import net.minecraftforge.fml.client.config.IConfigElement;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * A config screen row with a slider over an option's range, for the options marked {@link Slider} (the 26.x line's
 * config screen has sliders where Forge's has text fields). Forge's own slider row, showing and saving a fractional
 * option to its {@link Slider#decimals()}: Forge's shows one decimal and saves the slider's unrounded value.
 * <p>
 * An option is matched to its field by language key, which every option has and the rows carry.
 */
@SideOnly(Side.CLIENT)
public class ConfigSliderEntry extends GuiConfigEntries.NumberSliderEntry {

	// Each slider option's language key, with its annotation
	private static Map<String, Slider> sliders;

	private final int decimals;

	public ConfigSliderEntry(@Nonnull final GuiConfig owningScreen, @Nonnull final GuiConfigEntries owningEntryList,
			@Nonnull final IConfigElement configElement) {
		super(owningScreen, owningEntryList, configElement);
		final Slider slider = sliderOf(configElement.getLanguageKey());
		this.decimals = slider == null ? 0 : slider.decimals();
		if (!this.isInteger()) {
			slider().precision = this.decimals;
			slider().updateSlider();
		}
	}

	/**
	 * Shows the property as a slider in the config screen, if its option is marked {@link Slider}
	 */
	public static void apply(@Nonnull final Property property) {
		if (sliderOf(property.getLanguageKey()) != null)
			property.setConfigEntryClass(ConfigSliderEntry.class);
	}

	@Nullable
	static Slider sliderOf(@Nullable final String languageKey) {
		if (sliders == null) {
			final Map<String, Slider> found = new HashMap<>();
			collect(ModOptions.class, found);
			sliders = found;
		}
		return languageKey == null ? null : sliders.get(languageKey);
	}

	private static void collect(@Nonnull final Class<?> type, @Nonnull final Map<String, Slider> found) {
		for (final Field field : type.getDeclaredFields()) {
			final Slider slider = field.getAnnotation(Slider.class);
			final LangKey key = field.getAnnotation(LangKey.class);
			if (slider != null && key != null)
				found.put(key.value(), slider);
		}
		for (final Class<?> nested : type.getDeclaredClasses())
			collect(nested, found);
	}

	private boolean isInteger() {
		return this.configElement.getType() == ConfigGuiType.INTEGER;
	}

	private GuiSlider slider() {
		return (GuiSlider) this.btnValue;
	}

	/**
	 * The slider's value as shown, to its decimal places
	 */
	private double rounded() {
		final double scale = Math.pow(10, this.decimals);
		return Math.round(slider().getValue() * scale) / scale;
	}

	@Override
	public boolean isChanged() {
		if (this.isInteger())
			return super.isChanged();
		return this.rounded() != Double.parseDouble(String.valueOf(this.configElement.get()));
	}

	@Override
	public boolean saveConfigElement() {
		if (this.isInteger())
			return super.saveConfigElement();
		if (this.enabled() && this.isChanged()) {
			this.configElement.set(this.rounded());
			return this.configElement.requiresMcRestart();
		}
		return false;
	}
}
