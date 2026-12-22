// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.IllegalFormatException;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Every line of en_us.lang reads through 1.12.2's I18n.format, which runs it through String.format and shows "Format
 * error" in front of one it can't: a lone % (the Record Ducking tooltip's "100% turns it off" read as "% t") is
 * written %%. Each line is formatted with null arguments, which every conversion takes, so only a broken one fails.
 */
public class LangFormatTests {

	private static final Object[] ARGUMENTS = new Object[9];

	private static boolean formats(final String text) {
		try {
			String.format(text, ARGUMENTS);
			return true;
		} catch (final IllegalFormatException e) {
			return false;
		}
	}

	@Test
	void everyLineFormats() throws IOException {
		final List<String> broken = new ArrayList<>();
		try (InputStream stream = LangFormatTests.class.getResourceAsStream("/assets/dsurround/lang/en_us.lang")) {
			assertNotNull(stream, "en_us.lang");
			final BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
			String line;
			while ((line = reader.readLine()) != null) {
				final int split = line.indexOf('=');
				if (!line.startsWith("#") && split > 0 && !formats(line.substring(split + 1)))
					broken.add(line.substring(0, split));
			}
		}
		assertTrue(broken.isEmpty(), "Lines String.format can't read (write % as %%): " + broken);
	}

	@Test
	void catchesALonePercent() {
		assertTrue(formats("100%% turns it off"));
		assertTrue(formats("%s of %d"));
		assertFalse(formats("100% turns it off"));
	}
}
