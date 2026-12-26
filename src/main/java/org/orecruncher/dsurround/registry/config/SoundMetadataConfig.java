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

package org.orecruncher.dsurround.registry.config;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import javax.annotation.Nonnull;

import com.google.common.collect.ImmutableList;
import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;
import com.google.gson.reflect.TypeToken;

public class SoundMetadataConfig {

	@SerializedName("category")
	public String category = "neutral";
	@SerializedName("title")
	public String title = null;
	// The 26.x line's title (its sounds.json and resource packs'), where there is no title of the old form
	@SerializedName("ds_title")
	public String dsTitle = null;
	// The category volume it is in (VolumeCategory: footsteps, biomes, animals, block_ambience), as the 26.x line's
	// sounds.json has it
	@SerializedName("ds_volume_category")
	public String volumeCategory = null;
	// The old form: the lines the tooltip showed, each recording's name, author and license, recordings apart by an
	// empty line. Still read from resource packs and configs (SoundCredit.fromLines)
	@SerializedName("credits")
	public List<String> credits = ImmutableList.of();
	// The 26.x line's form, an object a recording, which the mod's sounds.json has (scripts/convert-sound-credits.py)
	@SerializedName("ds_credits")
	public List<CreditEntry> dsCredits = ImmutableList.of();

	/**
	 * A recording's credit, as the 26.x line's sounds.json writes it. Its website and license may be left out.
	 */
	public static class CreditEntry {
		@SerializedName("name")
		public String name = null;
		@SerializedName("author")
		public String author = null;
		@SerializedName("website")
		public String website = null;
		@SerializedName("license")
		public String license = null;
	}


	private static final Type ALL = new TypeToken<Map<String, SoundMetadataConfig>>() {
	}.getType();

	/**
	 * A sounds.json's entries, read as UTF-8 (sounds.json is; it was read in the platform's charset, which mangled
	 * a credit such as "ZHRØ" on Windows)
	 */
	@Nonnull
	public static Map<String, SoundMetadataConfig> readAll(@Nonnull final InputStream stream) throws IOException {
		try (final Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
			final Map<String, SoundMetadataConfig> read = new Gson().fromJson(reader, ALL);
			return read == null ? Collections.emptyMap() : read;
		}
	}
}
