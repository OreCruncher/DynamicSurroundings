// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.config.data;

import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.lib.resources.ConfigFiles;
import org.orecruncher.dsurround.registry.config.BiomeConfig;
import org.orecruncher.dsurround.registry.config.ModConfiguration;
import org.orecruncher.dsurround.registry.config.SoundConfig;
import org.orecruncher.dsurround.testing.ConfigModel;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The new layout's files (dsconfigs) read into the configs the registries take (DsConfigLoader): acoustics from their
 * factories, biome rules by priority, a dimension by name, both kinds of sound mapping, 1.12.2's own sections, and a
 * bad entry costing only itself
 */
public class DsConfigLoaderTests {

    /**
     * Files by namespace and name, each mod installed
     */
    private static final class Files implements ConfigFiles.Sources {
        final Map<String, Map<String, String>> files = new HashMap<>();

        Files add(String namespace, String name, String json) {
            this.files.computeIfAbsent(namespace, k -> new HashMap<>()).put(ConfigFiles.FOLDER + "/" + name, json);
            return this;
        }

        @Nonnull
        @Override
        public Iterable<String> namespaces() {
            return this.files.keySet();
        }

        @Nonnull
        @Override
        public List<ConfigFiles.Found> copies(@Nonnull String namespace, @Nonnull String path) {
            String json = this.files.getOrDefault(namespace, Collections.emptyMap()).get(path);
            return json == null ? Collections.emptyList() : Collections.singletonList(new ConfigFiles.Found("a jar", false, json));
        }

        @Override
        public boolean installed(@Nonnull String namespace) {
            return true;
        }
    }

    private final List<String> problems = new ArrayList<>();

    private List<ModConfiguration> load(Files files) {
        return DsConfigLoader.load(files, null, this.problems::add);
    }

    private static List<BiomeConfig> biomes(List<ModConfiguration> configs) {
        return configs.stream().flatMap(c -> c.biomes.stream()).collect(Collectors.toList());
    }

    @Test
    public void nullsAndABadPitchCostOnlyThemselves() {
        // A list written null, a null entry, a pitch that isn't a number: each threw out of the translation, and the
        // catch around the whole load dropped every dsconfigs file, ours too
        List<ModConfiguration> configs = load(new Files()
                .add("dsurround", "sound_factories.json", "[{\"location\": \"dsurround:odd\", \"pitch\": \"high\"}]")
                .add("dsurround", "biomes.json", "[{\"biomeSelector\": \"biome.isForest\", \"acoustics\": null},"
                        + "{\"biomeSelector\": \"biome.isPlains\", \"acoustics\": [null, {\"factory\": \"dsurround:odd\"}]}]")
                .add("dsurround", "blocks.json", "[{\"blocks\": [\"minecraft:stone\"], \"effects\": null, \"acoustics\": null}]")
                .add("dsurround", "sound_mappings.json", "[{\"soundEvent\": \"a:b\", \"rules\": null}]"));
        List<BiomeConfig> biomes = biomes(configs);
        assertEquals(2, biomes.size());
        assertTrue(biomes.get(0).sounds.isEmpty());
        assertEquals(1, biomes.get(1).sounds.size());
        assertEquals("dsurround:odd", biomes.get(1).sounds.get(0).sound);
        assertEquals(null, biomes.get(1).sounds.get(0).pitch);
        assertEquals(1, configs.stream().mapToInt(c -> c.blocks.size()).sum());
        assertTrue(this.problems.stream().anyMatch(p -> p.contains("dsurround:odd")), this.problems.toString());
        // The mapping with no rules has no sound: described, not thrown
        assertTrue(this.problems.stream().anyMatch(p -> p.contains("a:b")), this.problems.toString());
    }

    @Test
    public void anAcousticTakesWhatItPlaysFromItsFactory() {
        var configs = this.load(new Files()
                .add("dsurround", "sound_factories.json", """
                        [ { "location": "biome.wind", "soundEvent": "dsurround:wind", "volume": 0.2, "pitch": 1.5, "followsWind": true } ]""")
                .add("dsurround", "biomes.json", """
                        [ { "biomeSelector": "MOUNTAIN", "_comment": "Wind", "acoustics": [
                              { "factory": "biome.wind", "conditions": "weather.isWindy", "weight": 4 },
                              { "factory": "dsurround:crickets", "type": "mood" },
                              { "factory": "owl" } ] } ]"""));
        assertEquals(Collections.emptyList(), this.problems);
        var biome = biomes(configs).get(0);
        assertEquals("MOUNTAIN", biome.conditions);
        assertEquals("Wind", biome.comment);
        SoundConfig wind = biome.sounds.get(0);
        assertEquals("dsurround:wind | weather.isWindy | BACKGROUND | category null, volume 0.2, pitch 1.5, weight 4, "
                + "variable false, repeat 0+0, wind true, step false, title ", ConfigModel.sound(wind));
        // A factory not defined is the sound event of that id
        assertEquals("dsurround:crickets |  | SPOT | category null, volume 1.0, pitch 1.0, weight 10, variable false, "
                + "repeat 0+0, wind false, step false, title ", ConfigModel.sound(biome.sounds.get(1)));
        // Named without a namespace, as the lookup names it: the mod's, not the game's
        assertEquals("dsurround:owl", biome.sounds.get(2).sound);
    }

