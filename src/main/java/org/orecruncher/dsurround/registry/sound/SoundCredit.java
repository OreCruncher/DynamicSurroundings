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

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.apache.commons.lang3.StringUtils;
import org.orecruncher.dsurround.registry.config.SoundMetadataConfig;

/**
 * A recording's credit: its name, author, website and license, as the 26.x line's sound metadata has them (its
 * CreditEntry), for the individual sound settings' tooltip. Read from a sounds.json's {@code ds_credits}, or from
 * the old {@code credits} lines.
 */
public final class SoundCredit {

	// The chat colors the old lines were written with ("§aThunder 1")
	private static final Pattern FORMATTING = Pattern.compile("§.");

	private final String name;
	private final String author;
	@Nullable
	private final String website;
	@Nullable
	private final String license;

	public SoundCredit(@Nonnull final String name, @Nonnull final String author, @Nullable final String website,
			@Nullable final String license) {
		this.name = name;
		this.author = author;
		this.website = StringUtils.isBlank(website) ? null : website;
		this.license = StringUtils.isBlank(license) ? null : license;
	}

	@Nonnull
	public String getName() {
		return this.name;
	}

	/**
	 * Who made it; empty where the credit doesn't say
	 */
	@Nonnull
	public String getAuthor() {
		return this.author;
	}

	@Nullable
	public String getWebsite() {
		return this.website;
	}

	@Nullable
	public String getLicense() {
		return this.license;
	}

	/**
	 * The credits of a sound's metadata: its {@code ds_credits}, or, where it has none, its old lines
	 */
	@Nonnull
	public static List<SoundCredit> of(@Nonnull final SoundMetadataConfig cfg) {
		final List<SoundCredit> result = new ArrayList<>();
		if (cfg.dsCredits != null && !cfg.dsCredits.isEmpty()) {
			for (final SoundMetadataConfig.CreditEntry entry : cfg.dsCredits)
				if (entry != null && !StringUtils.isBlank(entry.name))
					result.add(new SoundCredit(entry.name.trim(), StringUtils.trimToEmpty(entry.author), entry.website,
							entry.license));
			return result;
		}
		return cfg.credits == null ? result : fromLines(cfg.credits);
	}

	/**
	 * The old form's credits: each recording's name (in a chat color), author and license on lines of their own,
	 * recordings apart by an empty line. A recording may leave out its license, or its author too; lines past the
	 * license are left out.
	 */
	@Nonnull
	public static List<SoundCredit> fromLines(@Nonnull final List<String> lines) {
		final List<SoundCredit> result = new ArrayList<>();
		final List<String> group = new ArrayList<>();
		for (final String line : lines) {
			final String text = line == null ? "" : plain(line);
			if (text.isEmpty()) {
				addGroup(group, result);
				group.clear();
			} else {
				group.add(text);
			}
		}
		addGroup(group, result);
		return result;
	}

	private static void addGroup(@Nonnull final List<String> group, @Nonnull final List<SoundCredit> result) {
		if (group.isEmpty())
			return;
		final String author = group.size() > 1 ? group.get(1) : "";
		final String license = group.size() > 2 ? group.get(2) : null;
		result.add(new SoundCredit(group.get(0), author, null, license));
	}

	@Nonnull
	private static String plain(@Nonnull final String text) {
		return FORMATTING.matcher(text).replaceAll("").trim();
	}

	@Override
	public String toString() {
		return this.name + " by " + this.author + (this.license == null ? "" : " (" + this.license + ")");
	}
}
