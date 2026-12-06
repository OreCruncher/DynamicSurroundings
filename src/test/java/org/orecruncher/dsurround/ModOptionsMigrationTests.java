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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.client.fx.particle.mote.RippleStyle;
import org.orecruncher.dsurround.config.AuroraQuality;
import org.orecruncher.dsurround.config.AuroraStyle;
import org.orecruncher.dsurround.config.GroundFogQuality;
import org.orecruncher.dsurround.registry.footstep.FootprintStyle;

import net.minecraftforge.common.config.ConfigCategory;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;

/**
 * Configs written by earlier versions, read by ModOptions: the one "Special Effect Range" became a block effect range
 * and an entity effect range, each keeping its value; the styles saved as ordinals (ripples, footprints) or as text
 * (aurora, ground fog) keep their choice as enums.
 */
public class ModOptionsMigrationTests {

	private int blockRange;
	private int entityRange;
	private RippleStyle ripples;
	private FootprintStyle footprints;
	private AuroraStyle aurora;
	private AuroraQuality auroraQuality;
	private GroundFogQuality groundFog;

	@BeforeEach
	public void keep() {
		this.blockRange = ModOptions.blockEffects.blockEffectRange;
		this.entityRange = ModOptions.entityEffects.entityEffectRange;
		this.ripples = ModOptions.blockEffects.waterRippleStyle;
		this.footprints = ModOptions.entityEffects.footprintStyle;
		this.aurora = ModOptions.auroraOptions.style;
		this.auroraQuality = ModOptions.auroraOptions.cinematic.quality;
		this.groundFog = ModOptions.fogOptions.groundFogQuality;
	}

	@AfterEach
	public void restore() {
		ModOptions.blockEffects.blockEffectRange = this.blockRange;
		ModOptions.entityEffects.entityEffectRange = this.entityRange;
		ModOptions.blockEffects.waterRippleStyle = this.ripples;
		ModOptions.entityEffects.footprintStyle = this.footprints;
		ModOptions.auroraOptions.style = this.aurora;
		ModOptions.auroraOptions.cinematic.quality = this.auroraQuality;
		ModOptions.fogOptions.groundFogQuality = this.groundFog;
	}

	// Category, name, value, type, ...; no file: Forge's file constructor asks FML for the game folder
	private static Configuration load(final String... saved) {
		final Configuration config = new Configuration();
		for (int i = 0; i < saved.length; i += 4)
			config.getCategory(saved[i]).put(saved[i + 1],
					new Property(saved[i + 1], saved[i + 2], Property.Type.valueOf(saved[i + 3])));
		ModOptions.load(config);
		return config;
	}

	@Test
	public void theOldRangeIsKeptForBoth() {
		final Configuration config = load("effects", "Special Effect Range", "20", "INTEGER");
		assertEquals(20, ModOptions.blockEffects.blockEffectRange);
		assertEquals(20, ModOptions.entityEffects.entityEffectRange);
		assertFalse(config.hasCategory("effects"));
	}

	@Test
	public void aNewRangeAlreadySetStays() {
		load("effects", "Special Effect Range", "20", "INTEGER", "effects", "Block Effect Range", "50", "INTEGER");
		assertEquals(50, ModOptions.blockEffects.blockEffectRange);
		assertEquals(20, ModOptions.entityEffects.entityEffectRange);
	}

	@Test
	public void flameJetsTurnedOffInTheBlockEffectsStayOff() {
		// Flame jets moved from the block effects to their own group, as the 26.x line's
		final Configuration config = load("blockeffects", "Enable FireJetEffect Jets", "false", "BOOLEAN");
		assertFalse(ModOptions.flameJetOptions.enableFlameJets);
		assertTrue(ModOptions.flameJetOptions.enableLight);
		assertFalse(config.getCategory(ModOptions.CATEGORY_BLOCK_EFFECTS).containsKey("Enable FireJetEffect Jets"));
	}

	@Test
	public void aNewConfigGetsTheDefaults() {
		final Configuration config = load();
		assertEquals(40, ModOptions.blockEffects.blockEffectRange);
		assertEquals(32, ModOptions.entityEffects.entityEffectRange);
		assertSame(RippleStyle.PIXELATED, ModOptions.blockEffects.waterRippleStyle);
		assertSame(FootprintStyle.LOWRES_SQUARE, ModOptions.entityEffects.footprintStyle);
		assertSame(AuroraStyle.CLASSIC, ModOptions.auroraOptions.style);
		assertSame(AuroraQuality.FAST, ModOptions.auroraOptions.cinematic.quality);
		assertSame(GroundFogQuality.FANCY, ModOptions.fogOptions.groundFogQuality);
		assertEquals("lowres_square", config.getCategory(ModOptions.CATEGORY_ENTITY_EFFECTS).get("Footprint Style").getString());
	}

	@Test
	public void stylesSavedAsOrdinalsKeepTheirChoice() {
		final Configuration config = load("rain", "Style of rain water ripple", "1", "INTEGER",
				"effects", "Footprint Style", "4", "INTEGER");
		assertSame(RippleStyle.CIRCLE, ModOptions.blockEffects.waterRippleStyle);
		assertSame(FootprintStyle.PAW, ModOptions.entityEffects.footprintStyle);
		final ConfigCategory effects = config.getCategory(ModOptions.CATEGORY_ENTITY_EFFECTS);
		assertEquals(Property.Type.STRING, effects.get("Footprint Style").getType());
		assertEquals("paw", effects.get("Footprint Style").getString());
	}

	@Test
	public void stylesSavedAsTextKeepTheirChoice() {
		load("aurora", "Style", "cinematic", "STRING", "aurora", "Cinematic Quality", "fancy", "STRING",
				"fog", "Ground Fog Quality", "fabulous", "STRING");
		assertSame(AuroraStyle.CINEMATIC, ModOptions.auroraOptions.style);
		assertSame(AuroraQuality.FANCY, ModOptions.auroraOptions.cinematic.quality);
		assertSame(GroundFogQuality.FABULOUS, ModOptions.fogOptions.groundFogQuality);
	}

	@Test
	public void theChoicesAreTheNames() {
		final Configuration config = load();
		assertEquals("[classic, cinematic]",
				java.util.Arrays.toString(config.getCategory(ModOptions.CATEGORY_AURORA).get("Style").getValidValues()));
		assertEquals("[original, circle, square, pixelated]", java.util.Arrays.toString(
				config.getCategory(ModOptions.CATEGORY_BLOCK_EFFECTS).get("Style of rain water ripple").getValidValues()));
	}
}
