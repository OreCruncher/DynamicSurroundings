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

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.orecruncher.lib.ConfigProcessor.RangeFloat;
import org.orecruncher.lib.ConfigProcessor.RangeInt;

/**
 * Each option's range is of its field's kind: OreLib's ConfigProcessor reads a RangeInt for an int option and a
 * RangeFloat for a float one, and passes over any other, so the option had no range at all (Visibility Range, a float
 * marked RangeInt, took any value).
 */
public class ModOptionsRangeTests {

	private static void collect(final Class<?> group, final List<String> wrong) {
		for (final Field field : group.getDeclaredFields()) {
			final Class<?> type = field.getType();
			if (field.isAnnotationPresent(RangeInt.class) && type != int.class && type != Integer.class)
				wrong.add(group.getSimpleName() + "." + field.getName() + " is a " + type + " with a RangeInt");
			if (field.isAnnotationPresent(RangeFloat.class) && type != float.class && type != Float.class)
				wrong.add(group.getSimpleName() + "." + field.getName() + " is a " + type + " with a RangeFloat");
		}
		for (final Class<?> nested : group.getDeclaredClasses())
			collect(nested, wrong);
	}

	@Test
	public void eachRangeIsOfItsOptionsKind() {
		final List<String> wrong = new ArrayList<>();
		collect(ModOptions.class, wrong);
		assertTrue(wrong.isEmpty(), String.join("\n", wrong));
	}
}
