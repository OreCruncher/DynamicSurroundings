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

package org.orecruncher.dsurround.registry.sound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import it.unimi.dsi.fastutil.objects.Object2FloatOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import net.minecraft.util.ResourceLocation;

/**
 * The individual sound settings read into the sound registry's tables, as the registry loads and as the sound
 * settings screen's Done applies them without reloading the registries
 */
public class SoundSettingsTests {

	private final Set<ResourceLocation> blocked = new ObjectOpenHashSet<>();
	private final Object2IntOpenHashMap<ResourceLocation> cull = new Object2IntOpenHashMap<>();
	private final Object2FloatOpenHashMap<ResourceLocation> volume = new Object2FloatOpenHashMap<>();
	private final List<String> problems = new ArrayList<>();

	private void apply(final String... lines) {
		SoundRegistry.applySoundSettings(lines, 20, this.blocked, this.cull, this.volume, this.problems::add);
	}

	@Test
	void eachActionGoesToItsTable() {
		apply("minecraft:entity.cow.ambient cull 80", "minecraft:entity.pig.ambient block", "dsurround:wind 150",
				"", "minecraft:entity.sheep.ambient 100");
		assertEquals(1, this.cull.size());
		assertEquals(-20, this.cull.getInt(new ResourceLocation("minecraft:entity.cow.ambient")));
		assertTrue(this.blocked.contains(new ResourceLocation("minecraft:entity.pig.ambient")));
		assertEquals(1, this.blocked.size());
		assertEquals(0.8F, this.volume.getFloat(new ResourceLocation("minecraft:entity.cow.ambient")), 1e-6);
		assertEquals(1.5F, this.volume.getFloat(new ResourceLocation("dsurround:wind")), 1e-6);
		assertFalse(this.volume.containsKey(new ResourceLocation("minecraft:entity.sheep.ambient")),
				"a sound at the default volume isn't in the table");
		assertTrue(this.problems.isEmpty(), this.problems.toString());
	}

	@Test
	void applyingAgainReplacesWhatWasThere() {
		apply("minecraft:entity.cow.ambient cull 80", "minecraft:entity.pig.ambient block");
		apply("minecraft:entity.sheep.ambient 50");
		assertTrue(this.blocked.isEmpty());
		assertTrue(this.cull.isEmpty());
		assertEquals(1, this.volume.size());
		assertEquals(0.5F, this.volume.getFloat(new ResourceLocation("minecraft:entity.sheep.ambient")), 1e-6);
	}
}
