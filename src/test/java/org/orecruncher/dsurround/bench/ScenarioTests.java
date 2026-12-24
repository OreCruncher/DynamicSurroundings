/* This file is part of Dynamic Surroundings, licensed under the MIT License (MIT).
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

// 26.x source: common/src/test/java/org/orecruncher/dsurround/bench/ScenarioTests.java @ 968443f821
// 26.x not taken: 792bfb9642 a command with nothing to change isn't a failure here either (ScenarioRunner)
// 26.x not taken: ff0ddde998 scenes take offsetX and offsetZ here
// 26.x not taken: 5601cf5daa settled commands are here; 1.12.2 has one graphics API
// 26.x not taken: 68bfe18310 26.x's command sources; commands run as the player through 1.12.2's own sender here
// 26.x not taken: 7edbb63d59 no shader-pack lightning here
// 26.x not taken: df1d939951 scenes in another dimension and a run's own window size: this line's bench has neither

package org.orecruncher.dsurround.bench;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * The scenario format: what a file says, the order runs are made in, and the shipped scenarios reading.
 */
public class ScenarioTests {

	private static Scenario parse(final String json) {
		return Scenario.parse("test", new JsonParser().parse(json).getAsJsonObject());
	}

	@Test
	public void theRunsAreRepeatedEveryOtherTimeReversed() {
		final Scenario scenario = parse("{\"repeats\": 3, \"scenes\": {\"s\": {}},"
				+ " \"runs\": [{\"label\": \"a\", \"scene\": \"s\"}, {\"label\": \"b\", \"scene\": \"s\"}]}");
		final List<String> order = scenario.order().stream().map(r -> r.label).collect(Collectors.toList());
		assertEquals("[a, b, b, a, a, b]", order.toString());
	}

	@Test
	public void aRunTakesItsSettingSetsThenItsOwn() {
		final Scenario scenario = parse("{\"scenes\": {\"s\": {}},"
				+ " \"settingSets\": {\"off\": {\"auroraOptions.enableAuroras\": false, \"weatherOptions.storms.allowBackgroundThunder\": false}},"
				+ " \"runs\": [{\"label\": \"a\", \"scene\": \"s\", \"use\": \"off\","
				+ " \"settings\": {\"weatherOptions.storms.allowBackgroundThunder\": true}}]}");
		final Scenario.Run run = scenario.runs.get(0);
		assertEquals(2, run.settings.size());
		assertTrue(run.settings.get("weatherOptions.storms.allowBackgroundThunder").getAsBoolean());
		assertEquals(false, run.settings.get("auroraOptions.enableAuroras").getAsBoolean());
	}

	@Test
	public void theDefaultsAreTheTwentySixLinesOnes() {
		final Scenario scenario = parse("{\"scenes\": {\"s\": {\"offset\": [160, -20]}}, \"runs\": [{\"scene\": \"s\"}]}");
		assertEquals("bench", scenario.world);
		assertNull(scenario.seed);
		assertEquals(15, scenario.warmup);
		assertEquals(60, scenario.record);
		assertTrue(scenario.screenshot);
		final Scenario.Scene scene = scenario.scenes.get("s");
		assertEquals("general", scene.profile);
		assertEquals(160, scene.offsetX);
		assertEquals(-20, scene.offsetZ);
		assertEquals("s-0", scenario.runs.get(0).label);
	}

	@Test
	public void mistakesAreSaid() {
		assertThrows(IllegalArgumentException.class, () -> parse("{\"scenes\": {}, \"runs\": []}"));
		assertThrows(IllegalArgumentException.class,
				() -> parse("{\"scenes\": {}, \"runs\": [{\"scene\": \"missing\"}]}"));
		assertThrows(IllegalArgumentException.class,
				() -> parse("{\"scenes\": {\"s\": {}}, \"runs\": [{\"scene\": \"s\", \"use\": \"none\"}]}"));
	}

