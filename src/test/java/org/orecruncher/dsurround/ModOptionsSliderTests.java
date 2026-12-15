// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.orecruncher.lib.ConfigProcessor.LangKey;
import org.orecruncher.lib.ConfigProcessor.RangeFloat;
import org.orecruncher.lib.ConfigProcessor.RangeInt;
import org.orecruncher.lib.ConfigProcessor.Slider;

/**
 * Each option shown as a slider ({@link Slider}) can be one: a number with both ends of its range set and narrow enough
 * to drag to a value, whole numbers without decimals, and a language key of its own (the config screen finds the
 * option by it).
 */
public class ModOptionsSliderTests {

	// The most values a slider covers: one a pixel or two of a config screen's control
	private static final double MOST_STEPS = 500;

	private static List<Field> sliders() {
		final List<Field> found = new ArrayList<>();
		collect(ModOptions.class, found);
		return found;
	}

	private static void collect(final Class<?> type, final List<Field> found) {
		for (final Field field : type.getDeclaredFields())
			if (field.isAnnotationPresent(Slider.class))
				found.add(field);
		for (final Class<?> nested : type.getDeclaredClasses())
			collect(nested, found);
	}

	@Test
	void thereAreSliders() {
		assertTrue(sliders().size() >= 30, "sliders: " + sliders().size());
	}

	@Test
	void eachSliderHasANarrowRange() {
		for (final Field field : sliders()) {
			final String name = field.getDeclaringClass().getSimpleName() + "." + field.getName();
			final Slider slider = field.getAnnotation(Slider.class);
			if (field.getType() == int.class) {
				final RangeInt range = field.getAnnotation(RangeInt.class);
				assertTrue(range != null && range.min() != Integer.MIN_VALUE && range.max() != Integer.MAX_VALUE,
						name + " needs both ends of its range");
				assertTrue(range.max() - range.min() <= MOST_STEPS, name + " has too wide a range for a slider");
				assertEquals(0, slider.decimals(), name + " is a whole number");
			} else {
				assertEquals(float.class, field.getType(), name + " is an int or a float");
				final RangeFloat range = field.getAnnotation(RangeFloat.class);
				assertTrue(range != null && range.min() != -Float.MAX_VALUE && range.max() != Float.MAX_VALUE,
						name + " needs both ends of its range");
				assertTrue((range.max() - range.min()) * Math.pow(10, slider.decimals()) <= MOST_STEPS,
						name + " has too wide a range for its decimals");
			}
		}
	}

	@Test
	void eachSliderHasALanguageKeyOfItsOwn() {
		final Set<String> keys = new HashSet<>();
		for (final Field field : sliders()) {
			final LangKey key = field.getAnnotation(LangKey.class);
			assertTrue(key != null, field.getName() + " has no language key");
			assertTrue(keys.add(key.value()), field.getName() + " shares its language key");
		}
	}
}
