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

package org.orecruncher.dsurround;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.orecruncher.lib.ConfigProcessor.Category;
import org.orecruncher.lib.ConfigProcessor.DefaultValue;
import org.orecruncher.lib.ConfigProcessor.RangeFloat;
import org.orecruncher.lib.ConfigProcessor.RangeInt;

import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;

/**
 * The options were grouped as the 26.x line's are (general, sound system, block effects, waterfalls, weather's storms
 * and precipitation...). A config written before keeps every value: each option of the old layout
 * ({@code options/layout-before-groups.txt}, written from ModOptions before the move) is saved where it was with a
 * value other than its default, and the option where it is now must read it, the old one gone.
 */
public class ModOptionsLayoutTests {

	private static final class Row {
		String category;
		String name;
		String type;
		String path;
		Field field;
		String newCategory;
		Object value;
	}

	@AfterEach
	public void defaults() {
		ModOptions.load(new Configuration());
	}

	private static List<Row> rows() throws IOException {
		final List<Row> rows = new ArrayList<>();
		try (BufferedReader reader = new BufferedReader(new InputStreamReader(
				ModOptionsLayoutTests.class.getResourceAsStream("options/layout-before-groups.txt"),
				StandardCharsets.UTF_8))) {
			String line;
			while ((line = reader.readLine()) != null) {
				if (line.isEmpty() || line.startsWith("#"))
					continue;
				final String[] parts = line.split("\\|");
				final Row row = new Row();
				row.category = parts[0];
				row.name = parts[1];
				row.type = parts[2];
				row.path = parts[3];
				locate(row);
				rows.add(row);
			}
		}
		return rows;
	}

	// The field a path names, and its category as the config file names it
	private static void locate(final Row row) {
		final String[] parts = row.path.split("\\.");
		Class<?> group = ModOptions.class;
		final StringBuilder category = new StringBuilder();
		for (int i = 0; i < parts.length - 1; i++) {
			Class<?> found = null;
			for (final Class<?> c : group.getDeclaredClasses())
				if (c.getSimpleName().equals(parts[i]))
					found = c;
			if (found == null)
				throw new IllegalStateException("No group " + parts[i] + " for " + row.path);
			category.append(category.length() > 0 ? "." : "").append(found.getAnnotation(Category.class).value());
			group = found;
		}
		try {
			row.field = group.getField(parts[parts.length - 1]);
		} catch (final NoSuchFieldException e) {
			throw new IllegalStateException("No field for " + row.path, e);
		}
		row.newCategory = category.toString();
	}

	// A value other than the option's default, within its range
	private static Object changed(final Field field) {
		final String dv = field.getAnnotation(DefaultValue.class).value();
		final Class<?> type = field.getType();
		if (type == boolean.class)
			return !Boolean.parseBoolean(dv);
		if (type == int.class) {
			final int d = Integer.parseInt(dv);
			final RangeInt range = field.getAnnotation(RangeInt.class);
			return range != null && d + 1 > range.max() ? d - 1 : d + 1;
		}
		if (type == float.class) {
			final float d = Float.parseFloat(dv);
			final RangeFloat range = field.getAnnotation(RangeFloat.class);
			if (range == null)
				return d + 1F;
			return d < range.max() ? (d + range.max()) / 2F : (d + range.min()) / 2F;
		}
		if (type == String.class)
			return "changed";
		if (type == String[].class)
			return new String[] { "one", "two" };
		if (type.isEnum()) {
			final Object[] constants = type.getEnumConstants();
			for (int i = 0; i < constants.length; i++)
				if (((Enum<?>) constants[i]).name().equalsIgnoreCase(dv))
					return constants[(i + 1) % constants.length];
		}
		throw new IllegalStateException("No changed value for " + field);
	}

	private static Property saved(final Row row) {
		if ("LIST".equals(row.type))
			return new Property(row.name, (String[]) row.value, Property.Type.STRING);
		final String text;
		if (row.value instanceof Enum)
			text = "INTEGER".equals(row.type) ? Integer.toString(((Enum<?>) row.value).ordinal())
					: ((Enum<?>) row.value).name().toLowerCase(Locale.ROOT);
		else
			text = row.value.toString();
		return new Property(row.name, text, Property.Type.valueOf(row.type));
	}

	@Test
	public void everyOptionKeepsItsValue() throws Exception {
		final List<Row> rows = rows();
		final Configuration config = new Configuration();
		for (final Row row : rows) {
			row.value = changed(row.field);
			config.getCategory(row.category).put(row.name, saved(row));
		}
		ModOptions.load(config);
		for (final Row row : rows) {
			final Object read = row.field.get(null);
			if (row.value instanceof String[])
				assertArrayEquals((String[]) row.value, (String[]) read, row.path);
			else if (row.value instanceof Float)
				assertEquals((Float) row.value, (Float) read, 1e-3F, row.path);
			else
				assertEquals(row.value, read, row.path);
		}
	}

	@Test
	public void theOldPlacesAreGone() throws Exception {
		final List<Row> rows = rows();
		final Configuration config = new Configuration();
		for (final Row row : rows) {
			row.value = changed(row.field);
			config.getCategory(row.category).put(row.name, saved(row));
		}
		ModOptions.load(config);
		for (final Row row : rows)
			if (!row.category.equals(row.newCategory))
				assertFalse(config.hasKey(row.category, row.name), row.category + "/" + row.name);
		for (final String old : new String[] { "asm", "logging", "rain", "biomes", "effects", "player" })
			assertFalse(config.hasCategory(old), old);
	}
}
