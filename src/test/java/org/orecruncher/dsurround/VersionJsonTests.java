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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.internal.bind.TypeAdapters;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import net.minecraftforge.fml.common.versioning.ComparableVersion;

/**
 * version.json is the update file Forge's version check downloads (mcmod.info's updateJSON, from master). One that
 * doesn't parse fails every check silently: a trailing comma after "3.6.3" on master did, from 2021 on, so no player
 * was told of an update. Forge reads it with {@code new Gson().fromJson(data, Map.class)} and compares the running
 * version with the promos (ForgeVersion's check).
 */
public class VersionJsonTests {

	private static final String MC = "1.12.2";

	private static String read() throws IOException {
		return new String(Files.readAllBytes(Paths.get("version.json")), StandardCharsets.UTF_8);
	}

	private static JsonObject strict() throws IOException {
		final JsonReader reader = new JsonReader(new StringReader(read()));
		reader.setLenient(false);
		final JsonElement element = TypeAdapters.JSON_ELEMENT.read(reader);
		assertEquals(JsonToken.END_DOCUMENT, reader.peek(), "something follows the JSON");
		return element.getAsJsonObject();
	}

	@Test
	public void itIsStrictJson() throws IOException {
		strict();
	}

	@Test
	public void forgeReadsIt() throws IOException {
		final Map<?, ?> json = new Gson().fromJson(read(), Map.class);
		final Map<?, ?> promos = (Map<?, ?>) json.get("promos");
		assertNotNull(promos, "no promos");
		assertNotNull(json.get("homepage"), "no homepage");
		assertNotNull(promos.get(MC + "-latest"), "no " + MC + "-latest");
	}

	@Test
	public void everyPromotedVersionIsListed() throws IOException {
		final JsonObject json = strict();
		for (final Map.Entry<String, JsonElement> promo : json.getAsJsonObject("promos").entrySet()) {
			final String mc = promo.getKey().substring(0, promo.getKey().lastIndexOf('-'));
			assertTrue(json.has(mc) && json.getAsJsonObject(mc).has(promo.getValue().getAsString()),
					promo.getKey() + " promotes " + promo.getValue() + ", which " + mc + " doesn't list");
		}
	}

	/**
	 * A release is listed, and latest isn't older than it: or players on it would be told to go back
	 */
	@Test
	public void theVersionBuiltIsListedAndNotNewerThanLatest() throws IOException {
		final JsonObject json = strict();
		assertTrue(json.getAsJsonObject(MC).has(ModInfo.VERSION),
				"version.json doesn't list " + ModInfo.VERSION + " under " + MC);
		final ComparableVersion latest = new ComparableVersion(
				json.getAsJsonObject("promos").get(MC + "-latest").getAsString());
		assertTrue(latest.compareTo(new ComparableVersion(ModInfo.VERSION)) >= 0,
				MC + "-latest is older than " + ModInfo.VERSION);
	}
}
