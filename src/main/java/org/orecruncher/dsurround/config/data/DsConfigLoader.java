// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.config.data;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import org.orecruncher.dsurround.lib.resources.ConfigFile;
import org.orecruncher.dsurround.lib.resources.ConfigFiles;
import org.orecruncher.dsurround.registry.config.BiomeConfig;
import org.orecruncher.dsurround.registry.config.BlockConfig;
import org.orecruncher.dsurround.registry.config.DimensionConfig;
import org.orecruncher.dsurround.registry.config.EffectConfig;
import org.orecruncher.dsurround.registry.config.EntityConfig;
import org.orecruncher.dsurround.registry.config.ModConfiguration;
import org.orecruncher.dsurround.registry.config.SoundConfig;
import org.orecruncher.dsurround.registry.config.SoundMappingConfig;
import org.orecruncher.dsurround.registry.config.SoundMetadataConfig;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.lang.reflect.Type;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Reads the config files in the 26.x line's layout (dsconfigs: {@link ConfigFiles}) into the configs the registries
 * read ({@link ModConfiguration}), ahead of any in the old layout (data/(modid).json, the profiles, external files),
 * which are still read as before:
 * <ul>
 * <li>{@code sound_factories.json}: the factories the acoustics name, a later one of a location replacing an earlier</li>
 * <li>{@code biomes.json}: biome rules, all files' together, in order of their {@code priority} (a higher one later)
 * and then of the files</li>
 * <li>{@code blocks.json}, {@code dimensions.json} ({@code dimId} a number or a name), {@code sound_mappings.json}</li>
 * <li>1.12.2's own: {@code footsteps.json} (footsteps, primitiveAcoustics, forgeMappings, footprints, acoustics,
 * variators, as the old sections), {@code items.json}, {@code entities.json}, {@code biome_aliases.json},
 * {@code sound_metadata.json} (each the old section's object)</li>
 * </ul>
 * An acoustic takes its sound, volume, pitch, category, repeat, title and the rest from its factory, and its
 * conditions, weight and type from itself; a factory not defined is the sound event of that id, as in the 26.x line.
 */
public final class DsConfigLoader {

    private static final Gson GSON = new Gson();

    private DsConfigLoader() {
    }

    /**
     * The configs in the new layout, in the order the registries take them
     */
    @Nonnull
    public static List<ModConfiguration> load(@Nonnull ConfigFiles.Sources sources, @Nullable Path configFolder,
                                              @Nonnull Consumer<String> problems) {
        List<ModConfiguration> configs = new ArrayList<>();

        Map<String, SoundFactoryConfig> factories = new HashMap<>();
        for (ConfigFile file : ConfigFiles.find("sound_factories.json", sources, configFolder, problems))
            for (SoundFactoryConfig factory : ConfigReader.list(file, SoundFactoryConfig.class, problems)) {
                if (factory.location() == null) {
                    problems.accept(file + ": a sound factory with no location or sound event, left out");
                    continue;
                }
                try {
                    factory.pitchMin();
                    factory.pitchMax();
                } catch (RuntimeException e) {
                    problems.accept(file + ": the pitch of sound factory " + factory.location() + " isn't a number or a range, left out: " + e.getMessage());
                    factory.pitch = null;
                }
                factories.put(id(factory.location()), factory);
            }
        // Kept for what plays a factory as it goes (the world actors), as well as folded into the acoustics
        if (!factories.isEmpty()) {
            ModConfiguration c = config("sound_factories.json");
            c.soundFactories = factories;
            configs.add(c);
        }

        // Biome rules, every file's, by priority and then in order
        List<BiomeConfigRule> rules = new ArrayList<>();
        for (ConfigFile file : ConfigFiles.find("biomes.json", sources, configFolder, problems))
            rules.addAll(ConfigReader.list(file, BiomeConfigRule.class, problems));
        if (!rules.isEmpty()) {
            rules.sort(Comparator.comparingInt(r -> r.priority == null ? 0 : r.priority));
            ModConfiguration biomes = config("biomes.json");
            List<BiomeConfig> translated = new ArrayList<>();
            for (BiomeConfigRule rule : rules)
                try {
                    translated.add(biome(rule, factories));
                } catch (RuntimeException e) {
                    problems.accept("the biome rule " + rule.biomeSelector + " left out: " + e);
                }
            biomes.biomes = translated;
            configs.add(biomes);
        }

        for (ConfigFile file : ConfigFiles.find("blocks.json", sources, configFolder, problems)) {
            ModConfiguration c = config(file.toString());
            List<BlockConfig> blocks = new ArrayList<>();
            for (BlockConfigRule rule : ConfigReader.list(file, BlockConfigRule.class, problems))
                try {
                    blocks.add(block(rule, factories));
                } catch (RuntimeException e) {
                    problems.accept(file + ": the block rule " + rule.blocks + " left out: " + e);
                }
            c.blocks = blocks;
            configs.add(c);
        }

        for (ConfigFile file : ConfigFiles.find("dimensions.json", sources, configFolder, problems)) {
            ModConfiguration c = config(file.toString());
            c.dimensions = dimensions(file, problems);
            configs.add(c);
        }

        for (ConfigFile file : ConfigFiles.find("sound_mappings.json", sources, configFolder, problems)) {
            ModConfiguration c = config(file.toString());
            List<SoundMappingConfig> mappings = new ArrayList<>();
            for (SoundMappingConfigRule rule : ConfigReader.list(file, SoundMappingConfigRule.class, problems)) {
                SoundMappingConfig mapping;
                try {
                    mapping = mapping(rule, factories);
                } catch (RuntimeException e) {
                    problems.accept(file + ": the mapping of " + rule.soundEvent + " left out: " + e);
                    continue;
                }
                if (mapping == null)
                    problems.accept(file + ": the mapping of " + rule.soundEvent + " has no sound, nor a rule without blocks naming a factory");
                else
                    mappings.add(mapping);
            }
            c.soundMappings = mappings;
            configs.add(c);
        }

        for (ConfigFile file : ConfigFiles.find("footsteps.json", sources, configFolder, problems)) {
            JsonElement root = ConfigReader.parse(file, problems);
            if (root == null)
                continue;
            try {
                ModConfiguration read = GSON.fromJson(root, ModConfiguration.class);
                ModConfiguration c = config(file.toString());
                c.footsteps = read.footsteps;
                c.primitiveAcoustics = read.primitiveAcoustics;
                c.forgeMappings = read.forgeMappings;
                c.footprints = read.footprints;
                c.acoustics = read.acoustics;
                c.variators = read.variators;
                configs.add(c);
            } catch (RuntimeException e) {
                problems.accept(file + ": not read: " + e.getMessage());
            }
        }

        section(sources, configFolder, problems, configs, "items.json", new TypeToken<Map<String, List<String>>>() {
        }.getType(), (c, v) -> c.items = cast(v));
        section(sources, configFolder, problems, configs, "entities.json", new TypeToken<Map<String, EntityConfig>>() {
        }.getType(), (c, v) -> c.entities = cast(v));
        section(sources, configFolder, problems, configs, "biome_aliases.json", new TypeToken<Map<String, String>>() {
        }.getType(), (c, v) -> c.biomeAlias = cast(v));
        section(sources, configFolder, problems, configs, "sound_metadata.json", new TypeToken<Map<String, SoundMetadataConfig>>() {
        }.getType(), (c, v) -> c.sounds = cast(v));
        return configs;
    }

    @SuppressWarnings("unchecked")
    private static <T> T cast(Object value) {
        return (T) value;
    }

    private interface Setter {
        void set(ModConfiguration config, Object value);
    }

    // A 1.12.2 file that is one old section's object
    private static void section(ConfigFiles.Sources sources, Path folder, Consumer<String> problems,
                                List<ModConfiguration> configs, String name, Type type, Setter setter) {
        for (ConfigFile file : ConfigFiles.find(name, sources, folder, problems)) {
            JsonElement root = ConfigReader.parse(file, problems);
            if (root == null)
                continue;
            if (!root.isJsonObject()) {
                problems.accept(file + ": not an object");
                continue;
            }
            try {
                ModConfiguration c = config(file.toString());
                setter.set(c, GSON.fromJson(root, type));
                configs.add(c);
            } catch (RuntimeException e) {
                problems.accept(file + ": not read: " + e.getMessage());
            }
        }
    }

    private static ModConfiguration config(String source) {
        ModConfiguration c = new ModConfiguration();
        c.source = source;
        return c;
    }

    /**
     * A list as written, without its nulls: Gson leaves a list written {@code null} null, and its {@code null} entries
     */
    static <T> List<T> present(@Nullable List<T> list) {
        if (list == null)
            return Collections.emptyList();
        if (!list.contains(null))
            return list;
        List<T> kept = new ArrayList<>(list);
        kept.removeIf(java.util.Objects::isNull);
        return kept;
    }

    /**
     * An id as the 26.x line reads one: without a namespace, ours; in lower case
     */
    static String id(String id) {
        String lower = id.trim().toLowerCase(Locale.ROOT);
        return lower.indexOf(':') < 0 ? "dsurround:" + lower : lower;
    }

    static BiomeConfig biome(BiomeConfigRule rule, Map<String, SoundFactoryConfig> factories) {
        BiomeConfig b = new BiomeConfig();
        b.conditions = rule.biomeSelector;
        b.comment = rule.comment;
        b.soundReset = rule.clearSounds;
        b.hasPrecipitation = rule.precipitation;
        b.hasDust = rule.dust;
        b.hasAurora = rule.aurora;
        b.hasFog = rule.fog;
        b.dustColor = rule.dustColor;
        b.fogColor = rule.fogColor;
        b.fogDensity = rule.fogDensity;
        b.groundFog = rule.groundFog;
        b.heatHaze = rule.heatHaze;
        b.spotSoundChance = rule.spotSoundChance;
        b.moodSoundChance = ScriptValue.text(rule.moodSoundChance);
        List<SoundConfig> sounds = new ArrayList<>();
        for (AcousticConfig a : present(rule.acoustics))
            sounds.add(sound(a, factories));
        b.sounds = sounds;
        b.actors = present(rule.actors);
        return b;
    }

    static BlockConfig block(BlockConfigRule rule, Map<String, SoundFactoryConfig> factories) {
        BlockConfig b = new BlockConfig();
        b.blocks = rule.blocks;
        b.soundReset = rule.clearSounds;
        b.effectReset = rule.clearEffects;
        b.chance = rule.chance;
        List<SoundConfig> sounds = new ArrayList<>();
        for (AcousticConfig a : present(rule.acoustics))
            sounds.add(sound(a, factories));
        b.sounds = sounds;
        List<EffectConfig> effects = new ArrayList<>();
        for (BlockConfigRule.Effect e : present(rule.effects)) {
            EffectConfig effect = new EffectConfig();
            effect.effect = e.effect;
            if (e.conditions != null)
                effect.conditions = e.conditions;
            effect.chance = e.chance;
            effects.add(effect);
        }
        b.effects = effects;
        return b;
    }

    /**
     * An acoustic as the old sound entry: what and how loud from its factory, when and how from itself
     */
    static SoundConfig sound(AcousticConfig a, Map<String, SoundFactoryConfig> factories) {
        SoundConfig s = new SoundConfig();
        SoundFactoryConfig f = a.factory == null ? null : factories.get(id(a.factory));
        if (f != null) {
            s.sound = f.soundEvent != null ? f.soundEvent : f.location();
            s.volume = f.volume;
            s.pitch = f.pitchValue();
            s.soundCategory = f.category;
            s.title = f.title;
            s.variable = f.variable;
            s.repeatDelay = f.repeatDelay;
            s.repeatDelayRandom = f.repeatDelayRandom;
            s.followsWind = f.followsWind;
            s.step = f.step;
            if (f.music != null) {
                s.musicMinDelay = f.music.minDelay;
                s.musicMaxDelay = f.music.maxDelay;
                s.musicReplace = f.music.replaceCurrentMusic;
            }
        } else if (a.factory != null) {
            // The sound event of that id, named as the lookup above named it: as written, "rain" was looked for as
            // dsurround:rain and played as minecraft:rain
            s.sound = id(a.factory);
        }
        if (a.conditions != null)
            s.conditions = a.conditions;
        s.weight = a.weight;
        s.volumeScript = a.volume();
        if (a.type != null)
            s.soundType = type(a.type);
        return s;
    }

    // The 26.x line's acoustic types as 1.12.2's sound types; 1.12.2's own names too
    private static String type(String type) {
        switch (type.toLowerCase(Locale.ROOT)) {
            case "loop":
            case "background":
                return "BACKGROUND";
            case "mood":
            case "spot":
                return "SPOT";
            case "periodic":
                return "PERIODIC";
            default:
                return type.toUpperCase(Locale.ROOT);
        }
    }

    // A dimension's dimId may be its number or its name
    private static List<DimensionConfig> dimensions(ConfigFile file, Consumer<String> problems) {
        List<DimensionConfig> dimensions = new ArrayList<>();
        JsonElement root = ConfigReader.parse(file, problems);
        if (root == null)
            return dimensions;
        if (!root.isJsonArray()) {
            problems.accept(file + ": not a list of entries");
            return dimensions;
        }
        JsonArray array = root.getAsJsonArray();
        for (int i = 0; i < array.size(); i++) {
            try {
                JsonElement entry = array.get(i);
                if (entry.isJsonObject()) {
                    JsonObject o = new JsonObject();
                    for (Map.Entry<String, JsonElement> e : entry.getAsJsonObject().entrySet())
                        o.add(e.getKey(), e.getValue());
                    JsonElement id = o.get("dimId");
                    if (id != null && id.isJsonPrimitive() && id.getAsJsonPrimitive().isString()) {
                        o.remove("dimId");
                        o.add("name", id);
                    }
                    entry = o;
                }
                dimensions.add(GSON.fromJson(entry, DimensionConfig.class));
            } catch (RuntimeException e) {
                problems.accept(String.format("%s: entry %d left out: %s", file, i + 1, e.getMessage()));
            }
        }
        return dimensions;
    }

    @Nullable
    static SoundMappingConfig mapping(SoundMappingConfigRule rule, Map<String, SoundFactoryConfig> factories) {
        SoundMappingConfig m = new SoundMappingConfig();
        m.soundEvent = rule.soundEvent;
        if (rule.sound != null) {
            m.sound = rule.sound;
            return m;
        }
        for (SoundMappingConfigRule.Rule r : present(rule.rules))
            if (r.blocks == null && r.factory != null) {
                SoundFactoryConfig f = factories.get(id(r.factory));
                m.sound = f == null ? id(r.factory) : f.soundEvent != null ? f.soundEvent : f.location();
                return m;
            }
        return null;
    }
}
