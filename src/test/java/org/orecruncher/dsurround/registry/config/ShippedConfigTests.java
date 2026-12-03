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
package org.orecruncher.dsurround.registry.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.StringReader;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.apache.commons.lang3.StringUtils;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.client.fx.BlockEffectType;
import org.orecruncher.dsurround.expression.ExpressionEngine;
import org.orecruncher.dsurround.registry.acoustics.EventType;
import org.orecruncher.dsurround.registry.biome.BiomeMatcher;
import org.orecruncher.dsurround.registry.biome.GroundFogDensity;
import org.orecruncher.dsurround.testing.ShippedConfigs;
import org.orecruncher.lib.scripting.Script;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.annotations.SerializedName;
import com.google.gson.internal.bind.TypeAdapters;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import net.minecraft.init.Bootstrap;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;

/**
 * The config files the mod ships ({@code dsurround/data/*.json}, the profiles), checked as the game reads them, with
 * no game running: each is strict JSON and reads the same after the loader's whitespace squeeze, names no setting the
 * config classes don't have (Gson drops those silently), its scripts compile, and the sounds, effects, sound types,
 * categories and footstep events it names exist. A mistake here showed only in a player's log, or not at all.
 */
public class ShippedConfigTests {

	static {
		// The biome rules' scripts know the vanilla biomes by name
		Bootstrap.register();
	}

	private static final String OURS = "dsurround:";
	// Sound categories DS adds (MixinSoundCategory), which no mixin adds here
	private static final Set<String> OUR_CATEGORIES = new HashSet<>(Arrays.asList("ds_footsteps", "ds_biome"));

	private static Path assets() {
		try {
			return Paths.get(ShippedConfigTests.class.getResource("/assets/dsurround/sounds.json").toURI()).getParent();
		} catch (final URISyntaxException e) {
			throw new IllegalStateException(e);
		}
	}

	/**
	 * Every config file shipped in the old layout: the profiles but for their index (the mods' files are in the new
	 * layout, {@link #newFiles})
	 */
	private static List<Path> configFiles() throws IOException {
		final List<Path> files = new ArrayList<>();
		try (Stream<Path> profiles = Files.list(assets().resolve("profiles"))) {
			profiles.filter(p -> p.toString().endsWith(".json") && !p.getFileName().toString().startsWith("_"))
					.sorted().forEach(files::add);
		}
		assertTrue(files.size() >= 3, "the files weren't found: " + files.size());
		return files;
	}

	/**
	 * Every config file shipped in the new layout: each namespace's dsconfigs/*.json (not its tags)
	 */
	private static List<Path> newFiles() throws IOException {
		final List<Path> files = new ArrayList<>();
		try (Stream<Path> namespaces = Files.list(ShippedConfigs.ASSETS)) {
			for (final Path ns : namespaces.sorted().collect(Collectors.toList())) {
				final Path folder = ns.resolve("dsconfigs");
				if (!Files.isDirectory(folder))
					continue;
				try (Stream<Path> list = Files.list(folder)) {
					list.filter(p -> p.toString().endsWith(".json")).sorted().forEach(files::add);
				}
			}
		}
		assertTrue(files.size() > 150, "the files weren't found: " + files.size());
		return files;
	}

	/**
	 * What each kind of new layout file is read as (DsConfigLoader)
	 */
	private static final Map<String, Type> KINDS = new LinkedHashMap<>();

	static {
		KINDS.put("biomes.json", new com.google.gson.reflect.TypeToken<List<org.orecruncher.dsurround.config.data.BiomeConfigRule>>() {
		}.getType());
		KINDS.put("blocks.json", new com.google.gson.reflect.TypeToken<List<org.orecruncher.dsurround.config.data.BlockConfigRule>>() {
		}.getType());
		KINDS.put("dimensions.json", new com.google.gson.reflect.TypeToken<List<DimensionConfig>>() {
		}.getType());
		KINDS.put("sound_factories.json", new com.google.gson.reflect.TypeToken<List<org.orecruncher.dsurround.config.data.SoundFactoryConfig>>() {
		}.getType());
		KINDS.put("sound_mappings.json", new com.google.gson.reflect.TypeToken<List<org.orecruncher.dsurround.config.data.SoundMappingConfigRule>>() {
		}.getType());
		KINDS.put("footsteps.json", ModConfiguration.class);
		KINDS.put("items.json", new com.google.gson.reflect.TypeToken<Map<String, List<String>>>() {
		}.getType());
		KINDS.put("entities.json", new com.google.gson.reflect.TypeToken<Map<String, EntityConfig>>() {
		}.getType());
		KINDS.put("biome_aliases.json", new com.google.gson.reflect.TypeToken<Map<String, String>>() {
		}.getType());
		KINDS.put("sound_metadata.json", new com.google.gson.reflect.TypeToken<Map<String, SoundMetadataConfig>>() {
		}.getType());
	}

