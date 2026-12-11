// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/config/PresetLoaderTests.java @ 3c9b48ca1b
// 26.x not taken: 3c9b48ca1b its moved-path tests and the target portrait's and HUD's: no moved paths are followed here, and this line has neither

package org.orecruncher.dsurround.config;

import net.minecraftforge.common.config.Configuration;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.lib.resources.ConfigFiles;
import org.orecruncher.dsurround.testing.ShippedConfigs;

import javax.annotation.Nonnull;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for the presets the mod ships (dsconfigs/presets.json), as the config screen and /dsconfig offer them: every
 * value applies to an option, Medium and Defaults are the mod as it comes, the themes don't overlap, and a modpack's
 * file adds, replaces and hides presets. Ported from the 26.x line's PresetLoaderTests, its themes in this line's
 * options.
 */
public class PresetsTests {

    private static final List<String> FEATURES = Arrays.asList("vanillaPlus", "atmosphere", "world", "rpg", "defaults");
    private static final List<String> PERFORMANCE = Arrays.asList("low", "medium", "high");
    private static final List<String> QUALITY_AND_RANGES = Arrays.asList("fogOptions.groundFogQuality",
            "auroraOptions.cinematic.quality", "blockEffects.blockEffectRange", "entityEffects.entityEffectRange",
            "weatherOptions.precipitation.precipitationDensity", "weatherOptions.precipitation.precipitationRange");

    private static List<ConfigPreset> ours(Configuration config, List<String> problems) {
        return PresetLoader.load(ShippedConfigs.ours(), null, config, problems::add);
    }

    private static List<ConfigPreset> ours() {
        final List<String> problems = new ArrayList<>();
        final List<ConfigPreset> presets = ours(ConfigPresetTests.fresh(), problems);
        assertTrue(problems.isEmpty(), () -> "every value applies: " + problems);
        return presets;
    }

    private static ConfigPreset get(List<ConfigPreset> presets, String id) {
        return presets.stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow(() -> new AssertionError("no preset " + id));
    }

    @Test
    void theModOffersItsPresetsInOrder() {
        final List<ConfigPreset> presets = ours();
        final List<String> ids = presets.stream().map(ConfigPreset::id).collect(Collectors.toList());
        final List<String> expected = new ArrayList<>(FEATURES);
        expected.addAll(PERFORMANCE);
        assertEquals(expected, ids);
        assertEquals(Arrays.asList(ConfigPreset.FEATURES, "performance"), ConfigPreset.groups(presets));
        for (final ConfigPreset preset : presets)
            assertEquals(PERFORMANCE.contains(preset.id()) ? "performance" : ConfigPreset.FEATURES, preset.group(), preset.id());
    }

    @Test
    void everyModPresetValueApplies() {
        ours(); // Checked in ours(): validation reports nothing, so nothing was left out
        final Configuration config = ConfigPresetTests.fresh();
        for (final ConfigPreset preset : ours())
            assertTrue(preset.apply(config).isEmpty(), preset.id());
    }

    @Test
    void everyModPresetHasANameAndDescription() throws IOException {
        final Set<String> keys = new HashSet<>();
        for (final String line : Files.readAllLines(ShippedConfigs.ASSETS.resolve("dsurround/lang/en_us.lang"), StandardCharsets.UTF_8))
            if (line.contains("=") && !line.startsWith("#"))
                keys.add(line.substring(0, line.indexOf('=')));
        final List<ConfigPreset> presets = ours();
        for (final ConfigPreset preset : presets) {
            assertTrue(keys.contains(preset.languageKey()), preset.languageKey());
            assertTrue(keys.contains(preset.languageKey() + ".tooltip"), preset.languageKey() + ".tooltip");
        }
        for (final String group : ConfigPreset.groups(presets)) {
            assertTrue(keys.contains(ConfigPreset.groupLanguageKey(group)), group);
            assertTrue(keys.contains(ConfigPreset.groupLanguageKey(group) + ".tooltip"), group);
        }
    }

    @Test
    void thePerformancePresetsSetTheSameSettings() {
        final List<ConfigPreset> presets = ours();
        final Set<String> low = get(presets, "low").values().keySet();
        assertEquals(low, get(presets, "medium").values().keySet());
        assertEquals(low, get(presets, "high").values().keySet());
    }

