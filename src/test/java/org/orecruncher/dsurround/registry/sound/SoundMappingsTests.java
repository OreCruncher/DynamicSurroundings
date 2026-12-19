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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.registry.config.SoundMappingConfig;

import net.minecraft.util.ResourceLocation;

public class SoundMappingsTests {

	private static final ResourceLocation ARROW = new ResourceLocation("minecraft:entity.arrow.shoot");

	private static SoundMappingConfig mapping(final String event, final String sound) {
		final SoundMappingConfig m = new SoundMappingConfig();
		m.soundEvent = event;
		m.sound = sound;
		return m;
	}

	@Test
	public void aMappingIsFound() {
		final SoundMappings mappings = new SoundMappings();
		mappings.add(mapping("minecraft:entity.arrow.shoot", "dsurround:bow.loose"));
		assertEquals(new ResourceLocation("dsurround:bow.loose"), mappings.get(ARROW));
		assertNull(mappings.get(new ResourceLocation("minecraft:entity.skeleton.shoot")));
	}

	@Test
	public void anEventWithoutANamespaceIsVanillas() {
		final SoundMappings mappings = new SoundMappings();
		mappings.add(mapping(" entity.arrow.shoot ", "dsurround:bow.loose"));
		assertEquals(new ResourceLocation("dsurround:bow.loose"), mappings.get(ARROW));
	}

	@Test
	public void aLaterMappingTakesThePlace() {
		final SoundMappings mappings = new SoundMappings();
		mappings.add(mapping("minecraft:entity.arrow.shoot", "dsurround:bow.loose"));
		mappings.add(mapping("minecraft:entity.arrow.shoot", "somemod:arrow"));
		assertEquals(new ResourceLocation("somemod:arrow"), mappings.get(ARROW));
		assertEquals(1, mappings.size());
	}

	@Test
	public void anEmptySoundTakesTheMappingAway() {
		final SoundMappings mappings = new SoundMappings();
		mappings.add(mapping("minecraft:entity.arrow.shoot", "dsurround:bow.loose"));
		mappings.add(mapping("minecraft:entity.arrow.shoot", ""));
		assertNull(mappings.get(ARROW));
		mappings.add(mapping("minecraft:entity.arrow.shoot", null));
		assertEquals(0, mappings.size());
	}

	@Test
	public void aMappingWithoutAnEventIsRefused() {
		final SoundMappings mappings = new SoundMappings();
		assertThrows(IllegalArgumentException.class, () -> mappings.add(mapping(null, "dsurround:bow.loose")));
		assertThrows(IllegalArgumentException.class, () -> mappings.add(mapping(" ", "dsurround:bow.loose")));
	}
}