	private static JsonElement lenient(final String text) throws IOException {
		final JsonReader reader = new JsonReader(new StringReader(text));
		reader.setLenient(true);
		return TypeAdapters.JSON_ELEMENT.read(reader);
	}

	private static String read(final Path file) throws IOException {
		return new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
	}

	private static String name(final Path file) {
		return file.getParent().getFileName() + "/" + file.getFileName();
	}

	private static JsonElement strict(final String text) throws IOException {
		final JsonReader reader = new JsonReader(new StringReader(text));
		reader.setLenient(false);
		final JsonElement element = TypeAdapters.JSON_ELEMENT.read(reader);
		assertEquals(JsonToken.END_DOCUMENT, reader.peek(), "something follows the JSON");
		return element;
	}

	/**
	 * The files that read as configs; {@link #everyFileReadsAsAConfig} reports those that don't
	 */
	static Map<String, ModConfiguration> configs() throws IOException {
		final Map<String, ModConfiguration> configs = new LinkedHashMap<>();
		// The new layout's, as the game reads them, named by what they came from
		for (final ModConfiguration c : ShippedConfigs.all().load(problem -> {
		}))
			configs.put(c.source + " #" + configs.size(), c);
		for (final Path file : configFiles()) {
			try {
				configs.put(name(file), new Gson().fromJson(read(file), ModConfiguration.class));
			} catch (final RuntimeException notAConfig) {
				// Reported by everyFileReadsAsAConfig
			}
		}
		return configs;
	}

	/**
	 * A file that doesn't read as a {@link ModConfiguration} is left out whole as the game loads (ConfigData's
	 * "Json validation failed")
	 */
	@Test
	public void everyFileReadsAsAConfig() throws IOException {
		final List<String> problems = new ArrayList<>();
		// The new layout's: each entry of each file read, with nothing left out
		ShippedConfigs.all().load(problems::add);
		for (final Path file : configFiles()) {
			try {
				new Gson().fromJson(read(file), ModConfiguration.class);
			} catch (final RuntimeException t) {
				problems.add(name(file) + ": " + t.getMessage());
			}
		}
		assertNone(problems, "files the game leaves out whole, as they don't read as a config");
	}

	private static List<SoundConfig> soundsOf(final ModConfiguration c) {
		final List<SoundConfig> sounds = new ArrayList<>();
		c.biomes.forEach(b -> sounds.addAll(b.sounds));
		c.blocks.forEach(b -> sounds.addAll(b.sounds));
		return sounds;
	}

	private static void assertNone(final List<String> problems, final String what) {
		assertTrue(problems.isEmpty(), problems.size() + " " + what + ":\n" + String.join("\n", problems));
	}

	@Test
	public void theFilesAreFound() throws IOException {
		assertTrue(configs().values().stream().anyMatch(c -> "biomes.json".equals(c.source) && c.biomes.size() > 50));
	}

	@Test
	public void everyFileIsStrictJson() throws IOException {
		final List<String> problems = new ArrayList<>();
		for (final Path file : configFiles()) {
			try {
				if (!strict(read(file)).isJsonObject())
					problems.add(name(file) + ": not an object");
			} catch (final Throwable t) {
				problems.add(name(file) + ": " + t.getMessage());
			}
		}
		assertNone(problems, "files that aren't strict JSON (Gson reads them leniently, guessing at what was meant)");
	}

