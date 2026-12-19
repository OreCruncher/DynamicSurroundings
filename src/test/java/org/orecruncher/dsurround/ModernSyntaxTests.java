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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;

import org.junit.jupiter.api.Test;

import net.minecraft.util.EnumFacing;

/**
 * The newer syntax Jabel lets the build take (build.gradle) compiles, and runs on Java 8, where the tests run: if
 * Jabel goes, this stops compiling
 */
public class ModernSyntaxTests {

	@Test
	void runsOnJava8() {
		assertTrue(System.getProperty("java.specification.version").startsWith("1.8"),
				"the tests should run on the Java 8 toolchain, as the game does");
	}

	@Test
	void localVariableTypes() {
		var list = new ArrayList<String>();
		list.add("rain");
		for (var s : list)
			assertEquals("rain", s);
	}

	@Test
	void switchExpressions() {
		var horizontal = 0;
		for (var face : EnumFacing.values()) {
			var kind = switch (face) {
				case UP, DOWN -> "vertical";
				default -> {
					horizontal++;
					yield "horizontal";
				}
			};
			assertEquals(face.getAxis().isVertical() ? "vertical" : "horizontal", kind);
		}
		assertEquals(4, horizontal);
	}

	@Test
	void instanceofPatterns() {
		Object value = "snow";
		if (value instanceof String s && !s.isEmpty())
			assertEquals(4, s.length());
		else
			throw new AssertionError("pattern didn't match");
	}

	@Test
	void textBlocks() {
		var json = """
				{"wind": 2}
				""";
		assertEquals("{\"wind\": 2}\n", json);
	}
}