    @Test
    public void biomeRulesApplyByPriorityThenInOrder() {
        var configs = this.load(new Files()
                .add("dsurround", "biomes.json", """
                        [ { "biomeSelector": "A", "priority": 5 }, { "biomeSelector": "B" } ]""")
                .add("apack", "biomes.json", """
                        [ { "biomeSelector": "C" }, { "biomeSelector": "D", "priority": -1 } ]"""));
        assertEquals("D, B, C, A", biomes(configs).stream().map(b -> b.conditions).collect(Collectors.joining(", ")));
    }

    @Test
    public void blocksDimensionsAndMappingsAreRead() {
        var configs = this.load(new Files()
                .add("dsurround", "sound_factories.json", """
                        [ { "soundEvent": "dsurround:thunder" } ]""")
                .add("dsurround", "blocks.json", """
                        [ { "blocks": ["minecraft:lava"], "clearEffects": true, "chance": 50,
                            "effects": [ { "effect": "fire", "chance": 1800 } ] } ]""")
                .add("dsurround", "dimensions.json", """
                        [ { "dimId": -1, "weather": true }, { "dimId": "twilight_forest", "aurora": false } ]""")
                .add("dsurround", "sound_mappings.json", """
                        [ { "soundEvent": "minecraft:entity.arrow.shoot", "sound": "dsurround:bow.loose" },
                          { "soundEvent": "minecraft:entity.lightning.thunder", "rules": [ { "factory": "dsurround:thunder" } ] } ]"""));
        assertEquals(Collections.emptyList(), this.problems);
        var lines = ConfigModel.lines(configs);
        assertTrue(lines.contains("block | [minecraft:lava] | reset null, effect reset true, chance 50"), lines.toString());
        assertTrue(lines.contains("  effect | fire |  | chance 1800"), lines.toString());
        assertTrue(lines.contains("dimension | {\"dimId\":-1,\"weather\":true}"), lines.toString());
        assertTrue(lines.contains("dimension | {\"name\":\"twilight_forest\",\"aurora\":false}"), lines.toString());
        assertTrue(lines.contains("mapping | minecraft:entity.arrow.shoot -> dsurround:bow.loose"), lines.toString());
        assertTrue(lines.contains("mapping | minecraft:entity.lightning.thunder -> dsurround:thunder"), lines.toString());
    }

    @Test
    public void the1122SectionsAreReadAsTheyWere() {
        var configs = this.load(new Files()
                .add("chisel", "footsteps.json", """
                        { "footsteps": { "chisel:marble": "stone" }, "footprints": ["chisel:sand"] }""")
                .add("chisel", "items.json", """
                        { "stone": ["chisel:chisel"] }""")
                .add("dsurround", "biome_aliases.json", """
                        { "Old Name": "minecraft:plains" }"""));
        assertEquals(Collections.emptyList(), this.problems);
        var lines = ConfigModel.lines(configs);
        assertTrue(lines.contains("footsteps | chisel:marble = \"stone\""), lines.toString());
        assertTrue(lines.contains("footprint | chisel:sand"), lines.toString());
        assertTrue(lines.contains("items | stone = [\"chisel:chisel\"]"), lines.toString());
        assertTrue(lines.contains("biome alias | Old Name = \"minecraft:plains\""), lines.toString());
    }

    @Test
    public void aBadEntryCostsOnlyItself() {
        var configs = this.load(new Files()
                .add("dsurround", "biomes.json", """
                        [ { "biomeSelector": "A" }, { "biomeSelector": "B", "priority": "high" }, { "biomeSelector": "C" } ]"""));
        assertEquals("A, C", biomes(configs).stream().map(b -> b.conditions).collect(Collectors.joining(", ")));
        assertEquals(1, this.problems.size(), this.problems.toString());
    }
}