	/**
	 * ConfigData trims each line and runs them together: a // comment would swallow the rest of its file
	 */
	@Test
	public void everyFileReadsTheSameAfterTheLoadersSqueeze() throws IOException {
		final Gson gson = new Gson();
		final List<String> problems = new ArrayList<>();
		for (final Path file : configFiles()) {
			final String text = read(file);
			final String squeezed = squeeze(text);
			try {
				final String direct = gson.toJson(gson.fromJson(text, ModConfiguration.class));
				final String loaded = gson.toJson(gson.fromJson(squeezed, ModConfiguration.class));
				if (!direct.equals(loaded))
					problems.add(name(file));
			} catch (final Throwable t) {
				problems.add(name(file) + ": " + t.getMessage());
			}
		}
		assertNone(problems, "files that read differently once the loader has squeezed them");
	}

	/**
	 * As ConfigData.copy: each line trimmed, the empty ones dropped, the rest run together
	 */
	private static String squeeze(final String text) {
		return Stream.of(text.split("\r?\n")).map(String::trim).filter(s -> !s.isEmpty())
				.collect(Collectors.joining());
	}

	@Test
	public void noFileNamesASettingThatIsntThere() throws IOException {
		final List<String> problems = new ArrayList<>();
		for (final Path file : configFiles())
			checkKeys(strict(read(file)), ModConfiguration.class, name(file), problems);
		for (final Path file : newFiles()) {
			final Type kind = KINDS.get(file.getFileName().toString());
			if (file.getFileName().toString().equals("scripts.json"))
				continue;
			if (kind == null)
				problems.add(name(file) + ": not a kind of config file (" + String.join(", ", KINDS.keySet()) + ", scripts.json)");
			else
				checkKeys(lenient(read(file)), kind, name(file), problems);
		}
		assertNone(problems, "names no config class has, which Gson drops without a word");
	}

	/**
	 * Walks the JSON beside the class it is read into, reporting a key the class has no field for. Keys starting
	 * with _ are comments.
	 */
	private static void checkKeys(final JsonElement element, final Type type, final String path,
			final List<String> problems) {
		if (element == null || element.isJsonNull())
			return;
		if (type instanceof ParameterizedType) {
			final ParameterizedType p = (ParameterizedType) type;
			final Class<?> raw = (Class<?>) p.getRawType();
			if (Map.class.isAssignableFrom(raw) && element.isJsonObject()) {
				for (final Map.Entry<String, JsonElement> e : element.getAsJsonObject().entrySet())
					checkKeys(e.getValue(), p.getActualTypeArguments()[1], path + "." + e.getKey(), problems);
			} else if (List.class.isAssignableFrom(raw) && element.isJsonArray()) {
				final JsonArray array = element.getAsJsonArray();
				for (int i = 0; i < array.size(); i++)
					checkKeys(array.get(i), p.getActualTypeArguments()[0], path + "[" + i + "]", problems);
			}
			return;
		}
		if (!(type instanceof Class) || !element.isJsonObject())
			return;
		final Class<?> clazz = (Class<?>) type;
		if (!clazz.getName().startsWith("org.orecruncher"))
			return;
		final Map<String, Field> fields = new LinkedHashMap<>();
		for (final Field f : clazz.getFields()) {
			if (Modifier.isStatic(f.getModifiers()) || Modifier.isTransient(f.getModifiers()))
				continue;
			final SerializedName sn = f.getAnnotation(SerializedName.class);
			fields.put(sn != null ? sn.value() : f.getName(), f);
			if (sn != null)
				for (final String alternate : sn.alternate())
					fields.put(alternate, f);
		}
		for (final Map.Entry<String, JsonElement> e : element.getAsJsonObject().entrySet()) {
			final Field f = fields.get(e.getKey());
			if (f != null)
				checkKeys(e.getValue(), f.getGenericType(), path + "." + e.getKey(), problems);
			else if (!e.getKey().startsWith("_"))
				problems.add(path + ": \"" + e.getKey() + "\"");
		}
	}

	@Test
	public void everyBiomeRuleCompiles() throws IOException {
		final List<String> problems = new ArrayList<>();
		for (final Map.Entry<String, ModConfiguration> cfg : configs().entrySet()) {
			for (final BiomeConfig biome : cfg.getValue().biomes) {
				try {
					BiomeMatcher.getMatcher(biome);
				} catch (final Throwable t) {
					problems.add(cfg.getKey() + ": [" + biome.conditions + "]: " + t.getMessage());
				}
			}
		}
		assertNone(problems, "biome rules whose conditions don't compile (the rule is skipped)");
	}

