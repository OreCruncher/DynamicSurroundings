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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.registry.config.SoundMetadataConfig;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * A sound's credits as the individual sound settings' tooltip shows them: the 26.x line's objects, or the old lines
 * still read from resource packs; and the mod's own sounds.json in the new form.
 */
public class SoundCreditTests {

	private static final String SOUNDS_JSON = "/assets/dsurround/sounds.json";

	private static SoundMetadataConfig config(final String json) {
		return new Gson().fromJson(json, SoundMetadataConfig.class);
	}

	@Test
	void oldLinesAreReadARecordingAtATime() {
		final List<SoundCredit> credits = SoundCredit.fromLines(Arrays.asList("§aThunder 1", "Yoyodaman234",
				"Creative Commons 0", "", "§aDonner1.wav", "swuing", "Creative Commons Attribution 4.0"));

		assertEquals(2, credits.size());
		assertEquals("Thunder 1", credits.get(0).getName());
		assertEquals("Yoyodaman234", credits.get(0).getAuthor());
		assertEquals("Creative Commons 0", credits.get(0).getLicense());
		assertNull(credits.get(0).getWebsite());
		assertEquals("Donner1.wav", credits.get(1).getName());
		assertEquals("Creative Commons Attribution 4.0", credits.get(1).getLicense());
	}

	@Test
	void oldLinesMayLeaveOutTheLicenseOrAuthor() {
		final List<SoundCredit> credits = SoundCredit.fromLines(Arrays.asList("§aFoley", "Samulis", "", "Alone"));

		assertEquals(2, credits.size());
		assertEquals("Samulis", credits.get(0).getAuthor());
		assertNull(credits.get(0).getLicense());
		assertEquals("Alone", credits.get(1).getName());
		assertEquals("", credits.get(1).getAuthor());
	}

	@Test
	void extraEmptyLinesAndColorsAreIgnored() {
		final List<SoundCredit> credits = SoundCredit.fromLines(Arrays.asList("", "§a§lName ", "  ", "",
				"§eOther", "§fWho", "§oLicense", "", ""));

		assertEquals(2, credits.size());
		assertEquals("Name", credits.get(0).getName());
		assertEquals("Other", credits.get(1).getName());
		assertEquals("Who", credits.get(1).getAuthor());
		assertEquals("License", credits.get(1).getLicense());
		assertTrue(SoundCredit.fromLines(Collections.emptyList()).isEmpty());
	}

	@Test
	void theNewFormIsReadAsWritten() {
		final List<SoundCredit> credits = SoundCredit.of(config("{\"ds_credits\": [{\"name\": \"Thunder 1\", "
				+ "\"author\": \"Yoyodaman234\", \"website\": \"https://freesound.org/people/Yoyodaman234/\", "
				+ "\"license\": \"Creative Commons 0\"}, {\"name\": \"Foley\", \"author\": \"Samulis\"}]}"));

		assertEquals(2, credits.size());
		assertEquals("https://freesound.org/people/Yoyodaman234/", credits.get(0).getWebsite());
		assertEquals("Creative Commons 0", credits.get(0).getLicense());
		assertNull(credits.get(1).getWebsite());
		assertNull(credits.get(1).getLicense());
	}

	@Test
	void theNewFormWinsOverTheOld() {
		final List<SoundCredit> credits = SoundCredit.of(config("{\"credits\": [\"§aOld\", \"Someone\"], "
				+ "\"ds_credits\": [{\"name\": \"New\", \"author\": \"Someone else\"}]}"));

		assertEquals(1, credits.size());
		assertEquals("New", credits.get(0).getName());
	}

	@Test
	void theOldFormIsReadWhereThereIsNoNew() {
		final List<SoundCredit> credits = SoundCredit.of(config("{\"credits\": [\"§aOld\", \"Someone\", \"CC0\"]}"));

		assertEquals(1, credits.size());
		assertEquals("Old", credits.get(0).getName());
		assertEquals("CC0", credits.get(0).getLicense());
	}

	@Test
	void aCreditWithoutANameIsLeftOutAndBlanksAreNone() {
		final List<SoundCredit> credits = SoundCredit.of(config("{\"ds_credits\": [{\"author\": \"Nobody\"}, "
				+ "{\"name\": \" Kept \", \"website\": \"  \", \"license\": \"\"}]}"));

		assertEquals(1, credits.size());
		assertEquals("Kept", credits.get(0).getName());
		assertEquals("", credits.get(0).getAuthor());
		assertNull(credits.get(0).getWebsite());
		assertNull(credits.get(0).getLicense());
	}

	// scripts/convert-sound-credits.py converted them all; a sound added since should be written in the new form
	@Test
	void theModsSoundsAreCreditedInTheNewForm() throws Exception {
		final Set<String> known = new HashSet<>(Arrays.asList("name", "author", "website", "license"));
		final JsonObject sounds;
		try (InputStream stream = SoundCreditTests.class.getResourceAsStream(SOUNDS_JSON)) {
			assertNotNull(stream, SOUNDS_JSON);
			sounds = new JsonParser().parse(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
		}

		int credited = 0;
		for (final Map.Entry<String, JsonElement> sound : sounds.entrySet()) {
			final JsonObject entry = sound.getValue().getAsJsonObject();
			assertFalse(entry.has("credits"), sound.getKey() + " has old credits");
			if (!entry.has("ds_credits"))
				continue;
			credited++;
			for (final JsonElement credit : entry.getAsJsonArray("ds_credits")) {
				final JsonObject c = credit.getAsJsonObject();
				for (final Map.Entry<String, JsonElement> field : c.entrySet())
					assertTrue(known.contains(field.getKey()), sound.getKey() + ": unknown key " + field.getKey());
				assertTrue(c.has("name") && !c.get("name").getAsString().trim().isEmpty(), sound.getKey() + ": no name");
				assertTrue(c.has("author") && !c.get("author").getAsString().trim().isEmpty(), sound.getKey() + ": no author");
				assertFalse(c.get("name").getAsString().contains("§"), sound.getKey() + ": a chat color in the name");
			}
		}
		assertTrue(credited > 0);

		// As the game reads them (SoundMetadataConfig.readAll, from SoundRegistry)
		try (InputStream stream = SoundCreditTests.class.getResourceAsStream(SOUNDS_JSON)) {
			final Map<String, SoundMetadataConfig> read = SoundMetadataConfig.readAll(stream);
			final List<SoundCredit> thunder = SoundCredit.of(read.get("thunder"));
			assertFalse(thunder.isEmpty());
			assertEquals("Thunder 1", thunder.get(0).getName());
			assertNotNull(thunder.get(0).getWebsite());
			// UTF-8, as sounds.json is: the platform's charset on Windows made this "ZHRÃ˜"
			assertTrue(SoundCredit.of(read.get("forest.silent")).stream().anyMatch(c -> "ZHRØ".equals(c.getAuthor())));
		}
	}
}