    @Test
    void mediumAndDefaultsAreTheModAsItComes() {
        final List<ConfigPreset> presets = ours();
        for (final String id : Arrays.asList("medium", "defaults"))
            assertTrue(get(presets, id).changes(ConfigPresetTests.fresh()).isEmpty(),
                    () -> id + " changes " + get(presets, id).changes(ConfigPresetTests.fresh()).stream()
                            .map(c -> c.path).collect(Collectors.toList()));
    }

    @Test
    void lowIsCheaperAndHighFiner() {
        final Configuration config = ConfigPresetTests.fresh();
        final List<ConfigPreset> presets = ours();
        get(presets, "low").apply(config);
        assertEquals("fast", OptionPaths.resolve(config, "fogOptions.groundFogQuality").property.getString());
        assertEquals(32, OptionPaths.resolve(config, "blockEffects.blockEffectRange").property.getInt());
        assertFalse(OptionPaths.resolve(config, "waterfallOptions.enableMist").property.getBoolean());
        assertEquals(50, OptionPaths.resolve(config, "weatherOptions.precipitation.precipitationDensity").property.getInt());
        assertEquals(10, OptionPaths.resolve(config, "weatherOptions.precipitation.precipitationRange").property.getInt());
        get(presets, "high").apply(config);
        assertEquals(20, OptionPaths.resolve(config, "weatherOptions.precipitation.precipitationRange").property.getInt());
        assertEquals(64, OptionPaths.resolve(config, "blockEffects.blockEffectRange").property.getInt());
        assertEquals("fancy", OptionPaths.resolve(config, "auroraOptions.cinematic.quality").property.getString());
        assertTrue(OptionPaths.resolve(config, "weatherOptions.sky.enableDynamicClouds").property.getBoolean());
    }

    @Test
    void featurePresetsLeaveQualityAndRangesToThePerformanceOnes() {
        for (final ConfigPreset preset : ours())
            if (FEATURES.contains(preset.id()))
                for (final String path : QUALITY_AND_RANGES)
                    assertFalse(preset.values().containsKey(path), preset.id() + " sets " + path);
    }

    @Test
    void defaultsCoverWhatEveryFeaturePresetSets() {
        final List<ConfigPreset> presets = ours();
        final Set<String> defaults = get(presets, "defaults").values().keySet();
        for (final String id : Arrays.asList("vanillaPlus", "atmosphere", "world", "rpg"))
            for (final String path : get(presets, id).values().keySet())
                assertTrue(defaults.contains(path), id + "'s " + path + " isn't put back by defaults");
    }

    @Test
    void defaultsAfterAnyFeaturePresetsAreTheDefaults() {
        final List<ConfigPreset> presets = ours();
        for (final String id : Arrays.asList("vanillaPlus", "atmosphere", "world", "rpg")) {
            final Configuration config = ConfigPresetTests.fresh();
            get(presets, id).apply(config);
            get(presets, "defaults").apply(config);
            assertTrue(get(presets, "defaults").changes(ConfigPresetTests.fresh()).isEmpty());
            for (final String path : get(presets, id).values().keySet())
                assertEquals(OptionPaths.resolve(ConfigPresetTests.fresh(), path).property.getString(),
                        OptionPaths.resolve(config, path).property.getString(), id + " then defaults: " + path);
        }
    }

    @Test
    void themesDoNotOverlap() {
        final List<ConfigPreset> presets = ours();
        final List<Set<String>> themes = new ArrayList<>();
        for (final String id : Arrays.asList("atmosphere", "world", "rpg"))
            themes.add(get(presets, id).values().keySet());
        for (int i = 0; i < themes.size(); i++)
            for (int j = i + 1; j < themes.size(); j++) {
                final Set<String> both = new LinkedHashSet<>(themes.get(i));
                both.retainAll(themes.get(j));
                assertTrue(both.isEmpty(), "in two themes: " + both);
            }
    }

