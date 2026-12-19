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
package org.orecruncher.dsurround.gui.sound;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IllegalFormatException;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.config.SoundAction;

/**
 * Every text the individual sound screen shows is in en_us.lang, and reads through 1.12.2's I18n.format, which runs
 * each through String.format and shows "Format error" for one it can't (a lone % sign, as the 26.x line's text has).
 */
public class SoundScreenLangTests {

	private static final String[] FIXED_KEYS = { "dsurround.cfg.individual", "dsurround.text.soundconfig.vanilla",
			"dsurround.text.soundconfig.play", "dsurround.text.soundconfig.stop", "dsurround.text.soundconfig.play.help",
			"dsurround.text.soundconfig.volume.help", "dsurround.text.soundconfig.reset.help",
			"dsurround.text.soundconfig.search_hint", "dsurround.text.soundconfig.filter.search.tooltip",
			"dsurround.text.soundconfig.filter.clear", "dsurround.text.soundconfig.filter.clear.tooltip",
			"dsurround.text.soundconfig.filter.mod.all", "dsurround.text.soundconfig.filter.mod.tooltip",
			"dsurround.text.soundconfig.filter.category.all", "dsurround.text.soundconfig.filter.category.tooltip",
			"dsurround.text.soundconfig.filter.count", "dsurround.text.soundconfig.filter.count.all",
			"dsurround.text.soundconfig.picker.title", "dsurround.text.soundconfig.picker.choice" };

	private static Map<String, String> readLang() throws IOException {
		final Map<String, String> lang = new HashMap<>();
		try (InputStream stream = SoundScreenLangTests.class.getResourceAsStream("/assets/dsurround/lang/en_us.lang")) {
			assertNotNull(stream, "en_us.lang");
			final BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
			String line;
			while ((line = reader.readLine()) != null) {
				final int split = line.indexOf('=');
				if (!line.startsWith("#") && split > 0)
					lang.put(line.substring(0, split), line.substring(split + 1));
			}
		}
		return lang;
	}

	private static List<String> keys() {
		final List<String> keys = new ArrayList<>();
		for (final String key : FIXED_KEYS)
			keys.add(key);
		for (final SoundAction action : SoundAction.values()) {
			keys.add(action.translationKey());
			keys.add(action.translationKey() + ".help");
		}
		for (final SoundFilter.Show show : SoundFilter.Show.values()) {
			keys.add(show.translationKey());
			keys.add(show.translationKey() + ".tooltip");
		}
		return keys;
	}

	@Test
	void everyKeyIsThereAndFormats() throws IOException {
		final Map<String, String> lang = readLang();
		for (final String key : keys()) {
			final String text = lang.get(key);
			assertNotNull(text, key);
			assertTrue(!text.trim().isEmpty(), key);
			try {
				String.format(text, "a", "b");
			} catch (final IllegalFormatException e) {
				fail(key + ": " + e);
			}
		}
	}
}