	@Test
	public void everySoundAndEffectConditionCompiles() throws IOException {
		final List<String> problems = new ArrayList<>();
		for (final Map.Entry<String, ModConfiguration> cfg : configs().entrySet()) {
			final ModConfiguration c = cfg.getValue();
			for (final BiomeConfig biome : c.biomes)
				for (final SoundConfig sound : biome.sounds)
					compiles(sound.conditions, cfg.getKey() + ": sound " + sound.sound, problems);
			for (final BlockConfig block : c.blocks) {
				for (final SoundConfig sound : block.sounds)
					compiles(sound.conditions, cfg.getKey() + ": sound " + sound.sound + " of " + block.blocks,
							problems);
				for (final EffectConfig effect : block.effects)
					compiles(effect.conditions, cfg.getKey() + ": " + effect.effect + " of " + block.blocks, problems);
			}
		}
		assertNone(problems, "conditions that don't compile (the sound or effect never plays)");
	}

	private static void compiles(final String conditions, final String where, final List<String> problems) {
		if (StringUtils.isBlank(conditions))
			return;
		final Script script = ExpressionEngine.instance().compile(conditions);
		ExpressionEngine.instance().compileProblem(script)
				.ifPresent(problem -> problems.add(where + ": [" + conditions + "]: " + problem));
	}

	@Test
	public void namesForEffectsSoundTypesCategoriesAndEventsAreKnown() throws IOException {
		final List<String> problems = new ArrayList<>();
		for (final Map.Entry<String, ModConfiguration> cfg : configs().entrySet()) {
			final ModConfiguration c = cfg.getValue();
			for (final SoundConfig sound : soundsOf(c)) {
				if (sound.soundType != null && Stream.of(SoundType.values())
						.noneMatch(t -> t.name().equals(sound.soundType.toUpperCase(Locale.ROOT))))
					problems.add(cfg.getKey() + ": sound " + sound.sound + ": sound type \"" + sound.soundType + "\"");
				if (sound.soundCategory != null && SoundCategory.getByName(sound.soundCategory) == null
						&& !OUR_CATEGORIES.contains(sound.soundCategory))
					problems.add(
							cfg.getKey() + ": sound " + sound.sound + ": category \"" + sound.soundCategory + "\"");
			}
			for (final BlockConfig block : c.blocks)
				for (final EffectConfig effect : block.effects)
					if (StringUtils.isNotEmpty(effect.effect)
							&& BlockEffectType.get(effect.effect) == BlockEffectType.UNKNOWN)
						problems.add(cfg.getKey() + ": effect \"" + effect.effect + "\" of " + block.blocks);
			for (final Map.Entry<String, JsonElement> acoustic : c.acoustics.entrySet()) {
				if (!acoustic.getValue().isJsonObject()) {
					problems.add(cfg.getKey() + ": acoustic " + acoustic.getKey() + " isn't an object");
					continue;
				}
				for (final Map.Entry<String, JsonElement> event : acoustic.getValue().getAsJsonObject().entrySet())
					if (Stream.of(EventType.values()).noneMatch(t -> t.jsonName().equals(event.getKey())))
						problems.add(cfg.getKey() + ": acoustic " + acoustic.getKey() + ": event \"" + event.getKey()
								+ "\"");
			}
		}
		assertNone(problems, "names nothing knows (each is dropped, or falls back to a default)");
	}

	private static Set<String> ourSounds() throws IOException {
		final Set<String> names = new HashSet<>();
		for (final Map.Entry<String, JsonElement> e : strict(read(assets().resolve("sounds.json"))).getAsJsonObject()
				.entrySet())
			names.add(e.getKey());
		return names;
	}