    @Test
    void presetsAddUp() {
        final List<ConfigPreset> presets = ours();
        final Configuration config = ConfigPresetTests.fresh();
        get(presets, "vanillaPlus").apply(config);
        get(presets, "rpg").apply(config);
        assertTrue(OptionPaths.resolve(config, "entityEffects.enableDamagePopoffs").property.getBoolean(), "RPG on");
        assertFalse(OptionPaths.resolve(config, "weatherOptions.precipitation.enableParticlePrecipitation").property.getBoolean(),
                "Vanilla+'s weather still off");
    }

    @Test
    void ourPresetsLeaveScaryContentAndTechnicalSettingsAlone() {
        for (final ConfigPreset preset : ours())
            for (final String path : preset.values().keySet())
                assertTrue(PresetLoader.allowed(path) && !path.startsWith("soundSystem.") && !path.startsWith("generalOptions."),
                        preset.id() + " sets " + path);
    }

    @Test
    void aModpackAddsReplacesAndHides() {
        final Sources sources = new Sources().with("modpack", "[{\"id\": \"cinematic\", \"values\": "
                + "{\"auroraOptions.style\": \"cinematic\"}}, {\"id\": \"rpg\", \"hidden\": true}, "
                + "{\"id\": \"low\", \"group\": \"performance\", \"values\": {\"blockEffects.blockEffectRange\": 24}}]");
        final List<String> problems = new ArrayList<>();
        final List<ConfigPreset> presets = PresetLoader.load(sources, null, ConfigPresetTests.fresh(), problems::add);
        assertTrue(problems.isEmpty(), problems::toString);
        final List<String> ids = presets.stream().map(ConfigPreset::id).collect(Collectors.toList());
        assertFalse(ids.contains("rpg"));
        assertEquals("cinematic", ids.get(ids.size() - 1));
        assertEquals(Collections.singleton("blockEffects.blockEffectRange"), get(presets, "low").values().keySet());
    }

    @Test
    void aModpackCannotChangeScaryContentOrRestartSettings() {
        final Sources sources = new Sources().with("modpack", "[{\"id\": \"spooky\", \"values\": "
                + "{\"scaryContent.allowScaryContent\": true, \"soundSystem.normalSoundChannelCount\": 20, "
                + "\"blockEffects.blockEffectRange\": 50}}]");
        final List<String> problems = new ArrayList<>();
        final List<ConfigPreset> presets = PresetLoader.load(sources, null, ConfigPresetTests.fresh(), problems::add);
        assertEquals(Collections.singleton("blockEffects.blockEffectRange"), get(presets, "spooky").values().keySet());
        assertEquals(2, problems.size(), problems::toString);
        assertTrue(problems.get(0).startsWith("[modpack] presets.json"), problems.get(0));
    }

    @Test
    void aBrokenModpackFileKeepsOurs() {
        final Sources sources = new Sources().with("modpack", "{ this isn't a list");
        final List<String> problems = new ArrayList<>();
        final List<ConfigPreset> presets = PresetLoader.load(sources, null, ConfigPresetTests.fresh(), problems::add);
        assertEquals(FEATURES.size() + PERFORMANCE.size(), presets.size());
        assertFalse(problems.isEmpty());
    }

    /**
     * The shipped files, and a modpack's file in a namespace of its own (installed)
     */
    private static final class Sources implements ConfigFiles.Sources {
        private final ShippedConfigs shipped = ShippedConfigs.ours();
        private final Map<String, String> extra = new HashMap<>();

        Sources with(String namespace, String presets) {
            this.extra.put(namespace, presets);
            return this;
        }

        @Override
        @Nonnull
        public Iterable<String> namespaces() {
            final List<String> all = new ArrayList<>();
            this.shipped.namespaces().forEach(all::add);
            all.addAll(this.extra.keySet());
            return all;
        }

        @Override
        @Nonnull
        public List<ConfigFiles.Found> copies(@Nonnull String namespace, @Nonnull String path) {
            final String text = this.extra.get(namespace);
            if (text != null)
                return path.endsWith(PresetLoader.FILE_NAME)
                        ? Collections.singletonList(new ConfigFiles.Found("a modpack", false, text))
                        : Collections.emptyList();
            return this.shipped.copies(namespace, path);
        }

        @Override
        public boolean installed(@Nonnull String namespace) {
            return this.extra.containsKey(namespace) || this.shipped.installed(namespace);
        }
    }
}