	@Test
	public void scenesMayPlaySounds() {
		final Scenario scenario = parse("{\"volume\": 0.05,"
				+ " \"scenes\": {\"box\": {\"sounds\": ["
				+ " {\"id\": \"minecraft:block.stone_button.click_on\", \"perSecond\": 20, \"minRadius\": 1.5, \"radius\": 5, \"seed\": 7},"
				+ " {\"id\": \"minecraft:block.portal.ambient\", \"count\": 8}]}, \"plain\": {}},"
				+ " \"runs\": [{\"scene\": \"box\"}]}");
		assertEquals(0.05F, scenario.volume, 1e-6);
		final List<Scenario.Sounds> sounds = scenario.scenes.get("box").sounds;
		final Scenario.Sounds click = sounds.get(0);
		assertEquals("minecraft:block.stone_button.click_on", click.id);
		assertEquals(20, click.perSecond, 1e-9);
		assertEquals(0, click.count);
		assertEquals(1.5, click.minRadius, 1e-9);
		assertEquals(5, click.radius, 1e-9);
		assertEquals(7, click.seed);
		// Left out: no rate, from the player out to 8 blocks, full volume and pitch, seed 1
		final Scenario.Sounds hum = sounds.get(1);
		assertEquals(0, hum.perSecond, 1e-9);
		assertEquals(8, hum.count);
		assertEquals(0, hum.minRadius, 1e-9);
		assertEquals(8, hum.radius, 1e-9);
		assertEquals(1F, hum.volume, 1e-6);
		assertEquals(1F, hum.pitch, 1e-6);
		assertEquals(1, hum.seed);
		assertTrue(scenario.scenes.get("plain").sounds.isEmpty());
	}

	@Test
	public void aSoundNeedsAnIdARateOrCountAndAShell() {
		for (final String sound : new String[] { "{\"perSecond\": 1}", "{\"id\": \"a:b\"}",
				"{\"id\": \"a:b\", \"count\": 1, \"minRadius\": 9, \"radius\": 4}" })
			assertThrows(IllegalArgumentException.class, () -> parse(
					"{\"scenes\": {\"s\": {\"sounds\": [" + sound + "]}}, \"runs\": [{\"scene\": \"s\"}]}"), sound);
	}

	@Test
	public void readsTheSoundScenario() throws Exception {
		final Scenario scenario = Scenario.read(Paths.get("scripts", "bench", "sound.json"));
		assertTrue(scenario.volume != null && scenario.volume > 0);
		for (final Scenario.Scene scene : scenario.scenes.values())
			assertFalse(scene.sounds.isEmpty());
		// Each run of a scene hears the same sounds: the occluded scene's from the same seeds as the box's
		final List<Scenario.Sounds> enclosed = scenario.scenes.get("sound-enclosed").sounds;
		final List<Scenario.Sounds> occluded = scenario.scenes.get("sound-occluded").sounds;
		for (int i = 0; i < enclosed.size(); i++)
			assertEquals(enclosed.get(i).seed, occluded.get(i).seed);
	}

	@Test
	public void theShippedScenariosRead() throws Exception {
		final Path folder = Paths.get("scripts", "bench");
		try (Stream<Path> files = Files.list(folder)) {
			for (final Path file : files.filter(f -> f.toString().endsWith(".json")).collect(Collectors.toList())) {
				final Scenario scenario = Scenario.read(file);
				assertTrue(!scenario.runs.isEmpty(), file.toString());
				for (final Scenario.Scene scene : scenario.scenes.values())
					assertTrue(scene.profile.equals("general") || scene.profile.equals("aurora")
							|| scene.profile.equals("weather"), file + ": " + scene.profile);
			}
		}
	}

	@Test
	public void aLeakCheckNeedsNoRunsAndHasDefaults() {
		final Scenario scenario = parse("{\"scenes\": {}, \"leakCheck\": {}}");
		assertTrue(scenario.runs.isEmpty());
		final Scenario.LeakCheckSpec spec = scenario.leakCheck;
		assertNotNull(spec);
		assertEquals(Arrays.asList(-1, 1), spec.dimensions);
		assertEquals(2, spec.cycles);
		assertEquals(10, spec.stay);
		assertTrue(spec.heapDump);
		assertThrows(IllegalArgumentException.class, () -> parse("{\"leakCheck\": {\"dimensions\": [0]}}"),
				"the overworld is where each trip starts and ends");
	}

	@Test
	public void readsTheLeakCheckScenario() throws Exception {
		assertNotNull(Scenario.read(Paths.get("scripts", "bench", "leak-check.json")).leakCheck);
		assertNull(Scenario.read(Paths.get("scripts", "bench", "sound.json")).leakCheck);
	}
}
