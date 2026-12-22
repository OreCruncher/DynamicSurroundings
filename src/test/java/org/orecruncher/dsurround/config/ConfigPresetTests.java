// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/lib/config/ConfigPresetTests.java @ 3c9b48ca1b
// 26.x not taken: 3c9b48ca1b its tests of its config framework and moved paths: these work on Forge's properties behind ModOptions
// 26.x not taken: abd369f0db the tests of following moved paths: none are followed here
// 26.x package: not followed (ConfigPreset is in config here)

package org.orecruncher.dsurround.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.minecraftforge.common.config.Configuration;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.ModOptions;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for config presets: reading a presets file, merging files, and applying a preset to the options behind
 * ModOptions, as Forge keeps them. Partly ported from the 26.x line's.
 */
public class ConfigPresetTests {

    /**
     * A configuration as the mod makes it, every option at its default; no file
     */
    static Configuration fresh() {
        final Configuration config = new Configuration();
        ModOptions.load(config);
        return config;
    }

    private static List<ConfigPreset> parse(String json, List<String> problems) {
        return ConfigPreset.parse(new JsonParser().parse(json), problems::add);
    }

    private static ConfigPreset preset(String json) {
        final List<String> problems = new ArrayList<>();
        final List<ConfigPreset> presets = parse("[" + json + "]", problems);
        assertTrue(problems.isEmpty(), problems::toString);
        return presets.get(0);
    }

    private static String value(Configuration config, String path) {
        return OptionPaths.resolve(config, path).property.getString();
    }

    @Test
    void parsesPresetsInOrder() {
        final List<String> problems = new ArrayList<>();
        final List<ConfigPreset> presets = parse("[{\"id\": \"b\", \"values\": {}}, {\"id\": \"a\", \"name\": \"A\", "
                + "\"description\": \"The a\", \"group\": \"other\", \"values\": {\"x.y\": 1}}]", problems);
        assertTrue(problems.isEmpty());
        assertEquals(Arrays.asList("b", "a"), presets.stream().map(ConfigPreset::id).collect(Collectors.toList()));
        assertEquals(ConfigPreset.FEATURES, presets.get(0).group());
        assertEquals("other", presets.get(1).group());
        assertEquals("A", presets.get(1).name());
        assertEquals("The a", presets.get(1).description());
        assertEquals(new JsonPrimitive(1), presets.get(1).values().get("x.y"));
    }

    @Test
    void skipsMalformedEntriesAndKeepsTheRest() {
        final List<String> problems = new ArrayList<>();
        final List<ConfigPreset> presets = parse("[3, {\"values\": {}}, {\"id\": \"bad id\", \"values\": {}}, "
                + "{\"id\": \"novalues\"}, {\"id\": \"badgroup\", \"group\": \"a b\", \"values\": {}}, {\"id\": \"ok\", \"values\": {}}]", problems);
        assertEquals(1, presets.size());
        assertEquals("ok", presets.get(0).id());
        assertEquals(5, problems.size(), problems::toString);
    }

    @Test
    void aFileThatIsNotAnArrayHasNoPresets() {
        final List<String> problems = new ArrayList<>();
        assertTrue(parse("{\"id\": \"a\"}", problems).isEmpty());
        assertEquals(1, problems.size());
        assertTrue(ConfigPreset.parse(null, problems::add).isEmpty());
    }

    @Test
    void aHiddenEntryNeedsNoValues() {
        final ConfigPreset hidden = preset("{\"id\": \"rpg\", \"hidden\": true}");
        assertTrue(hidden.hidden());
        assertTrue(hidden.values().isEmpty());
    }

    @Test
    void presetsAreGroupedInTheOrderTheyNameGroups() {
        final List<ConfigPreset> presets = parse("[{\"id\": \"a\", \"group\": \"performance\", \"values\": {}}, "
                + "{\"id\": \"b\", \"values\": {}}, {\"id\": \"c\", \"group\": \"performance\", \"values\": {}}]", new ArrayList<>());
        assertEquals(Arrays.asList("performance", ConfigPreset.FEATURES), ConfigPreset.groups(presets));
    }

