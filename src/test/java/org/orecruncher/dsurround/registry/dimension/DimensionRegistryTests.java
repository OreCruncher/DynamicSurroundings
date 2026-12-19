// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.registry.dimension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.registry.config.DimensionConfig;

/**
 * The registry keeps a merged copy of each dimension's entries: every key has to come through it
 */
public class DimensionRegistryTests {

	@Test
	public void everyKeyComesThroughTheMerge() throws IllegalAccessException {
		final DimensionConfig entry = new DimensionConfig();
		int n = 0;
		for (final Field f : DimensionConfig.class.getFields()) {
			if (Modifier.isStatic(f.getModifiers()))
				continue;
			n++;
			final Class<?> type = f.getType();
			if (type == Integer.class)
				f.set(entry, 7 + n);
			else if (type == Float.class)
				f.set(entry, 1.5F + n);
			else if (type == Boolean.class)
				f.set(entry, Boolean.FALSE);
			else if (type == String.class)
				f.set(entry, "dim" + n);
			else
				throw new AssertionError("a key of a type the test doesn't set: " + f.getName() + " " + type);
		}

		final DimensionConfig merged = new DimensionConfig();
		DimensionRegistry.merge(merged, entry);
		for (final Field f : DimensionConfig.class.getFields()) {
			if (Modifier.isStatic(f.getModifiers()))
				continue;
			assertNotNull(f.get(merged), f.getName() + " is lost merging");
			assertEquals(f.get(entry), f.get(merged), f.getName());
		}
	}
}
