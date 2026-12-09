// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/config/ScriptDefinitionLoaderTests.java @ d3c3c35165
// 26.x not taken: 79221595c1 the shipped scripts.json names the repeated conditions here too (isFairDay, isMildNight...)
// 26.x not taken: 58ab964d77 script definitions are defined through ExpressionEngine.defineScripts here
// 26.x not taken: 48e34397ec 26.x's variable sets are built with their sources; here weather.isRainbow reads RainbowState itself (WeatherVariables)
// 26.x not taken: 2e143e9196 its test of the shipped crossfade is TimeOfDaySoundsTests here
// 26.x not taken: 165297c86c its test of the shipped call chance is TimeOfDaySoundsTests here

package org.orecruncher.dsurround.config;

import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.lib.resources.ConfigFile;
import org.orecruncher.lib.scripting.ScriptDefinitions;
import org.orecruncher.lib.scripting.ScriptDefinitions.Section;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The 26.x line's tests of reading scripts.json; its tests of the shipped definitions come with the shipped file.
 */
public class ScriptDefinitionLoaderTests {

    private final List<String> problems = new ArrayList<>();
    private final List<String> replaced = new ArrayList<>();

    private static ConfigFile file(String namespace, String json) {
        return new ConfigFile(namespace, "test", json);
    }

    private ScriptDefinitions load(ConfigFile... files) {
        return ScriptDefinitionLoader.load(Arrays.asList(files), this.problems::add, this.replaced::add);
    }

    @Test
    void sectionsGiveConstantsAndEachKindOfFunction() {
        var definitions = this.load(file("dsurround", """
                {
                  // comments are allowed
                  "_comment": "skipped",
                  "constants": { "CHANCE": 0.1, "ON": true, "NAME": "ghost", "_note": "skipped" },
                  "biome": { "isHaunted": "SPOOKY" },
                  "conditions": { "isHalloween": "diurnal.isNight" }
                }"""));
        assertEquals(Collections.emptyList(), this.problems);
        var all = definitions.definitions();
        assertEquals(5, all.size());
        assertEquals(0.1D, all.get("def.CHANCE").value());
        assertEquals(true, all.get("def.ON").value());
        assertEquals("ghost", all.get("def.NAME").value());
        assertEquals(Section.BIOME, all.get("def.isHaunted").section());
        assertEquals(Section.CONDITIONS, all.get("def.isHalloween").section());
        assertEquals("[dsurround] scripts.json", all.get("def.CHANCE").source());
    }

    @Test
    void aLaterFileReplacesOursWhateverItWas() {
        // Listed alphabetically: ours still comes first
        var definitions = this.load(
                file("apack", """
                        { "conditions": { "CHANCE": "0.5" }, "constants": { "isHalloween": false } }"""),
                file("dsurround", """
                        { "constants": { "CHANCE": 0.1 }, "conditions": { "isHalloween": "true", "kept": "1" } }"""));
        var all = definitions.definitions();
        assertEquals(Section.CONDITIONS, all.get("def.CHANCE").section(), "a constant replaced by a function");
        assertEquals(false, all.get("def.isHalloween").value());
        assertEquals("1", all.get("def.kept").value());
        assertEquals(Arrays.asList(
                "def.CHANCE from [apack] scripts.json replaces the constant from [dsurround] scripts.json",
                "def.isHalloween from [apack] scripts.json replaces the conditions function from [dsurround] scripts.json"), this.replaced);
    }

    @Test
    void whatCantBeADefinitionIsDescribedAndLeftOut() {
        var definitions = this.load(file("apack", """
                {
                  "functions": { "x": "1" },
                  "biome": [ "SPOOKY" ],
                  "constants": { "def.CHANCE": 1, "2fast": 1, "LIST": [1], "NOTHING": null },
                  "conditions": { "blank": " ", "number": 3, "fine": "true" }
                }"""));
        assertEquals(Collections.singletonList("def.fine"), new ArrayList<>(definitions.definitions().keySet()));
        assertEquals(8, this.problems.size(), this.problems.toString());
        assertTrue(this.problems.stream().allMatch(p -> p.startsWith("[apack] scripts.json: ")), this.problems.toString());
        assertTrue(this.problems.contains("[apack] scripts.json: unknown section 'functions' (constants, biome or conditions)"));
        assertTrue(this.problems.contains("[apack] scripts.json: constant def.LIST must be true or false, a number, or a string"));
        assertTrue(this.problems.contains("[apack] scripts.json: def.number must be an expression, in a string"));
    }

    @Test
    void aFileThatIsNotAnObjectIsDescribed() {
        this.load(file("apack", "[1, 2]"));
        assertEquals(Collections.singletonList("[apack] scripts.json: not an object of sections"), this.problems);
    }
}