    @Test
    void mergingAddsReplacesAndHides() {
        final List<ConfigPreset> ours = parse("[{\"id\": \"a\", \"values\": {}}, {\"id\": \"b\", \"values\": {}}, "
                + "{\"id\": \"c\", \"values\": {}}]", new ArrayList<>());
        final List<ConfigPreset> theirs = parse("[{\"id\": \"b\", \"name\": \"Theirs\", \"values\": {}}, "
                + "{\"id\": \"c\", \"hidden\": true}, {\"id\": \"d\", \"values\": {}}]", new ArrayList<>());
        final List<ConfigPreset> merged = ConfigPreset.merge(Arrays.asList(ours, theirs));
        assertEquals(Arrays.asList("a", "b", "d"), merged.stream().map(ConfigPreset::id).collect(Collectors.toList()));
        assertEquals("Theirs", merged.get(1).name());
    }

    @Test
    void namesComeFromTheFileThenTheTranslationThenTheId() {
        final ConfigPreset named = preset("{\"id\": \"a\", \"name\": \"Mine\", \"values\": {}}");
        final ConfigPreset translated = preset("{\"id\": \"b\", \"values\": {}}");
        assertEquals("Mine", named.displayName(key -> "Translated"));
        assertEquals("Translated", translated.displayName(key -> key.equals("dsurround.cfg.preset.b") ? "Translated" : null));
        assertEquals("b", translated.displayName(key -> null));
        assertEquals("", translated.displayDescription(key -> null));
        assertEquals("performance", ConfigPreset.displayGroup("performance", key -> null));
    }

    @Test
    void aListIsReplacedWholeTidiedAndReadBackAsAnArray() {
        final Configuration config = fresh();
        final ConfigPreset preset = preset("{\"id\": \"a\", \"values\": {"
                + "\"compatibility.useOursAnyway\": [\" Beach_Waves \", \"fog\", \"FOG\", \"\"]}}");
        assertEquals(1, preset.changes(config).size());
        assertTrue(preset.apply(config).isEmpty(), () -> preset.apply(config).toString());
        final String[] names = OptionPaths.resolve(config, "compatibility.useOursAnyway").property.getStringList();
        assertEquals(Arrays.asList("beach_waves", "fog"), Arrays.asList(names));
        // Applied again, nothing changes
        assertTrue(preset.changes(config).isEmpty());
        assertEquals(new JsonParser().parse("[\"beach_waves\", \"fog\"]"),
                preset.current(config).values().get("compatibility.useOursAnyway"));
    }

    @Test
    void aListWrittenByHandWithTheSameNamesIsNoChange() {
        final Configuration config = fresh();
        // As a player might write it in the .cfg: another case, spaces, another order
        OptionPaths.resolve(config, "compatibility.useOursAnyway").property
                .set(new String[] { "FOG ", " Beach_Waves" });
        final ConfigPreset preset = preset("{\"id\": \"a\", \"values\": {"
                + "\"compatibility.useOursAnyway\": [\"beach_waves\", \"fog\"]}}");
        assertTrue(preset.changes(config).isEmpty(), () -> preset.changes(config).toString());
        assertTrue(ConfigPreset.sameNames("a,b", " B , a,"));
        assertFalse(ConfigPreset.sameNames("a,b", "a"));
    }

    @Test
    void aListMustBeAnArrayOfText() {
        final Configuration config = fresh();
        for (String bad : new String[] { "\"beach_waves\"", "[\"a\", 1]", "[{}]" }) {
            final ConfigPreset preset = preset("{\"id\": \"a\", \"values\": {\"compatibility.useOursAnyway\": " + bad + "}}");
            assertEquals(1, preset.apply(config).size(), bad);
        }
    }

    @Test
    void setsEachTypeOfValue() {
        final Configuration config = fresh();
        final ConfigPreset preset = preset("{\"id\": \"a\", \"values\": {"
                + "\"entityEffects.enableJumpSound\": true, "
                + "\"blockEffects.blockEffectRange\": 50, "
                + "\"weatherOptions.storms.stormThunderThreshold\": 0.5, "
                + "\"fogOptions.groundFogQuality\": \"FABULOUS\", "
                + "\"blockEffects.waterRippleStyle\": \"circle\"}}");
        assertTrue(preset.apply(config).isEmpty());
        assertEquals("true", value(config, "entityEffects.enableJumpSound"));
        assertEquals("50", value(config, "blockEffects.blockEffectRange"));
        assertEquals(0.5D, Double.parseDouble(value(config, "weatherOptions.storms.stormThunderThreshold")), 1e-9D);
        // A choice as the option saves it, whatever case the preset wrote it in
        assertEquals("fabulous", value(config, "fogOptions.groundFogQuality"));
        assertEquals("circle", value(config, "blockEffects.waterRippleStyle"));
    }