	@Test
	public void everySoundOfOursNamedIsDefined() throws IOException {
		final Set<String> defined = ourSounds();
		final List<String> problems = new ArrayList<>();
		for (final Map.Entry<String, ModConfiguration> cfg : configs().entrySet()) {
			final ModConfiguration c = cfg.getValue();
			for (final SoundConfig sound : soundsOf(c))
				if (sound.sound != null && sound.sound.startsWith(OURS)
						&& !defined.contains(sound.sound.substring(OURS.length())))
					problems.add(cfg.getKey() + ": sound \"" + sound.sound + "\"");
			for (final SoundMappingConfig mapping : c.soundMappings)
				if (mapping.sound != null && mapping.sound.startsWith(OURS)
						&& !defined.contains(mapping.sound.substring(OURS.length())))
					problems.add(cfg.getKey() + ": sound mapping for " + mapping.soundEvent + ": sound \""
							+ mapping.sound + "\"");
			for (final Map.Entry<String, JsonElement> acoustic : c.acoustics.entrySet()) {
				if (!acoustic.getValue().isJsonObject())
					continue;
				final List<String> names = new ArrayList<>();
				for (final Map.Entry<String, JsonElement> event : acoustic.getValue().getAsJsonObject().entrySet())
					acousticSounds(event.getValue(), names);
				for (final String n : names) {
					// As AcousticRegistry.setupSoundName: @ is none or the game's, a name without a namespace ours
					if (n.startsWith("@") || (n.contains(":") && !n.startsWith(OURS)))
						continue;
					final String path = n.startsWith(OURS) ? n.substring(OURS.length()) : n;
					if (!defined.contains(path))
						problems.add(cfg.getKey() + ": acoustic " + acoustic.getKey() + ": sound \"" + n + "\"");
				}
			}
		}
		assertNone(problems, "sounds of ours named that sounds.json doesn't define (they play nothing)");
	}

	/**
	 * A sound mapping's problems: no event or sound named, or a vanilla event 1.12.2 doesn't have (26.x's names differ:
	 * its thunder is entity.lightning_bolt.thunder). Mods' events can't be checked here.
	 */
	private static void checkMapping(final SoundMappingConfig mapping, final String where,
			final List<String> problems) {
		if (StringUtils.isBlank(mapping.soundEvent)) {
			problems.add(where + ": a sound mapping names no soundEvent");
			return;
		}
		if (StringUtils.isBlank(mapping.sound))
			problems.add(where + ": sound mapping for " + mapping.soundEvent + " names no sound");
		final ResourceLocation event = new ResourceLocation(mapping.soundEvent);
		if ("minecraft".equals(event.getResourceDomain()) && !SoundEvent.REGISTRY.containsKey(event))
			problems.add(where + ": sound mapping for \"" + mapping.soundEvent + "\", which isn't a vanilla sound");
	}

	@Test
	public void everySoundMappingNamesAKnownEvent() throws IOException {
		final List<String> problems = new ArrayList<>();
		int count = 0;
		for (final Map.Entry<String, ModConfiguration> cfg : configs().entrySet())
			for (final SoundMappingConfig mapping : cfg.getValue().soundMappings) {
				checkMapping(mapping, cfg.getKey(), problems);
				count++;
			}
		assertTrue(count > 0, "no sound mappings were found");
		assertNone(problems, "sound mappings that map nothing");
	}

	/**
	 * The sound names in an acoustic, read as AcousticRegistry.solveAcoustic does
	 */
	private static void acousticSounds(final JsonElement acoustic, final List<String> names) {
		if (acoustic.isJsonPrimitive() && acoustic.getAsJsonPrimitive().isString()) {
			names.add(acoustic.getAsString());
		} else if (acoustic.isJsonObject()) {
			final JsonObject o = acoustic.getAsJsonObject();
			final String type = o.has("type") ? o.get("type").getAsString() : "basic";
			if (type.equals("simultaneous") || type.equals("probability")) {
				for (final JsonElement e : o.getAsJsonArray("array"))
					if (!(e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber()))
						acousticSounds(e, names);
			} else if (o.has("name")) {
				names.add(o.get("name").getAsString());
			}
		}
	}

	// The checks catch what they are for, so a pass means the files are right, not that a check looks at nothing

	@Test
	public void aMisspelledSettingIsCaught() throws IOException {
		final List<String> problems = new ArrayList<>();
		checkKeys(strict("{\"biomes\": [{\"conditions\": \"TRUE\", \"dust\": false, \"_comment\": \"ok\","
				+ " \"sounds\": [{\"sound\": \"dsurround:wind\", \"conditons\": \"TRUE\"}]}], \"blockz\": []}"),
				ModConfiguration.class, "test", problems);
		assertEquals(Arrays.asList("test.biomes[0].sounds[0]: \"conditons\"", "test: \"blockz\""), problems);
	}

