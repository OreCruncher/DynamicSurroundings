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
package org.orecruncher.dsurround.lib;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

public class RuleGuardTests {

	@Test
	public void aFailingRuleCostsOnlyItself() {
		final List<String> applied = new ArrayList<>();
		final List<String> failed = new ArrayList<>();
		RuleGuard.forEach(Arrays.asList("a", "bad", "c"), rule -> {
			if (rule.equals("bad"))
				throw new IllegalArgumentException("malformed");
			applied.add(rule);
		}, (rule, t) -> failed.add(rule + ":" + t.getMessage()));
		assertEquals(Arrays.asList("a", "c"), applied);
		assertEquals(Arrays.asList("bad:malformed"), failed);
	}

	@Test
	public void errorsTheRulesThrowAreCaughtToo() {
		final List<String> failed = new ArrayList<>();
		RuleGuard.forEach(Arrays.asList("a", "b"), rule -> {
			if (rule.equals("a"))
				throw new NoClassDefFoundError("a mod's class");
		}, (rule, t) -> failed.add(rule));
		assertEquals(Arrays.asList("a"), failed);
	}

	@Test
	public void whatTheJvmCantRecoverFromIsRethrown() {
		assertThrows(OutOfMemoryError.class, () -> RuleGuard.forEach(Arrays.asList("a"), rule -> {
			throw new OutOfMemoryError();
		}, (rule, t) -> {
		}));
	}

	@Test
	public void keyedRulesNameTheKeyThatFailed() {
		final Map<String, String> rules = new LinkedHashMap<>();
		rules.put("minecraft:stone", "stone");
		rules.put("minecraft:dirt", null);
		rules.put("minecraft:sand", "sand");
		final List<String> applied = new ArrayList<>();
		final List<String> failed = new ArrayList<>();
		RuleGuard.forEach(rules, (block, acoustic) -> applied.add(acoustic.toUpperCase()),
				(block, t) -> failed.add(block));
		assertEquals(Arrays.asList("STONE", "SAND"), applied);
		assertEquals(Arrays.asList("minecraft:dirt"), failed);
	}
}