    @Test
    void leavesWhatItDoesNotList() {
        final Configuration config = fresh();
        final String range = value(config, "entityEffects.entityEffectRange");
        preset("{\"id\": \"a\", \"values\": {\"blockEffects.blockEffectRange\": 50}}").apply(config);
        assertEquals(range, value(config, "entityEffects.entityEffectRange"));
    }

    @Test
    void skipsValuesThatDoNotFit() {
        final Configuration config = fresh();
        final List<String> problems = preset("{\"id\": \"a\", \"values\": {"
                + "\"no.such\": true, "
                + "\"entityEffects.enableJumpSound\": 3, "
                + "\"fogOptions.groundFogQuality\": \"blurry\", "
                + "\"blockEffects.blockEffectRange\": 50.5}}").apply(config);
        assertEquals(4, problems.size(), problems::toString);
        assertEquals("false", value(config, "entityEffects.enableJumpSound"));
        assertEquals("fast", value(config, "fogOptions.groundFogQuality"));
    }

    @Test
    void limitsValuesToTheirRange() {
        final Configuration config = fresh();
        final List<String> problems = preset("{\"id\": \"a\", \"values\": {\"blockEffects.blockEffectRange\": 500}}").apply(config);
        assertEquals(1, problems.size());
        assertEquals("64", value(config, "blockEffects.blockEffectRange"));
    }

    @Test
    void listsOnlyWhatWouldChange() {
        final Configuration config = fresh();
        final ConfigPreset preset = preset("{\"id\": \"a\", \"values\": {"
                + "\"blockEffects.blockEffectRange\": 40, "
                + "\"entityEffects.enableJumpSound\": true, "
                + "\"fogOptions.groundFogQuality\": \"FAST\", "
                + "\"no.such\": true}}");
        final List<ConfigPreset.Change> changes = preset.changes(config);
        assertEquals(1, changes.size());
        assertEquals("entityEffects.enableJumpSound", changes.get(0).path);
        assertEquals("false", changes.get(0).from);
        assertEquals("true", changes.get(0).to);
        assertEquals("entityeffects", changes.get(0).option.category.getName());
    }

    @Test
    void theCurrentValuesPutTheSettingsBack() {
        final Configuration config = fresh();
        final ConfigPreset preset = preset("{\"id\": \"a\", \"values\": {"
                + "\"blockEffects.blockEffectRange\": 50, \"entityEffects.enableJumpSound\": true, "
                + "\"fogOptions.groundFogQuality\": \"FABULOUS\"}}");
        final ConfigPreset before = preset.current(config);
        preset.apply(config);
        assertFalse(before.changes(config).isEmpty());
        before.apply(config);
        assertTrue(preset.current(config).changes(fresh()).isEmpty(), "back as they were");
    }

    @Test
    void validationKeepsOnlyWhatCanApply() {
        final Configuration config = fresh();
        final Map<String, JsonElement> values = new LinkedHashMap<>();
        values.put("blockEffects.blockEffectRange", new JsonPrimitive(50));
        values.put("no.such", new JsonPrimitive(true));
        values.put("scaryContent.allowScaryContent", new JsonPrimitive(false));
        values.put("blockEffects.blockEffectRange.extra", new JsonPrimitive(1));
        final List<String> problems = new ArrayList<>();
        final ConfigPreset kept = new ConfigPreset("a", null, null, ConfigPreset.FEATURES, false, values)
                .validated(config, PresetLoader::allowed, problems::add);
        assertEquals(Arrays.asList("blockEffects.blockEffectRange"), new ArrayList<>(kept.values().keySet()));
        assertEquals(3, problems.size(), problems::toString);
    }

    @Test
    void aRestartOptionIsLeftOut() {
        // The sound channels are set as the sound system starts
        final Configuration config = fresh();
        final OptionPaths.Resolved channels = OptionPaths.resolve(config, "soundSystem.normalSoundChannelCount");
        assertTrue(channels.needsRestart, "a setting that needs a restart");
        final List<String> problems = new ArrayList<>();
        final Map<String, JsonElement> values = new LinkedHashMap<>();
        values.put("soundSystem.normalSoundChannelCount", new JsonPrimitive(20));
        assertTrue(new ConfigPreset("a", null, null, ConfigPreset.FEATURES, false, values)
                .validated(config, path -> true, problems::add).values().isEmpty());
        assertEquals(1, problems.size());
    }
}