	@Test
	public void aWrongSoundMappingIsCaught() {
		final List<String> problems = new ArrayList<>();
		final SoundMappingConfig right = new SoundMappingConfig();
		right.soundEvent = "minecraft:entity.lightning.thunder";
		right.sound = "dsurround:thunder";
		checkMapping(right, "test", problems);
		assertTrue(problems.isEmpty(), problems.toString());
		final SoundMappingConfig wrong = new SoundMappingConfig();
		wrong.soundEvent = "minecraft:entity.lightning_bolt.thunder";
		wrong.sound = "dsurround:thunder";
		checkMapping(wrong, "test", problems);
		assertEquals(1, problems.size(), problems.toString());
	}

	@Test
	public void aCommentLineIsCaughtByTheSqueeze() {
		final Gson gson = new Gson();
		final String text = "{\n  // the biomes\n  \"biomeAlias\": {\"a\": \"b\"}\n}";
		final String direct = gson.toJson(gson.fromJson(text, ModConfiguration.class));
		boolean caught;
		try {
			caught = !direct.equals(gson.toJson(gson.fromJson(squeeze(text), ModConfiguration.class)));
		} catch (final RuntimeException swallowedTheRest) {
			caught = true;
		}
		assertTrue(caught, "a comment line went unnoticed");
	}

	@Test
	public void everyGroundFogIsKnown() throws IOException {
		final List<String> problems = new ArrayList<>();
		for (final Map.Entry<String, ModConfiguration> cfg : configs().entrySet())
			for (final BiomeConfig biome : cfg.getValue().biomes)
				groundFog(biome, cfg.getKey(), problems);
		assertNone(problems, "ground fog densities that aren't none, light, normal, medium or heavy (the rule's is ignored)");
	}

	@Test
	public void anUnknownGroundFogIsCaught() {
		final BiomeConfig biome = new BiomeConfig();
		biome.groundFog = "thick";
		final List<String> problems = new ArrayList<>();
		groundFog(biome, "test", problems);
		biome.groundFog = "Heavy";
		groundFog(biome, "test", problems);
		assertEquals(1, problems.size(), problems.toString());
	}

	private static void groundFog(final BiomeConfig biome, final String where, final List<String> problems) {
		if (biome.groundFog != null && GroundFogDensity.of(biome.groundFog) == null)
			problems.add(where + ": [" + biome.conditions + "]: groundFog \"" + biome.groundFog + "\"");
	}

	@Test
	public void brokenScriptsAreCaught() {
		final BiomeConfig biome = new BiomeConfig();
		biome.conditions = "biome.isFORREST";
		boolean thrown = false;
		try {
			BiomeMatcher.getMatcher(biome);
		} catch (final Throwable expected) {
			thrown = true;
		}
		assertTrue(thrown, "a biome rule naming an unknown type compiled");
		final List<String> problems = new ArrayList<>();
		compiles("weather.isRainy && player.isInside", "test", problems);
		compiles("weather.isRaining && player.isInside", "test", problems);
		assertEquals(1, problems.size(), problems.toString());
	}

	@Test
	public void everySoundFileOfOursIsThere() throws IOException {
		final JsonObject sounds = strict(read(assets().resolve("sounds.json"))).getAsJsonObject();
		final List<String> problems = new ArrayList<>();
		for (final Map.Entry<String, JsonElement> event : sounds.entrySet()) {
			for (final JsonElement s : event.getValue().getAsJsonObject().getAsJsonArray("sounds")) {
				final String file;
				if (s.isJsonObject()) {
					final JsonObject o = s.getAsJsonObject();
					if (o.has("type") && "event".equals(o.get("type").getAsString()))
						continue;
					file = o.get("name").getAsString();
				} else {
					file = s.getAsString();
				}
				if (!file.startsWith(OURS))
					continue;
				if (!Files.exists(assets().resolve("sounds/" + file.substring(OURS.length()) + ".ogg")))
					problems.add(event.getKey() + ": " + file);
			}
		}
		assertNone(problems, "sounds whose file isn't in the jar");
	}
}
