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

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.apache.commons.lang3.StringUtils;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.config.data.DsConfigLoader;
import org.orecruncher.dsurround.lib.resources.ConfigFiles;
import org.orecruncher.dsurround.lib.resources.GameConfigSources;
import org.orecruncher.dsurround.registry.config.packs.IMyResourcePack;
import org.orecruncher.dsurround.registry.config.packs.ResourcePacks;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;

import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;

/**
 * The configs the registries are built from, in the order they apply: the new layout's files (dsconfigs), then the old
 * layout's (each installed mod's {@code data/<modid>.json} in every pack, {@code configure.json}), the enabled
 * profiles and the player's external script files. Read once a load ({@link org.orecruncher.dsurround.registry.RegistryManager})
 * and shared by the registries, which only read them.
 * <p>
 * Each old layout file is read on its own, as UTF-8 lenient JSON, so a {@code //} comment is a comment: they were
 * once squeezed into one compressed stream, line breaks dropped, where such a comment swallowed the rest of the stream
 * and every registry failed on what was left.
 */
public final class ConfigData implements Iterable<ModConfiguration> {

	private final List<ModConfiguration> configs;

	private ConfigData(@Nonnull final List<ModConfiguration> configs) {
		this.configs = Collections.unmodifiableList(configs);
	}

	@Override
	@Nonnull
	public Iterator<ModConfiguration> iterator() {
		return this.configs.iterator();
	}

	public static ConfigData load() {
		final Consumer<String> problems = message -> ModBase.log().warn("[Configs] %s", message);
		final List<ModConfiguration> configs = new ArrayList<>(loadNewLayout(problems));

		try {
			// Each installed mod's file, then configure.json, from every pack (the mod's jar included)
			final List<IMyResourcePack> packs = ResourcePacks.findResourcePacks();
			for (final ModContainer mod : Loader.instance().getActiveModList()) {
				final ResourceLocation rl = new ResourceLocation(ModInfo.MOD_ID,
						"data/" + mod.getModId().toLowerCase(Locale.ROOT) + ".json");
				for (final IMyResourcePack p : packs)
					readFromPack(p, rl, configs, problems);
			}
			for (final IMyResourcePack p : packs)
				readFromPack(p, ResourcePacks.CONFIGURE_RESOURCE, configs, problems);
		} catch (final Throwable t) {
			ModBase.log().error("Unable to read the configs from the resource packs", t);
		}

		// The built in profiles that switch rule sets on
		try {
			configs.addAll(Profiles.getProfileConfigs());
		} catch (final Throwable t) {
			ModBase.log().error("Unable to read the profiles' configs", t);
		}

		// Files named in the config, from players and pack makers
		for (final String name : ModOptions.generalOptions.externalScriptFiles) {
			final File file = externalFile(ModBase.dataDirectory(), name);
			if (file == null)
				continue;
			ModBase.log().info("Loading external configuration script '%s'", name);
			try (final InputStream stream = new java.io.FileInputStream(file)) {
				add(configs, read(stream, name, problems));
			} catch (final Throwable t) {
				ModBase.log().error(String.format("Unable to load configuration script '%s'", name), t);
			}
		}

		return new ConfigData(configs);
	}

	/**
	 * The configs in the 26.x line's layout (dsconfigs), translated (DsConfigLoader)
	 */
	@Nonnull
	private static List<ModConfiguration> loadNewLayout(@Nonnull final Consumer<String> problems) {
		try {
			final ConfigFiles.Sources sources = ModBase.proxy().isRunningAsServer()
					? GameConfigSources.classPath(problems)
					: GameConfigSources.client(problems);
			final Path folder = ModBase.dataDirectory() == null ? null
					: ModBase.dataDirectory().toPath().resolve("configs");
			final List<ModConfiguration> configs = DsConfigLoader.load(sources, folder, problems);
			ModBase.log().info("[Configs] %d configs read from the dsconfigs files", configs.size());
			return configs;
		} catch (final Throwable t) {
			ModBase.log().error("Unable to read the dsconfigs files", t);
			return Collections.emptyList();
		}
	}

	private static void readFromPack(@Nonnull final IMyResourcePack p, @Nonnull final ResourceLocation rl,
			@Nonnull final List<ModConfiguration> configs, @Nonnull final Consumer<String> problems) {
		if (!p.resourceExists(rl))
			return;
		final String source = "[" + rl + "] from [" + p.getModName() + "]";
		try (final InputStream stream = p.getInputStream(rl)) {
			if (stream != null)
				add(configs, read(stream, source, problems));
		} catch (final Throwable t) {
			ModBase.log().error(source, t);
		}
	}

	private static void add(@Nonnull final List<ModConfiguration> configs, @Nullable final ModConfiguration config) {
		if (config != null)
			configs.add(config);
	}

	/**
	 * An old layout file: lenient JSON (comments allowed) in UTF-8. One that doesn't read is left out, described.
	 *
	 * @return the config, or null where the file is empty or doesn't read
	 */
	@Nullable
	static ModConfiguration read(@Nonnull final InputStream stream, @Nonnull final String source,
			@Nonnull final Consumer<String> problems) throws IOException {
		try (final Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
			// Gson reads a Reader leniently: comments, unquoted names, single quotes
			final ModConfiguration config = new Gson().fromJson(reader, ModConfiguration.class);
			if (config != null)
				config.source = source;
			return config;
		} catch (final JsonParseException e) {
			problems.accept(String.format("%s doesn't read as a config, left out: %s", source, e.getMessage()));
			return null;
		}
	}

	/**
	 * An external script file: a path in the config, taken from the mod's config folder if relative. Before, only its
	 * file name was kept, so a file in a folder of its own was looked for beside the config: that place is still
	 * looked at when the path itself has no file.
	 *
	 * @return the file, or null where there is none
	 */
	@Nullable
	static File externalFile(@Nullable final File dataDirectory, @Nonnull final String name) {
		final String trimmed = name.trim();
		if (trimmed.isEmpty())
			return null;
		final List<File> candidates = new ArrayList<>(2);
		try {
			final Path path = Paths.get(StringUtils.appendIfMissing(trimmed, ".json"));
			candidates.add(path.isAbsolute() || dataDirectory == null ? path.toFile()
					: dataDirectory.toPath().resolve(path).toFile());
			if (dataDirectory != null && path.getFileName() != null)
				candidates.add(new File(dataDirectory, path.getFileName().toString()));
		} catch (final InvalidPathException e) {
			ModBase.log().warn("External configuration script '%s' isn't a path: %s", name, e.getMessage());
			return null;
		}
		for (final File file : candidates)
			if (file.isFile())
				return file;
		return null;
	}
}
