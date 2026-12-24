/*
 * This file is part of Dynamic Surroundings, licensed under the MIT License (MIT).
 *
 * Copyright (c) OreCruncher, Abastro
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
// 26.x source: common/src/test/java/org/orecruncher/dsurround/sound/VolumeCategoriesTests.java @ 955eb4df56
// 26.x not taken: b7451e7d97 newer Minecraft's widgets and config; the category volumes are VolumeCategories here
// 26.x not taken: ba3079e617 newer Minecraft's sounds and config; the Footsteps volume is here (VolumeCategories)
// 26.x not taken: 955eb4df56 sourceName's test: the volume group is in the sound's own description here (SoundInstance)
// 26.x source: common/src/test/java/org/orecruncher/dsurround/sound/FootstepSoundsTests.java @ 79527712
package org.orecruncher.dsurround.client.sound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.registry.config.BiomeConfig;
import org.orecruncher.dsurround.registry.config.BlockConfig;
import org.orecruncher.dsurround.registry.config.ModConfiguration;
import org.orecruncher.dsurround.registry.config.SoundConfig;
import org.orecruncher.dsurround.testing.GameStandIn;
import org.orecruncher.dsurround.testing.ShippedConfigs;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;

public class VolumeCategoriesTests {

	static {
		GameStandIn.setUp();
	}

	private static final ResourceLocation FOREST = new ResourceLocation("dsurround", "forest");
	private static final ResourceLocation OWL = new ResourceLocation("dsurround", "owl");

	@AfterEach
	public void reset() {
		VolumeCategories.rebuild(Collections.emptyMap());
		for (final VolumeCategory category : VolumeCategory.values())
			category.setPercent(100);
	}

	private static ISound play(final ResourceLocation sound) {
		return new PositionedSoundRecord(sound, SoundCategory.AMBIENT, 1F, 1F, false, 0, ISound.AttenuationType.LINEAR,
				0F, 0F, 0F);
	}

	private static Map<ResourceLocation, VolumeCategory> forestAndOwl() {
		final Map<ResourceLocation, VolumeCategory> tagged = new HashMap<>();
		tagged.put(FOREST, VolumeCategory.BIOMES);
		tagged.put(OWL, VolumeCategory.ANIMALS);
		return tagged;
	}

	@Test
	public void aCategorysVolumeScalesItsTaggedSounds() {
		VolumeCategories.rebuild(forestAndOwl());
		final ISound forest = play(FOREST);
		final ISound owl = play(OWL);
		final ISound other = play(SoundEvents.BLOCK_STONE_BREAK.getSoundName());
		assertEquals(1F, VolumeCategories.scale(forest));
		VolumeCategory.BIOMES.setPercent(50);
		VolumeCategory.ANIMALS.setPercent(300);
		assertEquals(0.5F, VolumeCategories.scale(forest), 1.0E-6F);
		assertEquals(3F, VolumeCategories.scale(owl), 1.0E-6F);
		assertEquals(1F, VolumeCategories.scale(other));
		assertEquals(VolumeCategory.BIOMES, VolumeCategories.of(forest));
		assertNull(VolumeCategories.of(other));
		// By id: tagged, an untagged mob step, and none
		assertEquals(VolumeCategory.ANIMALS, VolumeCategories.of(OWL));
		assertEquals(VolumeCategory.FOOTSTEPS, VolumeCategories.of(new ResourceLocation("entity.zombie.step")));
		assertNull(VolumeCategories.of(SoundEvents.BLOCK_STONE_BREAK.getSoundName()));
	}

	@Test
	public void theModsOwnFootstepsAreMarkedAsTheyPlay() {
		// A footstep acoustic's sound, untagged by id, is in the footsteps by its mark
		final SoundInstance step = new SoundInstance(new ResourceLocation("dsurround", "stone.stone_walk"),
				SoundCategory.HOSTILE);
		assertNull(VolumeCategories.of(step));
		step.setVolumeCategory(VolumeCategory.FOOTSTEPS);
		assertEquals(VolumeCategory.FOOTSTEPS, VolumeCategories.of(step));
		VolumeCategory.FOOTSTEPS.setPercent(25);
		assertEquals(0.25F, VolumeCategories.scale(step), 1.0E-6F);
	}

	@Test
	public void aSoundInACategoryTurnedOffIsntPlayedAtAll() {
		VolumeCategories.rebuild(forestAndOwl());
		assertFalse(VolumeCategories.isSilenced(FOREST));
		VolumeCategory.BIOMES.setPercent(0);
		assertTrue(VolumeCategories.isSilenced(FOREST));
		assertTrue(VolumeCategories.isSilenced(play(FOREST)));
		assertFalse(VolumeCategories.isSilenced(OWL));
		assertFalse(VolumeCategories.isSilenced(SoundEvents.BLOCK_STONE_BREAK.getSoundName()));
		// Turned down but not off still plays
		VolumeCategory.BIOMES.setPercent(1);
		assertFalse(VolumeCategories.isSilenced(FOREST));
	}

	@Test
	public void theVolumesAreTheOptions() {
		VolumeCategory.ANIMALS.setPercent(40);
		assertEquals(40, ModOptions.soundOptions.categoryVolumes.animals);
		ModOptions.soundOptions.categoryVolumes.blockAmbience = 250;
		assertEquals(250, VolumeCategory.BLOCK_AMBIENCE.percent());
		assertEquals(VolumeCategory.BLOCK_AMBIENCE, VolumeCategory.byName("Block_Ambience"));
		assertNull(VolumeCategory.byName("music"));
	}

	// The footsteps

	@Test
	public void everyBlockStepSoundIsAFootstep() {
		FootstepSounds.rebuild(Collections.emptySet());
		assertTrue(FootstepSounds.steps().size() > 10, "block step sounds: " + FootstepSounds.steps().size());
		assertTrue(FootstepSounds.isStep(SoundEvents.BLOCK_STONE_STEP.getSoundName()));
		assertTrue(FootstepSounds.isStep(SoundEvents.BLOCK_GRASS_STEP.getSoundName()));
		assertTrue(FootstepSounds.isStep(SoundEvents.BLOCK_CLOTH_STEP.getSoundName()));
		assertFalse(FootstepSounds.isStep(SoundEvents.BLOCK_STONE_BREAK.getSoundName()));
	}

	@Test
	public void mobStepSoundsAreFootsteps() {
		final Set<ResourceLocation> none = Collections.emptySet();
		assertTrue(FootstepSounds.isStep(new ResourceLocation("entity.zombie.step"), none));
		assertTrue(FootstepSounds.isStep(new ResourceLocation("entity.spider.step"), none));
		assertTrue(FootstepSounds.isStep(new ResourceLocation("entity.horse.step_wood"), none));
		// Any namespace: a mod's mob
		assertTrue(FootstepSounds.isStep(new ResourceLocation("somemod", "entity.golem.step"), none));
		assertFalse(FootstepSounds.isStep(new ResourceLocation("entity.zombie.ambient"), none));
	}

	// The shipped sounds.json's tags

	private static JsonObject sounds() throws IOException {
		try (Reader in = new InputStreamReader(
				VolumeCategoriesTests.class.getResourceAsStream("/assets/dsurround/sounds.json"),
				StandardCharsets.UTF_8)) {
			return new JsonParser().parse(in).getAsJsonObject();
		}
	}

	private static String categoryOf(final JsonObject sounds, final String sound) {
		final JsonObject entry = sounds.getAsJsonObject(sound);
		if (entry == null)
			return "(not in sounds.json)";
		final JsonElement category = entry.get("ds_volume_category");
		return category == null ? null : category.getAsString();
	}

	private static List<ModConfiguration> ours() {
		final List<String> problems = new ArrayList<>();
		final List<ModConfiguration> configs = ShippedConfigs.ours().load(problems::add);
		assertTrue(problems.isEmpty(), problems.toString());
		return configs;
	}

	// A config's sound, as the registries name it: ours without the namespace
	private static String ourName(final String sound) {
		return sound.startsWith("dsurround:") ? sound.substring("dsurround:".length()) : null;
	}

	@Test
	public void everyBiomeSoundOfOursIsInACategory() throws IOException {
		// Loops are beds, so biomes; spot and periodic sounds are biomes or animals
		final JsonObject sounds = sounds();
		final Set<String> wrong = new TreeSet<>();
		for (final ModConfiguration cfg : ours())
			for (final BiomeConfig biome : cfg.biomes)
				for (final SoundConfig sound : biome.sounds) {
					final String name = sound.sound == null ? null : ourName(sound.sound);
					if (name == null)
						continue;
					final String category = categoryOf(sounds, name);
					final boolean loop = sound.soundType == null || "background".equalsIgnoreCase(sound.soundType);
					final boolean player = "player".equals(sound.soundCategory) || "players".equals(sound.soundCategory);
					if (player)
						continue;
					if (loop ? !"biomes".equals(category)
							: !("biomes".equals(category) || "animals".equals(category)))
						wrong.add(name + " (" + (loop ? "loop" : sound.soundType) + "): " + category);
				}
		assertTrue(wrong.isEmpty(), "biome sounds not in biomes or animals: " + wrong);
	}

	@Test
	public void everyBlockSoundOfOursIsInACategory() throws IOException {
		// What blocks play: block ambience, but for the creatures, which are animals
		final JsonObject sounds = sounds();
		final Set<String> wrong = new TreeSet<>();
		for (final ModConfiguration cfg : ours())
			for (final BlockConfig block : cfg.blocks)
				for (final SoundConfig sound : block.sounds) {
					final String name = sound.sound == null ? null : ourName(sound.sound);
					if (name == null)
						continue;
					final String category = categoryOf(sounds, name);
					if (!"block_ambience".equals(category) && !"animals".equals(category))
						wrong.add(name + ": " + category);
				}
		assertTrue(wrong.isEmpty(), "block sounds not in block ambience or animals: " + wrong);
	}

	@Test
	public void everyFootstepSoundOfOursIsTagged() throws IOException {
		// The acoustics' sounds (ours a material each, "stone.stone_walk"), and the armor's
		final JsonObject sounds = sounds();
		final Set<String> footsteps = new HashSet<>();
		for (final Map.Entry<String, JsonElement> e : sounds.entrySet())
			if ("footsteps".equals(categoryOf(sounds, e.getKey())))
				footsteps.add(e.getKey());
		for (final String sound : new String[] { "stone.stone_walk", "grass.grass_run", "armor.heavy_walk",
				"floorsqueak.floorsqueak", "wet_slap.slap", "water.water_through" })
			assertTrue(footsteps.contains(sound), sound);
		for (final String sound : new String[] { "sword.swing", "bow.pull", "jump", "heartbeat", "crafting" })
			assertFalse(footsteps.contains(sound), sound);
	}
}
